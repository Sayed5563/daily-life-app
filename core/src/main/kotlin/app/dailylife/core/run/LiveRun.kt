package app.dailylife.core.run

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Something to tell the runner, by voice, sound and vibration. */
sealed interface RunCue {
    data class Part(val step: RunStep, val pace: PaceRange?) : RunCue
    data class Kilometre(val number: Int, val pace: Int) : RunCue
    data object TooFast : RunCue
    data object OneMinute : RunCue
    data object Halfway : RunCue
    data object Strides : RunCue
    data object StrideGo : RunCue
    data object StrideStop : RunCue
    /** The planned distance is reached; the run goes on until the user ends it. */
    data object Target : RunCue
    data object Finished : RunCue
    data object Paused : RunCue
    data object Resumed : RunCue
}

enum class GpsState { OFF, SEARCHING, WEAK, GOOD }

data class GpsPoint(val lat: Double, val lon: Double, val at: Long)
data class PaceSample(val ms: Long, val metres: Double)

/**
 * A run that is going on, moved forward by [tick] and [fix]. It holds everything needed to go on after the app was closed.
 * Times are in milliseconds of any clock that only goes forward; [lastAt] is the last moment that was counted.
 */
data class LiveRun(
    val id: String, val session: RunSession, val paces: List<PaceRange?>, val startedAt: Long, val lastAt: Long,
    val paused: Boolean = false, val elapsed: Long = 0, val running: Long = 0, val metres: Double = 0.0,
    val step: Int = 0, val stepMs: Long = 0, val stepMetres: Double = 0.0, val repsDone: Int = 0,
    val point: GpsPoint? = null, val gps: GpsState = GpsState.SEARCHING, val samples: List<PaceSample> = emptyList(),
    val kmSaid: Int = 0, val fastSaidAt: Long = -TOO_FAST_EVERY, val announced: Int = -1, val oneMinuteSaid: Int = -1, val halfSaid: Boolean = false,
    /** Milliseconds since the strides began, or -1; and how many of their signals were given. */
    val strideMs: Long = -1, val strideSignals: Int = 0,
) {
    val steps: List<RunStep> get() = session.steps
    val current: RunStep? get() = steps.getOrNull(step)
    val following: RunStep? get() = steps.getOrNull(step + 1)
    val finished: Boolean get() = step >= steps.size
    val pace: PaceRange? get() = paces.getOrNull(step)

    /** Seconds or metres left of the current part. */
    val secondsLeft: Int? get() = current?.seconds?.let { max(0, ((it * 1000L - stepMs + 999) / 1000).toInt()) }
    val metresLeft: Int? get() = current?.metres?.let { max(0, (it - stepMetres).toInt()) }

    /** Seconds for a kilometre over the last minute, or null while standing or just started. */
    val paceNow: Int? get() = samples.firstOrNull()?.let { s -> (metres - s.metres).takeIf { it > 30 }?.let { ((elapsed - s.ms) / it).toInt() } }
    val averagePace: Int? get() = metres.takeIf { it > 50 }?.let { (elapsed / it).toInt() }

    /** Which stride is on: null when none. True: fast; false: easy in between. */
    val stride: Boolean? get() = if (strideMs < 0 || strideMs >= session.strides * STRIDE_CYCLE) null else strideMs % STRIDE_CYCLE < STRIDE_GO

    /** Enough of the plan was done for it to go on: three quarters. [km]: the distance as the user corrected it. */
    fun complete(km: Double = metres / 1000): Boolean = when {
        session.kind == RunKind.FREE -> true
        session.kind == RunKind.SPEED -> steps.maxOf { it.reps }.let { it == 0 || repsDone >= it * ENOUGH }
        session.km > 0 -> km >= session.km * ENOUGH
        else -> running >= session.runSeconds * 1000L * ENOUGH
    }

    fun tick(now: Long): Pair<LiveRun, List<RunCue>> = advance(now, null)

    /** A position from the phone, [accuracy] in metres. [at]: when it was measured, which can be before it arrived. */
    fun fix(lat: Double, lon: Double, accuracy: Float, now: Long, at: Long = now): Pair<LiveRun, List<RunCue>> {
        if (accuracy > MAX_ACCURACY) return copy(gps = GpsState.WEAK).advance(now, null)
        val here = GpsPoint(lat, lon, at)
        val found = copy(gps = GpsState.GOOD)
        if (paused) return found.copy(point = null).advance(now, null)
        val from = point ?: return found.copy(point = here).advance(now, null)
        val moved = distance(from, here)
        return when {
            // Faster than anybody runs: the position jumped.
            moved / max(0.5, (at - from.at) / 1000.0) > MAX_SPEED -> found.copy(point = here).advance(now, null)
            // Standing still, or no more than the position's own trembling.
            moved < max(3.0, accuracy * 0.3) -> found.advance(now, null)
            else -> found.copy(point = here).advance(now, moved)
        }
    }

    fun pause(now: Long): Pair<LiveRun, List<RunCue>> {
        if (paused || finished && !openEnded) return this to emptyList()
        val (run, cues) = tick(now)
        return run.copy(paused = true, point = null, samples = emptyList()) to cues + RunCue.Paused
    }

    fun resume(now: Long): Pair<LiveRun, List<RunCue>> =
        if (!paused || stopped) this to emptyList() else copy(paused = false, lastAt = now, point = null, samples = emptyList()) to listOf(RunCue.Resumed)

    /** The user says this part is done. */
    fun nextStep(now: Long): Pair<LiveRun, List<RunCue>> {
        if (paused || finished) return this to emptyList()
        val (run, cues) = tick(now)
        // The clock may just have ended the part by itself.
        if (run.step != step) return run to cues
        val (after, more) = run.endStep(0, 0.0).settle()
        return after to cues + more
    }

    /** Distance runs go on past the plan; those that end with a timed part stop by themselves. */
    private val openEnded: Boolean get() = steps.last().metres != null
    val stopped: Boolean get() = finished && !openEnded || elapsed >= MAX_MS

    private fun advance(now: Long, moved: Double?): Pair<LiveRun, List<RunCue>> {
        if (paused) return copy(lastAt = max(now, lastAt)) to emptyList()
        val passed = max(0, now - lastAt)
        // Walking time inside a long gap is told apart when the parts are gone through in settle().
        return copy(
            lastAt = max(now, lastAt), elapsed = elapsed + passed, stepMs = stepMs + passed, metres = metres + (moved ?: 0.0),
            stepMetres = stepMetres + (moved ?: 0.0), running = running + if (finished || current!!.kind.running) passed else 0,
            strideMs = if (strideMs >= 0) strideMs + passed else -1,
        ).sampled(moved != null).settle()
    }

    private fun sampled(moved: Boolean): LiveRun {
        val all = if (moved || samples.isEmpty()) samples + PaceSample(elapsed, metres) else samples
        val from = all.indexOfLast { elapsed - it.ms >= PACE_MS }.coerceAtLeast(0)
        return copy(samples = all.drop(from))
    }

    /** Ends the current part, which was over [ms] and [far] ago. */
    private fun endStep(ms: Long, far: Double): LiveRun {
        val done = current!!
        val nextRuns = following?.kind?.running ?: true
        return copy(
            step = step + 1, stepMs = ms, stepMetres = far,
            running = running + if (done.kind.running == nextRuns) 0 else if (nextRuns) ms else -ms,
            repsDone = repsDone + if (done.reps > 0 && (done.kind == StepKind.FAST || done.kind == StepKind.STRONG || done.kind == StepKind.MARATHON)) 1 else 0,
        )
    }

    /** Goes through every part that is over, then says what is new. */
    private fun settle(): Pair<LiveRun, List<RunCue>> {
        var run = this
        while (true) {
            val now = run.current ?: break
            val ms = now.seconds?.let { run.stepMs - it * 1000L }
            val far = now.metres?.let { run.stepMetres - it }
            if (ms != null && ms >= 0) run = run.endStep(ms, 0.0) else if (far != null && far >= 0) run = run.endStep(0, far) else break
        }
        val cues = mutableListOf<RunCue>()
        val far = (run.metres / 1000).toInt()
        if (far > run.kmSaid) {
            run.averagePace?.let { cues += RunCue.Kilometre(far, it) }
            run = run.copy(kmSaid = far)
        }
        if (run.step != run.announced) {
            run = run.copy(announced = run.step)
            val now = run.current
            cues += if (now != null) RunCue.Part(now, run.pace) else if (run.openEnded) RunCue.Target else RunCue.Finished
        }
        if (run.elapsed >= MAX_MS && !run.finished) run = run.copy(step = run.steps.size, announced = run.steps.size)
        if (run.stopped) return run.copy(paused = true, point = null, samples = emptyList()) to cues
        val now = run.current ?: return run to cues
        if (now.seconds != null) {
            val left = now.seconds * 1000L - run.stepMs
            if (now.seconds >= 240 && left <= 60_000 && run.oneMinuteSaid != run.step) {
                run = run.copy(oneMinuteSaid = run.step)
                cues += RunCue.OneMinute
            }
            if (now.seconds >= 1200 && !run.halfSaid && left <= now.seconds * 500L) {
                run = run.copy(halfSaid = true)
                cues += RunCue.Halfway
            }
        }
        if (session.strides > 0 && session.km > 0) {
            if (run.strideMs < 0 && run.metres >= session.km * 500) {
                run = run.copy(strideMs = 0, strideSignals = 0)
                cues += RunCue.Strides
            }
            // Signals of the strides: fast, easy, fast, easy…
            if (run.strideMs >= 0) {
                val cycle = (run.strideMs / STRIDE_CYCLE).toInt()
                val due = min(session.strides * 2, cycle * 2 + if (run.strideMs % STRIDE_CYCLE >= STRIDE_GO) 2 else 1)
                if (due > run.strideSignals) {
                    cues += if (due % 2 == 1) RunCue.StrideGo else RunCue.StrideStop
                    run = run.copy(strideSignals = due)
                }
            }
        }
        val pace = run.pace
        val speed = run.paceNow
        val recent = run.samples.firstOrNull()?.let { run.elapsed - it.ms } ?: 0
        if (now.kind.easy && run.stride == null && pace != null && speed != null && speed < pace.fast - 15 && recent >= PACE_MS / 2 &&
            run.stepMs >= PACE_MS && run.elapsed - run.fastSaidAt >= TOO_FAST_EVERY
        ) {
            run = run.copy(fastSaidAt = run.elapsed)
            cues += RunCue.TooFast
        }
        return run to cues
    }

    companion object {
        const val MAX_ACCURACY = 35f
        const val STRIDE_GO = 20_000L
        const val STRIDE_CYCLE = 80_000L
        /** Nobody runs this long: the end was forgotten. */
        const val MAX_MS = 10 * 3_600_000L
        private const val MAX_SPEED = 8.0
        private const val PACE_MS = 60_000L
        private const val TOO_FAST_EVERY = 180_000L
        private const val ENOUGH = 0.75

        fun distance(a: GpsPoint, b: GpsPoint): Double {
            val lat = Math.toRadians(b.lat - a.lat)
            val lon = Math.toRadians(b.lon - a.lon)
            val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(lon / 2).pow(2)
            return 2 * 6_371_000 * asin(sqrt(h))
        }
    }
}
