package app.dailylife.core.run

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LiveRunTest {
    /** Runs straight north. One second at a time: a position, then the clock. */
    private inner class Runner(var run: LiveRun) {
        val cues = mutableListOf<Pair<Long, RunCue>>()
        var now = run.lastAt
        var lat = 53.0
        fun take(r: Pair<LiveRun, List<RunCue>>) { run = r.first; cues += r.second.map { now / 1000 to it } }
        fun go(seconds: Int, speed: Double, accuracy: Float = 5f, gps: Boolean = true) = repeat(seconds) {
            now += 1000
            lat += speed / 111_194.93
            if (gps) take(run.fix(lat, -1.0, accuracy, now))
            take(run.tick(now))
        }
        inline fun <reified T : RunCue> at() = cues.filter { it.second is T }.map { it.first }
    }

    private fun runner(session: RunSession, pace: PaceRange? = null) =
        Runner(LiveRun("r", session, session.steps.map { pace }, 0, 0)).apply { take(run.tick(0)) }

    private fun far(km: Double, strides: Int = 0, vararg parts: RunStep = arrayOf(RunStep(StepKind.EASY, metres = (km * 1000).toInt()))) =
        RunSession("k", 1, RunKind.EASY, parts.toList(), km, strides = strides)

    private fun near(expected: Double, got: Double, by: Double) = assertTrue(abs(expected - got) <= by, "expected about $expected, was $got")

    @Test fun `distance, time and pace`() {
        val r = runner(far(5.0))
        r.go(1000, 2.5)
        near(2500.0, r.run.metres, 15.0)
        assertEquals(1000_000, r.run.elapsed)
        near(400.0, r.run.averagePace!!.toDouble(), 4.0)
        near(400.0, r.run.paceNow!!.toDouble(), 12.0)
        assertEquals(2, r.at<RunCue.Kilometre>().size)
        near(400.0, r.at<RunCue.Kilometre>()[0].toDouble(), 4.0)
        assertEquals(GpsState.GOOD, r.run.gps)
    }

    @Test fun `bad positions, trembling and jumps add nothing`() {
        val r = runner(far(5.0))
        r.go(60, 3.0, accuracy = 80f)
        assertEquals(0.0, r.run.metres)
        assertEquals(GpsState.WEAK, r.run.gps)
        r.go(5, 0.0)
        repeat(100) { r.lat += if (it % 2 == 0) 0.00001 else -0.00001; r.go(1, 0.0) }
        assertEquals(0.0, r.run.metres)
        r.lat += 0.01
        r.go(1, 0.0)
        assertEquals(0.0, r.run.metres)
        r.go(100, 3.0)
        near(300.0, r.run.metres, 8.0)
    }

    @Test fun `a pause counts neither time nor distance`() {
        val r = runner(far(5.0))
        r.go(100, 3.0)
        r.take(r.run.pause(r.now))
        val before = r.run
        r.go(300, 1.5)
        assertEquals(before.elapsed, r.run.elapsed)
        assertEquals(before.metres, r.run.metres)
        r.take(r.run.resume(r.now))
        r.go(100, 3.0)
        assertEquals(200_000, r.run.elapsed)
        near(600.0, r.run.metres, 15.0)
        assertEquals(listOf(100L), r.at<RunCue.Paused>())
        assertEquals(listOf(400L), r.at<RunCue.Resumed>())
    }

    @Test fun `parts by distance follow each other and the run goes on past the target`() {
        val r = runner(far(2.0, 0, RunStep(StepKind.EASY, metres = 1000), RunStep(StepKind.MARATHON, metres = 1000)))
        r.go(800, 3.0)
        assertEquals(listOf(StepKind.EASY, StepKind.MARATHON), r.cues.mapNotNull { (it.second as? RunCue.Part)?.step?.kind })
        assertEquals(1, r.at<RunCue.Target>().size)
        near(2400.0, r.run.metres, 12.0)
        assertTrue(r.run.finished && !r.run.stopped && !r.run.paused && r.run.complete())
    }

    @Test fun `a timed run says what comes, halfway and the last minute, and stops by itself`() {
        val r = runner(StarterPlan.free(20))
        r.go(1900, 2.5, gps = false)
        assertEquals(listOf(0L, 300L, 1500L), r.at<RunCue.Part>())
        assertEquals(listOf(900L), r.at<RunCue.Halfway>())
        assertEquals(listOf(240L, 1440L, 1740L), r.at<RunCue.OneMinute>())
        assertEquals(listOf(1800L), r.at<RunCue.Finished>())
        assertTrue(r.run.stopped && r.run.paused)
        assertEquals(1200_000, r.run.running)
        assertEquals(1800_000, r.run.elapsed)
        assertEquals(r.run to emptyList<RunCue>(), r.run.resume(r.now))
    }

    @Test fun `time that passed while the app was closed goes through the parts`() {
        val r = runner(StarterPlan.free(15))
        r.go(290, 0.0, gps = false)
        r.now += 940_000
        r.take(r.run.tick(r.now))
        assertEquals(StepKind.COOL_WALK, r.run.current!!.kind)
        assertEquals(30_000, r.run.stepMs)
        assertEquals(900_000, r.run.running)
        assertEquals(1230_000, r.run.elapsed)
    }

    private val speed = RunSession(
        "s", 1, RunKind.SPEED,
        listOf(RunStep(StepKind.WARM_EASY, 600)) + (1..4).flatMap { listOf(RunStep(StepKind.FAST, metres = 400, rep = it, reps = 4), RunStep(StepKind.REST, 60, rep = it, reps = 4)) } + RunStep(StepKind.COOL_EASY, 600),
        5.0, kmIsGuess = true,
    )

    @Test fun `speed counts its repetitions, by position or by hand`() {
        val r = runner(speed)
        r.go(600, 2.5)
        assertEquals(StepKind.FAST, r.run.current!!.kind)
        r.go(102, 4.0)
        assertEquals(StepKind.REST, r.run.current!!.kind)
        assertEquals(1, r.run.repsDone)
        r.go(60, 1.0)
        r.take(r.run.nextStep(r.now))
        assertEquals(2, r.run.repsDone)
        assertFalse(r.run.complete())
        r.take(r.run.nextStep(r.now))
        r.take(r.run.nextStep(r.now))
        assertTrue(r.run.complete())
    }

    @Test fun `too fast on an easy run is said, but not all the time`() {
        val r = runner(far(10.0), PaceRange(400, 440))
        r.go(600, 3.2)
        assertTrue(r.at<RunCue.TooFast>().size in 3..4, r.at<RunCue.TooFast>().toString())
        val slow = runner(far(10.0), PaceRange(400, 440))
        slow.go(600, 2.4)
        assertEquals(0, slow.at<RunCue.TooFast>().size)
    }

    @Test fun `strides come by themselves in the second half`() {
        val r = runner(far(4.0, strides = 3), PaceRange(400, 440))
        r.go(1250, 2.5)
        val from = r.at<RunCue.Strides>().single()
        near(800.0, from.toDouble(), 8.0)
        assertEquals(listOf(from, from + 80, from + 160), r.at<RunCue.StrideGo>())
        assertEquals(listOf(from + 20, from + 100, from + 180), r.at<RunCue.StrideStop>())
        assertNull(r.run.stride)
    }

    @Test fun `three quarters is enough, with the distance as corrected`() {
        val r = runner(far(4.0))
        r.go(1000, 2.5)
        assertFalse(r.run.complete())
        assertTrue(r.run.complete(3.1))
    }

    @Test fun `a run that was never ended stops`() {
        val r = runner(far(4.0))
        r.now += LiveRun.MAX_MS + 1
        r.take(r.run.tick(r.now))
        assertTrue(r.run.stopped && r.run.paused)
    }
}
