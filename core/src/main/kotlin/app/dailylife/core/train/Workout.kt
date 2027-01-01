package app.dailylife.core.train

import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.RunSession
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One exercise. The first four are for warming up; those of the gym need a bar, a bench or dumbbells. */
enum class Move {
    WARM_MARCH, WARM_ARMS, WARM_SQUAT, WARM_LUNGE,
    SQUAT, SQUAT_ONE, PUSH_KNEES, PUSH, PUSH_FEET, BRIDGE, BRIDGE_FAR, BRIDGE_ONE, BRIDGE_ONE_FAR, ROW, ROW_FAR, CALF, CALF_ONE, CALF_STEP,
    PLANK_KNEES, PLANK, PLANK_LEG, SPLIT, SPLIT_CHAIR, PIKE, PIKE_FEET, SNOW, SNOW_BOTTLES, CALF_BENT, CALF_BENT_ONE, SIDE_KNEES, SIDE, SIDE_LEG,
    GYM_ROW_HIGH, GYM_ROW, GYM_PUSH, GYM_SPLIT, GYM_SPLIT_DB, GYM_ONE_ROW, GYM_HINGE,
}

/** One version of an exercise: from [low] to [high] times, or seconds when it is [held]. [sides]: that much on each side. */
data class Rung(val move: Move, val low: Int, val high: Int, val slow: Boolean = false, val sides: Boolean = false, val held: Boolean = false) {
    /** How much is added for one good workout. */
    val step: Int get() = if (held) 5 else 1
}

/** A place in a workout: the same muscles, from the easiest version to the hardest. [start]: where a new user begins. */
enum class Slot(val rungs: List<Rung>, val start: Int = 0) {
    SQUAT(listOf(Rung(Move.SQUAT, 8, 15), Rung(Move.SQUAT, 8, 15, slow = true), Rung(Move.SQUAT_ONE, 5, 10, sides = true))),
    PUSH(listOf(Rung(Move.PUSH_KNEES, 5, 12), Rung(Move.PUSH, 5, 12), Rung(Move.PUSH, 5, 12, slow = true), Rung(Move.PUSH_FEET, 5, 12)), 1),
    BRIDGE(listOf(Rung(Move.BRIDGE, 10, 15), Rung(Move.BRIDGE, 10, 15, slow = true), Rung(Move.BRIDGE_FAR, 8, 15))),
    ROW(listOf(Rung(Move.ROW, 8, 12), Rung(Move.ROW, 8, 12, slow = true), Rung(Move.ROW_FAR, 8, 12))),
    CALF(
        listOf(
            Rung(Move.CALF, 10, 15), Rung(Move.CALF_ONE, 8, 15, sides = true), Rung(Move.CALF_ONE, 8, 15, slow = true, sides = true),
            Rung(Move.CALF_STEP, 8, 15, sides = true),
        ),
        1,
    ),
    PLANK(listOf(Rung(Move.PLANK_KNEES, 20, 40, held = true), Rung(Move.PLANK, 20, 40, held = true), Rung(Move.PLANK_LEG, 20, 40, held = true)), 1),
    SPLIT(listOf(Rung(Move.SPLIT, 8, 12, sides = true), Rung(Move.SPLIT, 8, 12, slow = true, sides = true), Rung(Move.SPLIT_CHAIR, 6, 12, sides = true))),
    PIKE(listOf(Rung(Move.PUSH_KNEES, 5, 12), Rung(Move.PIKE, 5, 10), Rung(Move.PIKE, 5, 10, slow = true), Rung(Move.PIKE_FEET, 5, 10)), 1),
    BRIDGE_ONE(listOf(Rung(Move.BRIDGE, 10, 15, slow = true), Rung(Move.BRIDGE_ONE, 6, 12, sides = true), Rung(Move.BRIDGE_ONE_FAR, 6, 12, sides = true)), 1),
    SNOW(listOf(Rung(Move.SNOW, 8, 12), Rung(Move.SNOW, 8, 12, slow = true), Rung(Move.SNOW_BOTTLES, 8, 12))),
    CALF_BENT(listOf(Rung(Move.CALF_BENT, 10, 15), Rung(Move.CALF_BENT, 10, 15, slow = true), Rung(Move.CALF_BENT_ONE, 8, 15, sides = true))),
    SIDE(
        listOf(
            Rung(Move.SIDE_KNEES, 15, 30, sides = true, held = true), Rung(Move.SIDE, 15, 30, sides = true, held = true),
            Rung(Move.SIDE_LEG, 15, 30, sides = true, held = true),
        ),
        1,
    ),
    GYM_ROW(listOf(Rung(Move.GYM_ROW_HIGH, 6, 10), Rung(Move.GYM_ROW, 6, 10), Rung(Move.GYM_ROW, 6, 10, slow = true)), 1),
    GYM_PUSH(listOf(Rung(Move.PUSH_KNEES, 6, 12), Rung(Move.PUSH, 6, 12), Rung(Move.GYM_PUSH, 6, 12), Rung(Move.GYM_PUSH, 6, 12, slow = true)), 2),
    GYM_SPLIT(listOf(Rung(Move.SPLIT, 6, 10, sides = true), Rung(Move.GYM_SPLIT, 6, 10, sides = true), Rung(Move.GYM_SPLIT_DB, 6, 10, sides = true)), 1),
    GYM_ONE_ROW(listOf(Rung(Move.GYM_ONE_ROW, 8, 10, sides = true))),
    GYM_HINGE(listOf(Rung(Move.GYM_HINGE, 8, 10))),
}

/** [mark]: in the log. [rest]: seconds after each pair. */
enum class Workout(val pairs: List<Pair<Slot, Slot>>, internal val mark: String, val rest: Int = LiveWorkout.REST) {
    A(listOf(Slot.SQUAT to Slot.PUSH, Slot.BRIDGE to Slot.ROW, Slot.CALF to Slot.PLANK), "A"),
    B(listOf(Slot.SPLIT to Slot.PIKE, Slot.BRIDGE_ONE to Slot.SNOW, Slot.CALF_BENT to Slot.SIDE), "B"),
    /** In the log it is not "G": that is a day at the gym without a workout of the app. */
    GYM(listOf(Slot.GYM_ROW to Slot.GYM_PUSH, Slot.GYM_SPLIT to Slot.GYM_ONE_ROW, Slot.GYM_HINGE to Slot.SIDE), "W", 120),
}

/** Which version of an exercise, and how many times or seconds of it. */
data class Place(val rung: Int, val target: Int)

fun Slot.fit(p: Place?): Place {
    val at = p ?: Place(start, rungs[start].low)
    val rung = at.rung.coerceIn(rungs.indices)
    return Place(rung, at.target.coerceIn(rungs[rung].low, rungs[rung].high))
}

fun Slot.rung(p: Place): Rung = rungs[fit(p).rung]

private val Rung.middle: Int get() = low + (high - low) / 2 / step * step

fun Slot.easier(p: Place): Place = if (p.rung <= 0) p else Place(p.rung - 1, rungs[p.rung - 1].middle)
fun Slot.harder(p: Place): Place = if (p.rung >= rungs.lastIndex) p else Place(p.rung + 1, rungs[p.rung + 1].low)

enum class Felt { EASY, GOOD, HARD }

/** What comes next time: more, then slower, then a harder version; less when it was hard. */
fun Slot.after(p: Place, felt: Felt): Place {
    val at = fit(p)
    val r = rungs[at.rung]
    return when (felt) {
        Felt.HARD -> if (at.target > r.low) at.copy(target = maxOf(r.low, at.target - r.step)) else easier(at)
        else -> if (at.target >= r.high) harder(at) else at.copy(target = minOf(r.high, at.target + r.step * if (felt == Felt.EASY) 2 else 1))
    }
}

/** What a strength day in the log was. The marks are part of the id, so a saved copy keeps them. */
object TrainLog {
    fun id(workout: Workout?, at: Long) = "t${workout?.mark ?: "G"}$at"
    fun workout(r: RunRecord): Workout? = Workout.entries.firstOrNull { r.kind == RunKind.STRENGTH && r.id.startsWith("t${it.mark}") }
    fun gym(r: RunRecord): Boolean = r.kind == RunKind.STRENGTH && r.id.startsWith("tG")

    private fun whole(log: List<RunRecord>) = log.filter { workout(it) != null && it.complete }

    /** The one that was not done last. The gym does not change whose turn it is. */
    fun next(log: List<RunRecord>): Workout = if (whole(log).filter { workout(it) != Workout.GYM }.maxByOrNull { it.at }?.let(::workout) == Workout.A) Workout.B else Workout.A

    /** Two in the first two weeks, which are four workouts, and after three weeks without any; otherwise three. */
    fun rounds(log: List<RunRecord>, today: LocalDate): Int {
        val done = whole(log)
        val last = days(log).maxOrNull()
        return if (done.size < FIRST || last == null || ChronoUnit.DAYS.between(last, today) >= LONG_AGO) 2 else 3
    }

    /** The days with a strength training of any kind. */
    fun days(log: List<RunRecord>): Set<LocalDate> = log.filter { it.kind == RunKind.STRENGTH && it.complete }.map { it.day }.toSet()

    private const val FIRST = 4
    private const val LONG_AGO = 21
}

/**
 * The day for the next workout: two in a week with a day between them, on days with an easy run or none, and never on the day
 * before a long run or a race. [runs]: the runs to come, and [done] the log.
 */
fun trainDay(today: LocalDate, runs: List<Pair<LocalDate, RunSession>>, done: List<RunRecord>): LocalDate {
    val trained = TrainLog.days(done)
    val heavy = setOf(RunKind.LONG, RunKind.RACE, RunKind.SPEED, RunKind.VARIED)
    val hard = runs.filter { it.second.kind in heavy }.map { it.first }.toSet() + done.filter { it.kind in heavy }.map { it.day }
    fun week(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun rested(d: LocalDate) = trained.none { ChronoUnit.DAYS.between(it, d) in 0..1 }
    fun room(d: LocalDate) = trained.count { week(it) == week(d) } < A_WEEK
    val ahead = generateSequence(today) { it.plusDays(1) }.take(LOOK).filter { rested(it) && room(it) && !beforeLong(it, runs) }.toList()
    // Someone who runs hard on most days still gets a day.
    return ahead.firstOrNull { it !in hard } ?: ahead.firstOrNull() ?: today.plusDays(LOOK.toLong())
}

fun beforeLong(day: LocalDate, runs: List<Pair<LocalDate, RunSession>>): Boolean = runs.any { (d, s) ->
    s.kind == RunKind.LONG && d == day.plusDays(1) || s.kind == RunKind.RACE && ChronoUnit.DAYS.between(day, d) in 0..3
}

private const val A_WEEK = 2
private const val LOOK = 15
