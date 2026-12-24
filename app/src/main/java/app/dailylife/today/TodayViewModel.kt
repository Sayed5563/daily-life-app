package app.dailylife.today

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.grow.ChallengeSession
import app.dailylife.grow.TodayChallenge
import app.dailylife.grow.challengeRemaining
import app.dailylife.grow.markChallengeDone
import app.dailylife.grow.resolveChallenge
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayPlanner
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.prayer.NextPrayer
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.Thing
import app.dailylife.core.things.ThingTimer
import app.dailylife.core.things.Things
import app.dailylife.core.stats.PrayerMark
import app.dailylife.data.LogRepository
import app.dailylife.data.PlanRepository
import app.dailylife.data.SettingsStore
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.setup.batteryAllowed
import app.dailylife.setup.notificationsGranted
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Warning { ZONE_CHANGED, LOCK_OFF, NOTIFICATIONS_OFF, PERMISSIONS_MISSING }

data class TodayUi(
    val next: NextPrayer,
    val placeName: String,
    val items: List<TimelineItem>,
    val done: Set<String>,
    val prayed: Map<PrayerSlot, Boolean>,
    val challenge: TodayChallenge,
    val now: ZonedDateTime,
    val bedtime: LocalTime,
    val warnings: List<Warning>,
    // Not in the plan's list, but the screen needs them.
    val date: LocalDate,
    val lang: Lang,
    val template: DayTemplate?,
    val blocks: List<Block>,
    /** Time left of the shared 15-minute countdown; null until it is started (on either tab). */
    val challengeRemaining: Duration?,
    /** 0..1 of the way from the previous prayer to the next. */
    val progress: Float,
    val prayers: PrayerDay,
    val hasOverride: Boolean,
    /** The user's own list: what is due today, and what waits for its day. */
    val things: List<Thing>,
    val otherThings: List<Thing>,
    val gaming: GamingUi,
    /** Minutes still to go today, for each thing with a timer. */
    val timers: Map<String, Int> = emptyMap(),
    val runningThing: RunningThing? = null,
)

/** The thing whose timer runs, and its whole minutes left. */
data class RunningThing(val id: String, val minutesLeft: Int)

/** Today's gaming time. [runningMin]: whole minutes left of the session being played, null when none is. */
data class GamingUi(val leftMin: Int, val locked: Boolean, val runningMin: Int?)

sealed interface TodayState {
    data object NoPlace : TodayState
    data class Ready(val ui: TodayUi) : TodayState
}

/** What the phone currently allows; tests pass fakes. */
class SystemChecks(
    val lockServiceOn: () -> Boolean,
    val notificationsOn: () -> Boolean,
    val batteryOk: () -> Boolean,
) {
    companion object {
        fun android(context: Context): SystemChecks {
            val c = context.applicationContext
            return SystemChecks({ isLockServiceEnabled(c) }, { notificationsGranted(c) }, { batteryAllowed(c) })
        }
    }
}

enum class SaveScope { ONLY_TODAY, EVERY_TEMPLATE_DAY }

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val settings: SettingsStore,
    private val plan: PlanRepository,
    private val logs: LogRepository,
    private val clock: Clock,
    private val session: ChallengeSession,
    private val checks: SystemChecks,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val instant = MutableStateFlow(clock.instant())
    private val recheck = MutableStateFlow(0)
    private val _askPrayer = MutableStateFlow<PrayerSlot?>(null)

    /** The prayer waiting for "Did you pray it on time?", if any. */
    val askPrayer: StateFlow<PrayerSlot?> = _askPrayer

    /** Called every second while the screen is visible. */
    fun tick() { instant.value = clock.instant() }

    /** Called when the app comes back to the front: settings may have changed. */
    fun recheckWarnings() { recheck.value += 1; tick() }

    /** Depends only on the lock setting, the zone notice and [recheck]; the system calls run off the main thread. */
    private fun warningsFlow(lockEnabled: Boolean): Flow<List<Warning>> = recheck.map {
        val lockOn = checks.lockServiceOn()
        val lockOff = lockEnabled && !lockOn
        // Notifications off silences prayer reminders and Time's up, so that warning is never hidden by another.
        buildList {
            if (lockOff) add(Warning.LOCK_OFF)
            if (!checks.notificationsOn()) add(Warning.NOTIFICATIONS_OFF)
            if (!checks.batteryOk() || (!lockOn && !lockOff)) add(Warning.PERMISSIONS_MISSING)
        }
    }.flowOn(Dispatchers.Default).combine(settings.zoneChangedNotice) { w, zone ->
        if (zone) listOf(Warning.ZONE_CHANGED) + w else w
    }

    /** Everything that only changes when the plan, the logs or the date change; not per tick. */
    private class DayData(
        val place: Place,
        val date: LocalDate,
        val bedtime: LocalTime,
        val template: DayTemplate?,
        val blocks: List<Block>,
        val hasOverride: Boolean,
        val items: List<TimelineItem>,
        val done: Set<String>,
        val prayed: Map<PrayerSlot, Boolean>,
        val challenge: TodayChallenge,
        val startedAt: Instant?,
        val prayers: PrayerDay,
        val tomorrow: PrayerDay,
        val things: List<Thing>,
        val otherThings: List<Thing>,
        val timers: Map<String, Int>,
        val gamingLeft: Int,
        val gamingLocked: Boolean,
        val session: TimeLimitSession?,
    )

    private var lastDate: LocalDate? = null

    val state: StateFlow<TodayState?> = settings.settings.map { it.copy(lang = Lang.EN) }.distinctUntilChanged().flatMapLatest { s ->
        val place = s.place ?: return@flatMapLatest flowOf(TodayState.NoPlace)
        val zone = place.zone
        instant.map { ZonedDateTime.ofInstant(it, zone).toLocalDate() }.distinctUntilChanged().flatMapLatest { date ->
            // A new day starts clean; a restart of this flow on the same day keeps the state.
            if (lastDate != null && lastDate != date) {
                _askPrayer.value = null
            }
            lastDate = date
            val today = PrayerSchedule.day(date, place.coordinates, zone, s.nudges, s.highLat)
            val tomorrow = PrayerSchedule.day(date.plusDays(1), place.coordinates, zone, s.nudges, s.highLat)
            val plans = combine(plan.templateBlocks(), plan.overrides(date, date), plan.doneBlockIds(date)) { t, o, d ->
                Triple(t, o, d)
            }
            val extras = combine(logs.logs(date.minusDays(RECENT_DAYS), date), session.state) { l, _ -> l }
            val due = Things.on(date, s.things)
            val data = combine(plans, extras, settings.activeLimit) { (templates, overrides, done), log, running ->
                val blocks = DayPlanner.blocksFor(date, s.week, templates, overrides)
                val prayed = log.prayers.filter { it.date == date }.associate { it.slot to it.onTime }
                val timed = log.limits.filter { it.first == date }.map { it.second }
                DayData(
                    place = place, date = date, bedtime = s.lock.bedtime, template = s.week[date.dayOfWeek],
                    blocks = blocks, hasOverride = overrides.containsKey(date),
                    items = DayPlanner.timeline(blocks, today, zone, s.lock.bedtime),
                    done = done,
                    prayed = prayed,
                    challenge = resolveChallenge(date, log.challenges, session.skip(date)),
                    startedAt = session.startedAt(date), prayers = today, tomorrow = tomorrow,
                    things = due, otherThings = s.things - due.toSet(),
                    timers = due.filter { it.minutes != null }.associate { it.id to ThingTimer.left(it, timed) },
                    gamingLeft = GamingBudget.left(s.gamingMinutes, GamingBudget.used(timed)),
                    gamingLocked = GamingBudget.locked(s.gamingWaits, due, done), session = running,
                )
            }
            combine(data, instant, warningsFlow(s.lock.enabled || (s.gamingClosed && s.gamingApps.isNotEmpty()))) { d, inst, warnings ->
                TodayState.Ready(compose(d, ZonedDateTime.ofInstant(inst, zone), warnings))
            }
        }
    // The language is applied last: a switch only re-labels what is already there.
    }.combine(settings.settings.map { it.lang to it.place }.distinctUntilChanged()) { state, (lang, place) ->
        if (state is TodayState.Ready) TodayState.Ready(state.ui.copy(lang = lang, placeName = place?.nameIn(lang) ?: state.ui.placeName)) else state
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The only per-tick work: now, the next prayer and the progress bar. */
    private fun compose(d: DayData, now: ZonedDateTime, warnings: List<Warning>): TodayUi {
        val next = PrayerSchedule.next(now, d.prayers, d.tomorrow)
        val previousStart = PrayerSchedule.lastStart(now, d.prayers)
        val span = Duration.between(previousStart, next.at).toMillis().coerceAtLeast(1)
        val progress = (Duration.between(previousStart, now).toMillis().toFloat() / span).coerceIn(0f, 1f)
        val runningLeft = d.session?.let { minutesLeft(it, now.toInstant()) } ?: 0
        val runningThing = d.session?.let { ThingTimer.thingId(it.blockId) }
        return TodayUi(
            next = next, placeName = d.place.name, items = d.items, done = d.done, prayed = d.prayed,
            challenge = d.challenge, now = now, bedtime = d.bedtime, warnings = warnings,
            date = d.date, lang = Lang.EN, template = d.template, blocks = d.blocks, challengeRemaining = challengeRemaining(d.startedAt, now.toInstant()),
            progress = progress, prayers = d.prayers, hasOverride = d.hasOverride,
            things = d.things, otherThings = d.otherThings,
            gaming = GamingUi(d.gamingLeft, d.gamingLocked, runningLeft.takeIf { d.session != null && runningThing == null }),
            timers = d.timers, runningThing = runningThing?.takeIf { runningLeft > 0 }?.let { RunningThing(it, runningLeft) },
        )
    }

    private val ui: TodayUi? get() = (state.value as? TodayState.Ready)?.ui

    fun onPrayerTap(slot: PrayerSlot) {
        val u = ui ?: return
        val s = u.prayers[slot]
        when {
            u.now.isBefore(s.start) -> Unit // not started yet: nothing to mark
            PrayerSchedule.isWithinSlot(s, u.now) -> mark(u.date, slot, true)
            else -> _askPrayer.value = slot
        }
    }

    fun answerPrayer(onTime: Boolean) {
        val slot = _askPrayer.value ?: return
        val date = ui?.date ?: return
        _askPrayer.value = null
        mark(date, slot, onTime)
    }

    fun dismissPrayerQuestion() { _askPrayer.value = null }

    private fun mark(date: LocalDate, slot: PrayerSlot, onTime: Boolean) {
        viewModelScope.launch { logs.markPrayer(PrayerMark(date, slot, onTime)) }
    }

    fun toggleDone(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.setBlockDone(u.date, block.id, block.id !in u.done) }
    }

    fun toggleThing(thing: Thing) {
        val u = ui ?: return
        viewModelScope.launch { plan.setBlockDone(u.date, thing.id, thing.id !in u.done) }
    }

    /** Adds [thing] (it has no id yet) or replaces the one with its id. */
    fun saveThing(thing: Thing) {
        viewModelScope.launch {
            settings.update { s ->
                s.copy(things = if (thing.id.isEmpty()) s.things + thing.copy(id = newId()) else s.things.map { if (it.id == thing.id) thing else it })
            }
        }
    }

    fun deleteThing(id: String) {
        viewModelScope.launch { settings.update { s -> s.copy(things = s.things.filterNot { it.id == id }) } }
    }

    /** Undo of [deleteThing]: back at [index] in the whole list. */
    suspend fun restoreThing(thing: Thing, index: Int) = settings.update { s ->
        if (s.things.any { it.id == thing.id }) s
        else s.copy(things = s.things.toMutableList().also { it.add(index.coerceIn(0, it.size), thing) })
    }

    /** The user's whole list, in its own order. */
    val allThings: Flow<List<Thing>> = settings.settings.map { it.things }.distinctUntilChanged()

    fun removeToday(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.saveOverride(u.date, u.blocks.filterNot { it.id == block.id }) }
    }

    /** Undo of [removeToday]: puts [block] back at [index] in today's list as it is now. */
    suspend fun restoreToday(block: Block, index: Int) {
        val u = ui ?: return
        if (u.blocks.any { it.id == block.id }) return
        plan.saveOverride(u.date, u.blocks.toMutableList().also { it.add(index.coerceIn(0, it.size), block) })
    }

    fun editToday(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.saveOverride(u.date, u.blocks.map { if (it.id == block.id) block else it }) }
    }

    /** [block] needs no id: a fresh one is made here. */
    fun addBlock(block: Block, scope: SaveScope) {
        val u = ui ?: return
        val added = block.copy(id = newId())
        viewModelScope.launch {
            when (scope) {
                SaveScope.ONLY_TODAY -> plan.saveOverride(u.date, u.blocks + added)
                SaveScope.EVERY_TEMPLATE_DAY -> {
                    val template = u.template ?: return@launch
                    val current = plan.templateBlocks().first().getValue(template)
                    plan.saveTemplate(template, current + added)
                    // Today has its own list, so the template change would not show here without this.
                    if (u.hasOverride) plan.saveOverride(u.date, u.blocks + added)
                }
            }
        }
    }

    fun anotherIdea() {
        val u = ui ?: return
        if (u.challenge.entry == null) session.another(u.date)
    }

    fun startChallenge() {
        val u = ui ?: return
        session.start(u.date)
    }

    /** A saved entry (own or skill step) is kept and marked done; only a picked idea is saved as new. */
    fun finishChallenge() {
        val u = ui ?: return
        viewModelScope.launch { markChallengeDone(logs, u.date, u.lang, u.challenge, null) }
    }

    fun setLanguage(lang: Lang) {
        viewModelScope.launch { settings.update { it.copy(lang = lang) } }
    }

    private companion object {
        const val RECENT_DAYS = 30L
    }
}
