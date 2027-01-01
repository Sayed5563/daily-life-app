package app.dailylife.core.train

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LiveWorkoutTest {
    private fun start(w: Workout = Workout.A, rounds: Int = 2, noRow: Boolean = false) = LiveWorkout.start("x", w, rounds, emptyMap(), noRow, 0, 0)
    private fun LiveWorkout.pass(s: Int) = tick(at + s * 1000L)

    @Test fun `the whole of A from the warm up to the end`() {
        var w = start()
        assertEquals(Move.WARM_MARCH, w.current!!.move)
        w = w.pass(180).first
        val sets = mutableListOf<Pair<Move, Int>>()
        var rests = 0
        while (!w.finished) {
            val s = w.current!!
            if (s.phase == Phase.WORK) sets += s.move to s.round
            if (s.phase == Phase.REST) rests++
            w = if (s.seconds == null) w.next(w.at + 30_000).first else w.pass(s.seconds!!).first
        }
        // Each pair back to back, and a rest after every pair but the last.
        assertEquals(listOf(Move.SQUAT to 1, Move.PUSH to 1, Move.SQUAT to 2, Move.PUSH to 2, Move.BRIDGE to 1, Move.ROW to 1, Move.BRIDGE to 2, Move.ROW to 2), sets.take(8))
        assertEquals(12, sets.size)
        assertEquals(5, rests)
        assertEquals(12, w.done.size)
        assertTrue(w.enough)
        assertEquals(180_000L + 5 * 75_000 + 10 * 30_000 + 2 * 30_000, w.elapsed)
        assertEquals(Place(0, 9), w.after(Felt.GOOD)[Slot.SQUAT])
        assertEquals(Place(1, 30), w.after(Felt.EASY)[Slot.PLANK])
    }

    @Test fun `a time counts down with three ticks and goes on by itself`() {
        var w = start()
        assertEquals(45, w.secondsLeft)
        w = w.pass(41).first
        val cues = (1..4).map { w.pass(1).also { r -> w = r.first }.second.single() }
        assertEquals(listOf(TrainCue.Tick, TrainCue.Tick, TrainCue.Tick), cues.take(3))
        assertEquals(Move.WARM_ARMS, (cues[3] as TrainCue.Begin).step.move)
        // A long pause of the clock says only where it is now.
        val (later, said) = w.pass(4000)
        assertEquals(1, said.size)
        assertEquals(Move.SQUAT to Phase.WORK, later.current!!.move to later.current!!.phase)
        assertNull(later.secondsLeft)
        assertTrue(later.elapsed <= 180_000 + 300_000)
    }

    @Test fun `both sides of the side plank, and a skip leaves out both`() {
        var w = start(Workout.B)
        while (w.current!!.slot != Slot.SIDE) w = w.skip(w.at).first
        val set = w.current!!.set
        assertEquals(Phase.READY to 1, w.current!!.phase to w.current!!.side)
        val seen = mutableListOf<Pair<Phase, Int>>()
        var x = w
        while (x.current?.set == set) { seen += x.current!!.phase to x.current!!.side; assertFalse(set in x.done); x = x.pass(x.secondsLeft!!).first }
        assertEquals(listOf(Phase.READY to 1, Phase.WORK to 1, Phase.READY to 2, Phase.WORK to 2), seen)
        assertTrue(set in x.done)
        val skipped = w.skip(w.at).first
        assertFalse(set in skipped.done)
        assertEquals(Phase.REST, skipped.current!!.phase)
    }

    @Test fun `skipping it all is no workout and changes nothing`() {
        var w = start()
        w = w.skip(0).first
        assertEquals(Move.SQUAT, w.current!!.move)
        while (!w.finished) w = w.skip(w.at).first
        assertFalse(w.enough)
        assertEquals(Place(0, 8), w.after(Felt.EASY)[Slot.SQUAT])
        assertEquals(TrainCue.Finished, w.now().single())
    }

    @Test fun `paused nothing moves`() {
        val w = start().pass(10).first.pause(12_000)
        assertEquals(33, w.secondsLeft)
        assertEquals(33, w.tick(900_000).first.secondsLeft)
        assertEquals(32, w.resume(900_000).tick(901_000).first.secondsLeft)
    }

    @Test fun `an easier version from this set on is kept for next time as it is`() {
        var w = start().skip(0).first.next(0).first
        assertEquals(Move.PUSH, w.current!!.move)
        w = w.change(1000, harder = false).first
        assertEquals(Move.PUSH_KNEES, w.current!!.move)
        assertEquals(Move.PUSH_KNEES, w.steps.last { it.slot == Slot.PUSH }.move)
        assertEquals(w, w.change(1000, harder = false).first)
        while (!w.finished) w = if (w.current!!.seconds == null) w.next(w.at).first else w.pass(w.secondsLeft!!).first
        assertEquals(Place(0, 8), w.after(Felt.EASY)[Slot.PUSH])
        assertEquals(Place(0, 10), w.after(Felt.EASY)[Slot.SQUAT])
    }

    @Test fun `snow angels in place of the row, in the middle of it`() {
        var w = start().skip(0).first
        while (w.current!!.slot != Slot.ROW) w = w.skip(w.at).first
        val set = w.current!!.set
        w = w.row(w.at, true).first
        assertEquals(Move.SNOW to set, w.current!!.move to w.current!!.set)
        assertTrue(w.steps.none { it.slot == Slot.ROW })
        assertTrue(Slot.SNOW in w.after(Felt.GOOD) && Slot.ROW !in w.after(Felt.GOOD))
    }

    @Test fun `it takes as long as promised`() {
        for (w in listOf(Workout.A, Workout.B)) for (r in 2..3) assertTrue(LiveWorkout.minutes(w, r, emptyMap(), false) in 15..30, "$w $r ${LiveWorkout.minutes(w, r, emptyMap(), false)}")
        assertEquals(35, LiveWorkout.minutes(Workout.GYM, 3, emptyMap(), false))
    }
}
