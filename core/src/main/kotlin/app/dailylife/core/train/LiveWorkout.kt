package app.dailylife.core.train

enum class Phase { WARM, READY, WORK, REST }

/**
 * One thing to do now. Without [seconds] it waits for a tap. [side]: 1 and 2 when a held exercise changes sides.
 * [set]: the number of the set it belongs to, and -1 for none.
 */
data class TrainStep(val phase: Phase, val seconds: Int?, val move: Move, val slot: Slot? = null, val round: Int = 0, val side: Int = 0, val set: Int = -1)

sealed interface TrainCue {
    /** [step] begins; [next] is the exercise after it. */
    data class Begin(val step: TrainStep, val next: TrainStep?) : TrainCue
    /** One of the last three seconds. */
    data object Tick : TrainCue
    data object Finished : TrainCue
}

/** A workout that is going on. Every function gives the new one and what to say. [at]: the clock of the last look. */
data class LiveWorkout(
    val id: String, val workout: Workout, val rounds: Int, val places: Map<Slot, Place>, val noRow: Boolean, val startedAt: Long, val at: Long,
    val step: Int = 0, val stepMs: Long = 0, val elapsed: Long = 0, val paused: Boolean = false, val done: Set<Int> = emptySet(), val touched: Set<Slot> = emptySet(),
) {
    val pairs: List<Pair<Slot, Slot>> get() = workout.with(noRow)
    val steps: List<TrainStep> = steps(pairs, rounds, places, workout.rest)
    val current: TrainStep? get() = steps.getOrNull(step)
    val finished: Boolean get() = step >= steps.size
    val sets: Int get() = pairs.size * 2 * rounds

    /** Enough of it to count as a workout. */
    val enough: Boolean get() = done.size * 2 > sets
    val secondsLeft: Int? get() = current?.seconds?.let { ((it * 1000L - stepMs + 999) / 1000).toInt().coerceAtLeast(0) }

    fun place(slot: Slot): Place = slot.fit(places[slot])
    /** The exercise after this one. */
    val upcoming: TrainStep? get() = steps.drop(step + 1).firstOrNull { it.phase == Phase.WORK && it.set != current?.set }

    fun tick(now: Long): Pair<LiveWorkout, List<TrainCue>> {
        var dt = (now - at).coerceAtLeast(0)
        if (paused || finished) return copy(at = now) to emptyList()
        var w = copy(at = now)
        var begun = false
        while (true) {
            val seconds = w.current?.seconds
            if (seconds == null) {
                // Waiting for a tap: a phone that was put away does not make the workout hours long.
                val more = dt.coerceAtMost((LONGEST - w.stepMs).coerceAtLeast(0))
                w = w.copy(stepMs = w.stepMs + more, elapsed = w.elapsed + more)
                break
            }
            val left = seconds * 1000L - w.stepMs
            if (dt < left) {
                w = w.copy(stepMs = w.stepMs + dt, elapsed = w.elapsed + dt)
                break
            }
            dt -= left
            w = w.copy(elapsed = w.elapsed + left).advance(true)
            begun = true
            if (w.finished) break
        }
        val left = w.secondsLeft
        val cues = when {
            begun -> listOf(w.cue())
            left != null && left in 1..3 && secondsLeft.let { it != null && it > left } -> listOf(TrainCue.Tick)
            else -> emptyList()
        }
        return w to cues
    }

    private fun cue(): TrainCue = current?.let { TrainCue.Begin(it, upcoming) } ?: TrainCue.Finished

    /** What is to be said when it begins or is opened again. */
    fun now(): List<TrainCue> = listOf(cue())

    private fun advance(did: Boolean): LiveWorkout {
        val s = current ?: return this
        val last = s.phase == Phase.WORK && steps.getOrNull(step + 1)?.set != s.set
        return copy(step = step + 1, stepMs = 0, done = if (did && last) done + s.set else done)
    }

    /** The user is done with this step. */
    fun next(now: Long): Pair<LiveWorkout, List<TrainCue>> = tick(now).first.let { w ->
        if (w.step != step || w.finished) w to w.now() else w.copy(paused = false).advance(true).let { it to it.now() }
    }

    /** Leaves out what is on now: a whole set, with both its sides. */
    fun skip(now: Long): Pair<LiveWorkout, List<TrainCue>> {
        var w = tick(now).first
        if (w.step != step || w.finished) return w to w.now()
        w = w.copy(paused = false)
        val phase = w.current!!.phase
        val set = w.current!!.set
        do w = w.advance(false) while (w.current != null && (if (phase == Phase.WARM) w.current!!.phase == Phase.WARM else set >= 0 && w.current!!.set == set))
        return w to w.now()
    }

    fun pause(now: Long): LiveWorkout = tick(now).first.copy(paused = true)
    fun resume(now: Long): LiveWorkout = copy(paused = false, at = now)

    /** Another version of what is on now, from this set on. */
    fun change(now: Long, harder: Boolean): Pair<LiveWorkout, List<TrainCue>> {
        val w = tick(now).first
        val slot = w.current?.slot?.takeIf { w.step == step } ?: return w to emptyList()
        val old = w.place(slot)
        val new = if (harder) slot.harder(old) else slot.easier(old)
        if (new == old) return w to emptyList()
        return w.copy(places = w.places + (slot to new), touched = w.touched + slot).again()
    }

    /** Nothing safe to pull on: snow angels in place of the row, or the row again. */
    fun row(now: Long, noRow: Boolean): Pair<LiveWorkout, List<TrainCue>> = tick(now).first.copy(noRow = noRow).again()

    /** From the beginning of the set that is on now. */
    private fun again(): Pair<LiveWorkout, List<TrainCue>> {
        val set = current?.set?.takeIf { it >= 0 } ?: return this to emptyList()
        val w = copy(step = steps.indexOfFirst { it.set == set }, stepMs = 0)
        return w to w.now()
    }

    /** The places for next time. What was not done in full stays as it is, unless it was too hard. */
    fun after(felt: Felt): Map<Slot, Place> = pairs.flatMap { it.toList() }.associateWith { slot ->
        val all = steps.filter { it.slot == slot }.map { it.set }.toSet()
        val whole = all.all { it in done }
        val some = all.any { it in done }
        if (slot !in touched && (whole || some && felt == Felt.HARD)) slot.after(place(slot), felt) else place(slot)
    }

    companion object {
        private const val LONGEST = 5 * 60_000L
        const val REST = 75
        private const val WARM = 45
        private const val TO_FLOOR = 10
        private const val TO_SIDE = 5

        private fun steps(pairs: List<Pair<Slot, Slot>>, rounds: Int, places: Map<Slot, Place>, rest: Int): List<TrainStep> = buildList {
            listOf(Move.WARM_MARCH, Move.WARM_ARMS, Move.WARM_SQUAT, Move.WARM_LUNGE).forEach { add(TrainStep(Phase.WARM, WARM, it)) }
            var set = 0
            pairs.forEachIndexed { p, pair ->
                for (round in 1..rounds) {
                    if (p > 0 || round > 1) add(TrainStep(Phase.REST, rest, pair.first.let { it.rung(it.fit(places[it])).move }, round = round))
                    for (slot in pair.toList()) {
                        val place = slot.fit(places[slot])
                        val r = slot.rung(place)
                        if (!r.held) add(TrainStep(Phase.WORK, null, r.move, slot, round, 0, set))
                        else for (side in if (r.sides) 1..2 else 0..0) {
                            add(TrainStep(Phase.READY, if (side == 2) TO_SIDE else TO_FLOOR, r.move, slot, round, side, set))
                            add(TrainStep(Phase.WORK, place.target, r.move, slot, round, side, set))
                        }
                        set++
                    }
                }
            }
        }

        fun start(id: String, workout: Workout, rounds: Int, places: Map<Slot, Place>, noRow: Boolean, startedAt: Long, now: Long) =
            LiveWorkout(id, workout, rounds, places, noRow, startedAt, now)

        /** About how long it takes, in minutes, to the nearest five. */
        fun minutes(workout: Workout, rounds: Int, places: Map<Slot, Place>, noRow: Boolean): Int {
            val seconds = steps(workout.with(noRow), rounds, places, workout.rest).sumOf { s ->
                s.seconds ?: s.slot!!.let { slot ->
                    val r = slot.rung(slot.fit(places[slot]))
                    slot.fit(places[slot]).target * (if (r.slow) 6 else 4) * (if (r.sides) 2 else 1) + TO_FLOOR
                }
            }
            return ((seconds + 150) / 300 * 5).coerceAtLeast(5)
        }
    }
}

fun Workout.with(noRow: Boolean): List<Pair<Slot, Slot>> = if (!noRow) pairs else pairs.map { (a, b) -> a to if (b == Slot.ROW) Slot.SNOW else b }
