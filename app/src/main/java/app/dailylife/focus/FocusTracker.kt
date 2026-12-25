package app.dailylife.focus

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import app.dailylife.AppContainer
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.core.focus.FocusPhase
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.focus.FocusRun
import app.dailylife.core.focus.FocusSpan
import app.dailylife.core.focus.FocusState
import app.dailylife.data.FocusPlanDto
import app.dailylife.data.toDto
import app.dailylife.data.toPlan
import app.dailylife.ui.inLanguage
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The focus tracker of the phone: the pure [FocusState], kept in a file, with its notifications and its one alarm. */
class FocusTracker(private val context: Context, private val container: AppContainer, file: File) {
    private val file = AtomicFile(file)
    private val lock = Mutex()
    private val current = MutableStateFlow(runCatching { if (file.isFile) read(this.file.readFully().decodeToString()) else null }
        .onFailure { Log.e(TAG, "The focus file cannot be read", it) }.getOrNull() ?: FocusState())
    val state: StateFlow<FocusState> = current

    fun now(): Instant = container.clock.instant()

    private suspend fun plans() = container.settings.settings.first().things.mapNotNull { t -> t.focus?.let { t.id to it } }.toMap()
    private suspend fun zone(): ZoneId = container.settings.settings.first().place?.zone ?: container.clock.zone

    /** Every change goes through here: catch up first, then [step], then the file, the notification and the alarm. */
    private suspend fun change(step: FocusState.(Instant, ZoneId, Map<String, FocusPlan>) -> FocusState): Pair<FocusState, FocusState> = withContext(NonCancellable + Dispatchers.Default) {
        lock.withLock {
            val now = now()
            val zone = zone()
            val plans = plans()
            val before = current.value
            val (caught, stopped) = before.advance(now, zone, plans)
            val next = caught.step(now, zone, plans).tidy(now, zone, plans)
            write(next)
            current.value = next
            tick(next, now, zone, plans)
            show(next)
            if (stopped != null) say(R_STOPPED, before)
            AlarmScheduler(context, container).armFocus(next.wakeAt(now))
            // Under the lock: the page and the alarm can both see the same block end, and only the first may say it.
            before to next
        }
    }

    suspend fun start(thing: String) { change { now, zone, plans -> plans[thing]?.let { start(thing, it, now, zone) } ?: this } }
    /** For the button on the home screen: the goal that was worked on last, or the only one. False when the user has to choose. */
    suspend fun startLast(): Boolean {
        if (current.value.run != null) return true
        val goals = plans().filter { !it.value.limit }.keys
        val thing = current.value.spans.lastOrNull { it.thing in goals }?.thing ?: goals.singleOrNull() ?: return false
        start(thing)
        return true
    }
    suspend fun pause() { change { now, zone, _ -> pause(now, zone) } }
    suspend fun resume() { change { now, _, _ -> resume(now) } }
    suspend fun endBlock() { change { now, zone, plans -> endBlock(now, zone, run?.let { plans[it.thing] }) } }
    suspend fun longerBreak() { change { now, _, _ -> longerBreak(5, now) } }
    suspend fun done() { change { now, zone, _ -> done(now, zone) } }
    suspend fun seen() { if (current.value.run?.phase == FocusPhase.FREE) change { now, _, _ -> seen(now) } }
    suspend fun add(old: FocusState) { change { _, _, _ -> with(old) } }

    /** After a restart, or when the app opens again: what ended meanwhile has ended. */
    suspend fun catchUp() { if (current.value.run != null) change { _, _, _ -> this } }

    /** Its alarm: a block or a break is over, or nobody has looked for two hours. */
    suspend fun rang() {
        if (current.value.run == null) return
        val (was, after) = change { _, _, _ -> this }
        val before = was.run ?: return
        when {
            before.phase == FocusPhase.FOCUS && after.run?.phase == FocusPhase.BREAK -> say(R_BREAK, after)
            before.phase == FocusPhase.BREAK && after.run?.ends?.let { it <= now() } == true -> say(R_BACK, after)
            before.phase == FocusPhase.FREE && after.run?.phase == FocusPhase.FREE -> say(R_STILL, after)
        }
    }

    /** A goal that is reached ticks the thing on the Today page too. */
    private suspend fun tick(s: FocusState, now: Instant, zone: ZoneId, plans: Map<String, FocusPlan>) {
        val today = now.atZone(zone).toLocalDate()
        if (s.day(now, zone) != today) return
        val met = plans.filter { (id, p) -> !p.limit && s.met(id, today, now, zone) == true }.keys
        val before = current.value
        if (met.isEmpty() || before.run?.thing !in met && s.run?.thing !in met && s.spans.lastOrNull()?.thing !in met) return
        val done = container.plan.doneBlockIds(today).first()
        met.filter { it !in done }.forEach { container.plan.setBlockDone(today, it, true) }
    }

    private suspend fun name(s: FocusState): String = s.run?.let { r -> container.settings.settings.first().things.firstOrNull { it.id == r.thing }?.name }.orEmpty()

    private suspend fun texts() = context.inLanguage(container.settings.settings.first().lang)

    private suspend fun show(s: FocusState) {
        val r = s.run
        if (r == null || r.phase == FocusPhase.PAUSED) Notifications.cancelFocus(context, r == null) else Notifications.focusRunning(texts(), name(s), r)
    }

    private suspend fun say(what: Int, s: FocusState) = Notifications.focusSays(texts(), what, name(s), s.run)

    private fun write(s: FocusState) {
        val out = file.startWrite()
        try {
            out.write(text(s).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    companion object {
        private const val TAG = "FocusTracker"
        const val FILE = "focus.json"
        const val R_BREAK = 0
        const val R_BACK = 1
        const val R_STILL = 2
        const val R_STOPPED = 3
        private val json = Json { ignoreUnknownKeys = true }

        fun text(s: FocusState): String = json.encodeToString(Saved.serializer(), Saved(
            s.spans.map { SpanDto(it.thing, it.start.toEpochMilli(), it.end.toEpochMilli(), "${it.day}") },
            s.run?.let { RunDto(it.thing, it.phase.name, it.since.toEpochMilli(), it.ends?.toEpochMilli(), it.block, it.from?.name, it.left?.toMillis(), it.seen.toEpochMilli()) },
            s.targets.entries.associate { (d, m) -> "$d" to m.mapValues { it.value.toDto() } }, s.blocksDone.mapKeys { "${it.key}" }, s.dayStart,
        ))

        fun read(text: String): FocusState = json.decodeFromString(Saved.serializer(), text).let { s ->
            FocusState(
                s.spans.map { FocusSpan(it.thing, Instant.ofEpochMilli(it.start), Instant.ofEpochMilli(it.end), LocalDate.parse(it.day)) },
                s.run?.let { r ->
                    FocusRun(
                        r.thing, FocusPhase.valueOf(r.phase), Instant.ofEpochMilli(r.since), r.ends?.let(Instant::ofEpochMilli), r.block, r.from?.let(FocusPhase::valueOf),
                        r.left?.let(Duration::ofMillis), Instant.ofEpochMilli(r.seen),
                    )
                },
                s.targets.entries.associate { (d, m) -> LocalDate.parse(d) to m.mapValues { it.value.toPlan() } }, s.blocks.mapKeys { LocalDate.parse(it.key) }, s.dayStart,
            )
        }
    }

    @Serializable private data class SpanDto(val thing: String, val start: Long, val end: Long, val day: String)
    @Serializable private data class RunDto(val thing: String, val phase: String, val since: Long, val ends: Long? = null, val block: Int = 0, val from: String? = null, val left: Long? = null, val seen: Long)
    @Serializable private data class Saved(val spans: List<SpanDto>, val run: RunDto? = null, val targets: Map<String, Map<String, FocusPlanDto>>, val blocks: Map<String, Map<String, Int>>, val dayStart: Int = 4)
}
