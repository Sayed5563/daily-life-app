package app.dailylife.run

import androidx.room.withTransaction
import app.dailylife.core.run.LiveRun
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunPlan
import app.dailylife.core.run.RunProgress
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.train.Felt
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.TrainLog
import app.dailylife.data.AppDatabase
import app.dailylife.data.RunEntity
import app.dailylife.data.RunStateEntity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** [marathon]: the plan of the user's file, when there is one. */
data class RunState(val choices: RunChoices, val marathon: RunPlan?) {
    val usesMarathon: Boolean get() = choices.marathon && marathon != null
    val plan: RunPlan get() = if (usesMarathon) marathon!! else StarterPlan.plan
    val progress: RunProgress get() = RunProgress(plan, if (usesMarathon) choices.marathonAt else choices.starterAt, choices.runDays, choices.movedTo)
    val goal: String? get() = plan.paces.keys.let { g -> choices.goal?.takeIf { it in g } ?: g.elementAtOrNull(g.size / 2) }

    fun with(p: RunProgress) = choices.copy(date = p.date?.toString()).let { if (usesMarathon) it.copy(marathonAt = p.position) else it.copy(starterAt = p.position) }
}

/** The numbers to compare between a file and the app. [strength] is counted in [count] too. */
data class RunTotals(val count: Int, val strength: Int, val km: Double, val minutes: Int, val complete: Int, val first: LocalDate?, val last: LocalDate?)

enum class PlanNews { ADDED, REPLACED, ALREADY, OTHER_KEPT }

sealed interface RunsAdded {
    data object Wrong : RunsAdded

    /** [unread]: days of the plan with something that could not be understood. */
    data class Plan(val news: PlanNews, val unread: List<String>) : RunsAdded

    /**
     * [file] and [app] are the same runs, counted in the file and read back from the app. [kept]: how many were here already with
     * something else in them. [unread]: how many of the file could not be used. [place]: the place in the plan was taken from the file.
     */
    data class Runs(val file: RunTotals, val app: RunTotals, val added: Int, val kept: Int, val unread: Int, val plan: Plan?, val place: Boolean) : RunsAdded {
        val matches: Boolean get() = file == app && kept == 0 && unread == 0 && plan?.unread.orEmpty().isEmpty()
    }
}

/** The user's runs and running plan, on this phone only. */
class RunRepository(private val db: AppDatabase, private val clock: Clock) {
    private val dao = db.runDao()
    val runs: Flow<List<RunRecord>> = dao.runs().map { rows -> rows.map { it.toRecord() } }
    val state: Flow<RunState> = dao.state().map { rows -> stateOf(rows) }

    private var lastPlan: Pair<String, RunPlan?>? = null

    private fun stateOf(rows: List<RunStateEntity>): RunState {
        val choices = rows.firstOrNull { it.name == CHOICES }?.let { runCatching { RunJson.decodeFromString(RunChoices.serializer(), it.json) }.getOrNull() }
        val text = rows.firstOrNull { it.name == PLAN }?.json
        // Reading a long plan on every small change would be slow.
        val plan = text?.let { t -> lastPlan?.takeIf { it.first == t } ?: (t to readPlan(RunJson.parseToJsonElement(t).jsonObject)?.plan).also { lastPlan = it } }?.second
        return RunState(choices ?: RunChoices(), plan)
    }

    suspend fun change(change: (RunState) -> RunChoices) = db.withTransaction {
        val old = state.first()
        val new = change(old)
        if (new != old.choices) put(new)
    }

    suspend fun move(change: (RunProgress) -> RunProgress) = change { it.with(change(it.progress)) }

    private suspend fun put(choices: RunChoices) = dao.put(RunStateEntity(CHOICES, RunJson.encodeToString(RunChoices.serializer(), choices)))

    /** Keeps a finished run and moves the plan on. The same run a second time changes nothing. */
    suspend fun finish(run: LiveRun, km: Double?, effort: Int?, today: LocalDate): RunRecord = add(
        RunRecord(
            run.id, clock.millis(), today, run.session.key, run.session.kind, run.session.week, (run.running / 1000).toInt(), (run.elapsed / 1000).toInt(),
            km, effort, "", run.complete(km ?: 0.0),
        ),
    )

    suspend fun strengthDone(session: RunSession, today: LocalDate): RunRecord {
        val at = clock.millis()
        return add(RunRecord("s$at", at, today, session.key, RunKind.STRENGTH, session.week, 0, session.strength * 60))
    }

    /** Keeps a workout, with the places for the next time. The same one a second time changes nothing. [session]: the strength of the plan it counts for. */
    suspend fun finish(w: LiveWorkout, felt: Felt, today: LocalDate, session: RunSession?): RunRecord = db.withTransaction {
        val id = TrainLog.id(w.workout, w.startedAt)
        val new = runs.first().none { it.id == id }
        val record = add(
            RunRecord(id, clock.millis(), today, session?.key ?: HOME, RunKind.STRENGTH, session?.week ?: 0, 0, (w.elapsed / 1000).toInt(), effort = felt.ordinal + 2),
        )
        if (new) change { it.choices.copy(train = it.choices.train.with(w.after(felt)).copy(noRow = w.noRow)) }
        record
    }

    /** A day at the gym counts like a workout. */
    suspend fun gym(today: LocalDate, session: RunSession?): RunRecord {
        val at = clock.millis()
        return add(RunRecord(TrainLog.id(null, at), at, today, session?.key ?: HOME, RunKind.STRENGTH, session?.week ?: 0, 0, 0))
    }

    private suspend fun add(record: RunRecord) = db.withTransaction {
        val before = runs.first()
        if (before.none { it.id == record.id }) {
            dao.insert(listOf(record.toRow()))
            if (record.complete && record.isRun) {
                val last = before.filter { it.isRun }.maxOfOrNull { it.day }
                move { it.done(record.session, record.day, last) }
            }
        }
        record
    }

    suspend fun delete(id: String) = dao.delete(id)
    suspend fun restore(record: RunRecord) = dao.insert(listOf(record.toRow()))

    suspend fun save(): String = db.withTransaction {
        val rows = dao.state().first()
        RunJson.encodeToString(
            SavedRuns.serializer(),
            SavedRuns(
                1, stateOf(rows).choices, rows.firstOrNull { it.name == PLAN }?.let { RunJson.parseToJsonElement(it.json).jsonObject },
                runs.first().map { RunJson.encodeToJsonElement(it.saved()).jsonObject },
            ),
        )
    }

    /** Adds what is in a file: a plan, a copy of the old running app, or a file of [save]. Runs that are here stay as they are. */
    suspend fun add(text: String): RunsAdded {
        val root = runCatching { RunJson.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject }.getOrNull() ?: return RunsAdded.Wrong
        return when {
            "format" in root -> addPlan(root)
            "dailyLifeRuns" in root -> addSaved(root)
            "oldAppCopy" in root -> addOld(root)
            else -> RunsAdded.Wrong
        }
    }

    private suspend fun addPlan(root: JsonObject): RunsAdded {
        val read = readPlan(root) ?: return RunsAdded.Wrong
        return db.withTransaction {
            val old = dao.state().first()
            val news = putPlan(root, old, replace = true) ?: return@withTransaction RunsAdded.Wrong
            val choices = stateOf(old).choices
            // Runs of this plan that came in before it was here show where the user is.
            val at = if (news == PlanNews.ALREADY) choices.marathonAt else place(read.plan, runs.first())
            put(choices.copy(marathon = true, marathonAt = at, date = if (news == PlanNews.ALREADY && choices.marathon) choices.date else null))
            RunsAdded.Plan(news, read.unread)
        }
    }

    /** After the furthest finished session. */
    private fun place(plan: RunPlan, runs: List<RunRecord>): Int {
        val done = runs.filter { it.complete && it.isRun }.map { it.session }.toSet()
        return plan.sessions.indexOfLast { it.key in done } + 1
    }

    private suspend fun putPlan(root: JsonObject, old: List<RunStateEntity>, replace: Boolean): PlanNews? {
        val text = RunJson.encodeToString(JsonObject.serializer(), root)
        // A database row larger than about 2 MB could be written but never read again.
        if (text.length > MAX_PLAN) return null
        val here = old.firstOrNull { it.name == PLAN }?.json
        return when {
            here != null && RunJson.parseToJsonElement(here) == root -> PlanNews.ALREADY
            here != null && !replace -> PlanNews.OTHER_KEPT
            else -> {
                dao.put(RunStateEntity(PLAN, text))
                if (here == null) PlanNews.ADDED else PlanNews.REPLACED
            }
        }
    }

    private suspend fun addOld(root: JsonObject): RunsAdded {
        // Each part of the copy is the text one key of the old app had.
        fun part(key: String): JsonElement? = root.part("data")?.text(key)?.let { runCatching { RunJson.parseToJsonElement(it) }.getOrNull() }
        val old = part(OLD_RUNS) as? JsonObject
        val marathon = part(OLD_PLAN) as? JsonObject
        val plan = marathon?.part("plan")
        if (old == null && plan == null) return RunsAdded.Wrong
        val sessions = plan?.let { readPlan(it)?.plan?.sessions }.orEmpty().associateBy { it.key }
        val read = old?.list("log").orEmpty().map { runCatching { oldRun(it as JsonObject, sessions) }.getOrNull() }
        val cues = part("$OLD_PREFIX-run-cues") as? JsonObject
        val choices = RunChoices(
            // The old app opened on the marathon plan unless the other one was chosen.
            marathon = plan != null && root.part("data")?.text("$OLD_PREFIX-run-mode")?.trim('"') != "time",
            starterAt = old?.number("pos")?.toInt() ?: 0, marathonAt = marathon?.number("pos")?.toInt() ?: 0, goal = marathon?.text("goal"),
            voice = cues?.text("voice") != "false", vibrate = cues?.text("vibrate") != "false",
        )
        return addAll(plan, choices, read, old?.list("log").orEmpty().map(::countOld))
    }

    private suspend fun addSaved(root: JsonObject): RunsAdded {
        val saved = runCatching { RunJson.decodeFromJsonElement<SavedRuns>(root) }.getOrNull()?.takeIf { it.dailyLifeRuns == 1 } ?: return RunsAdded.Wrong
        val read = saved.runs.map { runCatching { RunJson.decodeFromJsonElement<SavedRun>(it).toRecord() }.getOrNull() }
        return addAll(saved.plan, saved.choices, read, saved.runs.map(::countSaved))
    }

    /** What one run of a file adds to its totals, read without the checks that decide whether it can be used. */
    private class Counted(val strength: Boolean, val km: Double, val seconds: Int, val complete: Boolean)

    private fun countOld(e: JsonElement) = (e as? JsonObject).let { o ->
        Counted(o?.number("runSec") == 0.0, o?.number("km") ?: 0.0, o?.number("runSec")?.roundToInt() ?: 0, o?.text("complete") == "true")
    }

    private fun countSaved(o: JsonObject) =
        Counted(o.text("kind") == RunKind.STRENGTH.name, o.number("km") ?: 0.0, o.number("runSeconds")?.toInt() ?: 0, o.text("complete") != "false")

    private suspend fun addAll(plan: JsonObject?, choices: RunChoices, read: List<RunRecord?>, counted: List<Counted>): RunsAdded = db.withTransaction {
        val state = dao.state().first()
        val before = runs.first().associateBy { it.id }
        val mine = stateOf(state).choices
        val news = plan?.let { p -> readPlan(p)?.let { r -> putPlan(p, state, replace = false)?.let { RunsAdded.Plan(it, r.unread) } } ?: return@withTransaction RunsAdded.Wrong }
        val fromFile = read.filterNotNull().associateBy { it.id }
        val new = fromFile.values.filter { it.id !in before }
        dao.insert(new.map { it.toRow() })
        // A place in a plan is only taken where the user has not started here yet.
        val samePlan = news != null && news.news != PlanNews.OTHER_KEPT
        val merged = mine.copy(
            starterAt = if (mine.starterAt == 0) choices.starterAt.coerceIn(0, StarterPlan.plan.sessions.size) else mine.starterAt,
            marathonAt = if (samePlan && mine.marathonAt == 0) choices.marathonAt.coerceIn(0, MAX_PLACE) else mine.marathonAt,
            train = if (mine.train.copy(gym = false) == TrainChoices()) choices.train else mine.train, start = if (mine.start == StartChoice()) choices.start else mine.start,
            goal = mine.goal ?: choices.goal, marathon = mine.marathon || samePlan && choices.marathon,
        ).let {
            // On an empty app the rest is taken too: the run days, voice and vibration.
            if (before.isEmpty() && mine == RunChoices()) choices.copy(starterAt = it.starterAt, marathonAt = it.marathonAt, marathon = it.marathon, goal = it.goal) else it
        }
        put(merged)
        val after = runs.first().filter { it.id in fromFile }
        check(new.all { n -> after.any { it == n } }) { "A run was not saved as it is in the file" }
        RunsAdded.Runs(
            RunTotals(
                counted.size, counted.count { it.strength }, tenths(counted.map { it.km }), counted.sumOf { it.seconds } / 60, counted.count { it.complete },
                fromFile.values.minOfOrNull { it.day }, fromFile.values.maxOfOrNull { it.day },
            ),
            RunTotals(
                after.size, after.count { !it.isRun }, tenths(after.map { it.km ?: 0.0 }), after.sumOf { it.runSeconds } / 60, after.count { it.complete },
                after.minOfOrNull { it.day }, after.maxOfOrNull { it.day },
            ),
            new.size, fromFile.values.count { f -> before[f.id]?.let { it != f } == true }, read.count { it == null }, news,
            merged.starterAt != mine.starterAt || merged.marathonAt != mine.marathonAt,
        )
    }

    /** Added up in whole metres, so the order cannot change the result. */
    private fun tenths(km: List<Double>) = (km.sumOf { (it * 1000).roundToLong() } / 100.0).roundToLong() / 10.0

    private fun oldRun(o: JsonObject, sessions: Map<String, RunSession>): RunRecord {
        val key = o.text("session")!!
        val run = o.number("runSec")!!.roundToInt()
        val session = sessions[key]
        return RunRecord(
            o.text("id")!!.also { require(it.isNotBlank()) }, Instant.parse(o.text("at")!!).toEpochMilli(), LocalDate.parse(o.text("day")!!), key,
            when {
                run == 0 -> RunKind.STRENGTH
                session != null && session.kind != RunKind.STRENGTH -> session.kind
                key == StarterPlan.FREE -> RunKind.FREE
                key.endsWith("-E") -> RunKind.EASY
                key.endsWith("-F") -> RunKind.VARIED
                key.endsWith("-L") -> RunKind.LONG
                else -> RunKind.OTHER
            },
            Regex("[wm](\\d+).*").matchEntire(key)?.groupValues?.get(1)?.toIntOrNull() ?: 0, run, o.number("totalSec")?.roundToInt() ?: run,
            o.number("km")?.takeIf { it > 0 }, o.number("effort")?.toInt()?.takeIf { it in 1..5 }, o.text("note").orEmpty(), o.text("complete") == "true",
        )
    }

    companion object {
        private const val CHOICES = "choices"
        private const val PLAN = "plan"
        /** The session of a workout that is in no plan. */
        private const val HOME = "home"
        private const val MAX_PLAN = 450_000
        private const val MAX_PLACE = 420
        private const val OLD_PREFIX = "sayedhelth"
        private const val OLD_RUNS = "$OLD_PREFIX-run-v1"
        private const val OLD_PLAN = "$OLD_PREFIX-kmplan-v1"

        private fun RunRecord.toRow() =
            RunEntity(id, at, day.toEpochDay(), session, kind.name, week, runSeconds, totalSeconds, km, effort, note, complete)

        private fun RunEntity.toRecord() = RunRecord(
            id, at, LocalDate.ofEpochDay(day), session, RunKind.entries.firstOrNull { it.name == kind } ?: RunKind.OTHER, week, runSeconds, totalSeconds,
            km, effort, note, complete,
        )

        private fun RunRecord.saved() = SavedRun(id, at, day.toString(), session, kind.name, week, runSeconds, totalSeconds, km, effort, note, complete)

        private fun SavedRun.toRecord() = RunRecord(
            id.also { require(it.isNotBlank()) }, at, LocalDate.parse(day), session, RunKind.valueOf(kind), week, runSeconds, totalSeconds, km, effort, note, complete,
        )
    }
}
