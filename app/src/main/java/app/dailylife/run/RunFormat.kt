package app.dailylife.run

import java.time.LocalTime
import app.dailylife.core.run.GpsPoint
import app.dailylife.core.run.GpsState
import app.dailylife.core.run.LiveRun
import app.dailylife.core.run.PaceRange
import app.dailylife.core.run.PaceSample
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunLoad
import app.dailylife.core.run.RunPlan
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.RunStep
import app.dailylife.core.run.RunWeek
import app.dailylife.core.run.StepKind
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.Place
import app.dailylife.core.train.Slot
import app.dailylife.core.train.Workout
import app.dailylife.core.train.fit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal val RunJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.number(key: String): Double? = text(key)?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }
internal fun JsonObject.part(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

/** [unread]: the days, as "3 wed", with something this app does not understand. */
internal class PlanRead(val plan: RunPlan, val unread: List<String>)

/**
 * Reads the user's own plan file, in the format of the old running app. The plan is never part of the app.
 * Null when it is not such a file. What cannot be understood is left out and told, not guessed.
 */
internal fun readPlan(root: JsonObject): PlanRead? {
    if (root.text("format") != PLAN_FORMAT) return null
    val weeks = root.list("weeks").map { it as? JsonObject ?: return null }
    if (weeks.isEmpty() || weeks.size > MAX_WEEKS || weeks.any { it.list("days").size != 7 }) return null
    val unread = mutableListOf<String>()
    val read = weeks.mapIndexed { i, w ->
        val n = w.number("n")?.toInt() ?: (i + 1)
        RunWeek(
            n, w.text("phase"), w.number("total") ?: 0.0,
            w.list("days").mapIndexedNotNull { d, day ->
                runCatching { session("m$n${"abcdefg"[d]}", n, day as JsonObject) }.getOrElse { unread += "$n ${WeekDays[d]}"; null }
            },
        )
    }
    val plan = RunPlan(read, root.part("paces").orEmpty().mapValues { (_, p) -> paces(p) }.filterValues { it.isNotEmpty() }, root.text("title").orEmpty())
    if (plan.sessions.none { it.runs }) return null
    return PlanRead(plan, unread)
}

private fun paces(goal: JsonElement): Map<StepKind, PaceRange> {
    fun seconds(e: JsonElement): Int? = (e as? JsonPrimitive)?.contentOrNull?.split(':')?.mapNotNull { it.trim().toIntOrNull() }
        ?.takeIf { it.size == 2 && it[1] in 0..59 }?.let { it[0] * 60 + it[1] }
    return listOf("easy" to StepKind.EASY, "mp" to StepKind.MARATHON, "interval" to StepKind.FAST).mapNotNull { (name, kind) ->
        val range = (goal as? JsonObject)?.list(name)?.mapNotNull(::seconds)?.takeIf { it.size == 2 } ?: return@mapNotNull null
        kind to PaceRange(range.min(), range.max())
    }.toMap()
}

/** Null on a rest day; throws when the day holds something that cannot be read. */
private fun session(key: String, week: Int, day: JsonObject): RunSession? {
    val items = day.list("items").map { it as JsonObject }
    if (items.isEmpty()) return null
    val strength = items.firstOrNull { it.text("t") == "strength" }?.number("min")?.toInt() ?: 0
    val load = when (day.text("load")) { "high" -> RunLoad.HIGH; "medium" -> RunLoad.MEDIUM; else -> RunLoad.LOW }
    val run = items.filter { it.text("t") != "strength" }.also { require(it.size <= 1) }.firstOrNull()
        ?: return RunSession(key, week, RunKind.STRENGTH, emptyList(), strength = strength.also { require(it > 0) }, load = load)
    fun JsonObject.need(name: String) = number(name)!!.also { require(it > 0) }
    fun kind(pace: String?) = when (pace) { "easy" -> StepKind.EASY; "mp" -> StepKind.MARATHON; "interval" -> StepKind.FAST; else -> error("pace") }
    fun far(kind: StepKind, km: Double) = RunStep(kind, metres = (km * 1000).roundToInt())
    fun whole(kind: RunKind, steps: List<RunStep>) =
        RunSession(key, week, kind, steps, run.need("km"), strides = run.number("strides")?.toInt()?.coerceIn(0, 20) ?: 0, strength = strength, load = load)
    return when (run.text("t")) {
        "easy" -> whole(RunKind.EASY, listOf(far(StepKind.EASY, run.need("km"))))
        "race" -> whole(RunKind.RACE, listOf(far(StepKind.MARATHON, run.need("km"))))
        "long" -> whole(
            RunKind.LONG,
            run.list("parts").map { it as JsonObject }.map { far(kind(it.text("p")), it.need("km")) }.ifEmpty { listOf(far(StepKind.EASY, run.need("km"))) },
        )
        "speed" -> {
            val reps = run.need("reps").toInt()
            require(reps in 1..60)
            val work = run.part("work")!!
            val fast = kind(run.text("wp") ?: "interval")
            fun minutes(name: String, kind: StepKind) = run.number(name)?.takeIf { it > 0 }?.let { RunStep(kind, (it * 60).roundToInt()) }
            RunSession(
                key, week, RunKind.SPEED,
                listOfNotNull(minutes("warm", StepKind.WARM_EASY)) + (1..reps).flatMap { i ->
                    listOfNotNull(
                        if (work.number("m") != null) RunStep(fast, metres = work.need("m").roundToInt(), rep = i, reps = reps)
                        else RunStep(fast, (work.need("min") * 60).roundToInt(), rep = i, reps = reps),
                        minutes("rec", StepKind.REST)?.copy(rep = i, reps = reps),
                    )
                } + listOfNotNull(minutes("cool", StepKind.COOL_EASY)),
                run.number("km") ?: run.number("estKm") ?: 0.0, kmIsGuess = true, strength = strength, load = load,
            )
        }
        else -> error("item")
    }
}

internal const val PLAN_FORMAT = "sayedhelth-plan-1"
private const val MAX_WEEKS = 60
private val WeekDays = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

/** What the user chose, and where they are in each of the two plans. [marathon]: the plan from the file is used, not the starter one. */
@Serializable
data class RunChoices(
    val marathon: Boolean = false, val starterAt: Int = 0, val marathonAt: Int = 0, val goal: String? = null,
    val days: List<Int> = listOf(1, 3, 6), val date: String? = null, val voice: Boolean = true, val sound: Boolean = true, val vibrate: Boolean = true,
    /** How fast the voice speaks, in percent of the voice's own speed. */
    val rate: Int = NORMAL_RATE,
    /** When the user usually runs, or null. */
    val time: String? = null,
    /** Where the user is with the body exercises. */
    val train: TrainChoices = TrainChoices(),
    val start: StartChoice = StartChoice(),
) {
    internal val voiceRate: Int get() = rate.coerceIn(50, 150)

    internal val runDays: Set<DayOfWeek> get() = days.filter { it in 1..7 }.map(DayOfWeek::of).toSet()
    internal val usual: LocalTime? get() = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    internal val movedTo: LocalDate? get() = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    internal companion object {
        const val NORMAL_RATE = 85
        val Rates = listOf(70, NORMAL_RATE, 105)
    }
}

/**
 * [day]: when the user last chose where to begin. [later]: does not want to be asked. [seen]: the time of the last run the user was
 * asked about, whether the plan is too easy or too hard.
 */
@Serializable
data class StartChoice(val day: String? = null, val later: Boolean = false, val seen: Long = 0) {
    internal val date: LocalDate? get() = day?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}

@Serializable
data class SavedPlace(val rung: Int, val target: Int)

/** [places]: by the name of the [Slot]. [noRow]: there is nothing safe to pull on. [gym]: the workout of the gym in place of A and B. */
@Serializable
data class TrainChoices(val places: Map<String, SavedPlace> = emptyMap(), val noRow: Boolean = false, val gym: Boolean = false) {
    internal val known: Map<Slot, Place> get() = places.toPlaces()
    internal fun with(new: Map<Slot, Place>) = copy(places = places + new.toSaved())
}

internal fun Map<String, SavedPlace>.toPlaces(): Map<Slot, Place> =
    Slot.entries.mapNotNull { s -> this[s.name]?.let { s to s.fit(Place(it.rung, it.target)) } }.toMap()
internal fun Map<Slot, Place>.toSaved() = map { (s, p) -> s.name to SavedPlace(p.rung, p.target) }.toMap()

/** The workout that is going on, as it is kept in a file. */
@Serializable
internal data class WorkoutDto(
    val id: String, val workout: Workout, val rounds: Int, val places: Map<String, SavedPlace>, val noRow: Boolean, val startedAt: Long, val step: Int,
    val stepMs: Long, val elapsed: Long, val done: List<Int>, val touched: List<String>, val ended: Boolean,
) {
    /** It waits for the user: nobody knows what happened while the app was closed. */
    fun toWorkout(now: Long) = LiveWorkout(
        id, workout, rounds, places.toPlaces(), noRow, startedAt, now, step.coerceAtLeast(0), stepMs, elapsed, true, done.toSet(),
        Slot.entries.filter { it.name in touched }.toSet(),
    )
}

internal fun LiveWorkout.toDto(ended: Boolean) =
    WorkoutDto(id, workout, rounds, places.toSaved(), noRow, startedAt, step, stepMs, elapsed, done.toList(), touched.map { it.name }, ended)

@Serializable
internal data class SavedRun(
    val id: String, val at: Long, val day: String, val session: String, val kind: String, val week: Int, val runSeconds: Int, val totalSeconds: Int,
    val km: Double? = null, val effort: Int? = null, val note: String = "", val complete: Boolean = true,
)

/** Everything about running in one file. */
@Serializable
internal data class SavedRuns(val dailyLifeRuns: Int, val choices: RunChoices, val plan: JsonObject? = null, val runs: List<JsonObject> = emptyList())

@Serializable
internal data class StepDto(val kind: StepKind, val seconds: Int? = null, val metres: Int? = null, val rep: Int = 0, val reps: Int = 0, val fast: Int? = null, val slow: Int? = null)

/** The run that is going on, as it is kept in a file. [savedAt] and [startedAt] are times of day, everything else is a length. */
@Serializable
internal data class LiveDto(
    val id: String, val savedAt: Long, val startedAt: Long, val ended: Boolean, val key: String, val week: Int, val kind: RunKind, val km: Double,
    val kmIsGuess: Boolean, val strides: Int, val strength: Int, val load: RunLoad, val steps: List<StepDto>, val paused: Boolean, val elapsed: Long,
    val running: Long, val metres: Double, val step: Int, val stepMs: Long, val stepMetres: Double, val repsDone: Int, val lat: Double? = null,
    val lon: Double? = null, val kmSaid: Int, val fastSaidAt: Long, val announced: Int, val oneMinuteSaid: Int, val halfSaid: Boolean,
    val strideMs: Long, val strideSignals: Int,
) {
    /** [now]: what the clock of the run says at [savedAt]. */
    fun toRun(now: Long) = LiveRun(
        id, RunSession(key, week, kind, steps.map { RunStep(it.kind, it.seconds, it.metres, it.rep, it.reps) }, km, kmIsGuess, strides, strength, load),
        steps.map { s -> s.fast?.let { PaceRange(it, s.slow ?: it) } }, startedAt, now, paused, elapsed, running, metres, step, stepMs, stepMetres, repsDone,
        if (lat != null && lon != null) GpsPoint(lat, lon, now) else null, GpsState.SEARCHING, listOf(PaceSample(elapsed, metres)),
        kmSaid, fastSaidAt, announced, oneMinuteSaid, halfSaid, strideMs, strideSignals,
    )
}

internal fun LiveRun.toDto(savedAt: Long, ended: Boolean) = LiveDto(
    id, savedAt, startedAt, ended, session.key, session.week, session.kind, session.km, session.kmIsGuess, session.strides, session.strength, session.load,
    steps.mapIndexed { i, s -> StepDto(s.kind, s.seconds, s.metres, s.rep, s.reps, paces.getOrNull(i)?.fast, paces.getOrNull(i)?.slow) },
    paused, elapsed, running, metres, step, stepMs, stepMetres, repsDone, point?.lat, point?.lon, kmSaid, fastSaidAt, announced, oneMinuteSaid, halfSaid,
    strideMs, strideSignals,
)
