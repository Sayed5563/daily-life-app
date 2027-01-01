package app.dailylife.core.train

import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunProgress
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.RunStep
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.run.StepKind
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WorkoutTest {
    // A Monday.
    private val monday = LocalDate.of(2027, 3, 15)
    private fun day(n: Int) = monday.plusDays(n.toLong())
    private fun strength(n: Int, w: Workout?, complete: Boolean = true) =
        RunRecord(TrainLog.id(w, n.toLong()), n.toLong(), day(n), "home", RunKind.STRENGTH, 0, 0, 1200, complete = complete)
    private fun run(kind: RunKind) = RunSession("x", 1, kind, listOf(RunStep(StepKind.EASY, 600)))

    @Test fun `more times first, then slower, then a harder version`() {
        var p = Slot.PUSH.fit(null)
        assertEquals(Place(1, 5), p)
        repeat(7) { p = Slot.PUSH.after(p, Felt.GOOD) }
        assertEquals(Place(1, 12), p)
        p = Slot.PUSH.after(p, Felt.GOOD)
        assertEquals(Place(2, 5), p)
        assertTrue(Slot.PUSH.rung(p).slow)
        repeat(5) { p = Slot.PUSH.after(p, Felt.EASY) }
        assertEquals(Move.PUSH_FEET, Slot.PUSH.rung(p).move)
        repeat(30) { p = Slot.PUSH.after(p, Felt.EASY) }
        assertEquals(Place(3, 12), p)
    }

    @Test fun `hard means less, then an easier version, and never less than the easiest`() {
        assertEquals(Place(1, 6), Slot.PUSH.after(Place(1, 7), Felt.HARD))
        assertEquals(Place(0, 8), Slot.PUSH.after(Place(1, 5), Felt.HARD))
        assertEquals(Place(0, 5), Slot.PUSH.after(Place(0, 5), Felt.HARD))
        assertEquals(Place(1, 25), Slot.PLANK.after(Place(1, 20), Felt.GOOD))
        assertEquals(Place(0, 30), Slot.PLANK.after(Place(1, 20), Felt.HARD))
    }

    @Test fun `every ladder is sound`() {
        for (s in Slot.entries) {
            assertTrue(s.start in s.rungs.indices)
            assertEquals(1, s.rungs.map { it.held }.toSet().size, "$s")
            // The sides of a held exercise are steps of their own, so all versions must have them or none.
            if (s.rungs[0].held) assertEquals(1, s.rungs.map { it.sides }.toSet().size, "$s")
            assertEquals(s.rungs.size, s.rungs.map { it.move to it.slow }.toSet().size)
        }
        // Rubbish from a file does no harm.
        assertEquals(Place(3, 12), Slot.PUSH.fit(Place(99, 999)))
        assertEquals(Place(0, 5), Slot.PUSH.fit(Place(-4, -1)))
    }

    @Test fun `A and B take turns, and the gym or half a workout does not change that`() {
        assertEquals(Workout.A, TrainLog.next(emptyList()))
        val log = listOf(strength(0, Workout.A), strength(3, null), strength(5, Workout.B, complete = false))
        assertEquals(Workout.B, TrainLog.next(log))
        assertEquals(Workout.A, TrainLog.next(log + strength(7, Workout.B)))
        // The workout of the gym is one of its own, and no day at the gym without one.
        val gym = strength(8, Workout.GYM)
        assertEquals(Workout.B, TrainLog.next(log + gym))
        assertEquals(Workout.GYM to false, TrainLog.workout(gym) to TrainLog.gym(gym))
        assertEquals(null to true, TrainLog.workout(log[1]) to TrainLog.gym(log[1]))
    }

    @Test fun `two rounds for four workouts, then three, and two again after three weeks off`() {
        val three = listOf(strength(0, Workout.A), strength(3, Workout.B), strength(7, Workout.A))
        assertEquals(2, TrainLog.rounds(three, day(10)))
        val four = three + strength(10, Workout.B)
        assertEquals(3, TrainLog.rounds(four, day(14)))
        assertEquals(3, TrainLog.rounds(four, day(30)))
        assertEquals(2, TrainLog.rounds(four, day(31)))
    }

    @Test fun `never before the long run nor on a hard day, with the starter plan`() {
        val log = mutableListOf<RunRecord>()
        var progress = RunProgress(StarterPlan.plan)
        var lastRun: LocalDate? = null
        val days = mutableListOf<LocalDate>()
        for (n in 0 until 77) {
            val today = day(n)
            val ahead = progress.ahead(today, lastRun).toList()
            if (trainDay(today, ahead, log) == today) {
                assertFalse(beforeLong(today, ahead))
                assertTrue(ahead.none { it.first == today && it.second.kind != RunKind.EASY })
                days += today
                log += strength(n, TrainLog.next(log))
            }
            ahead.firstOrNull()?.takeIf { it.first == today }?.let { (d, s) ->
                log += RunRecord("r$n", n.toLong(), d, s.key, s.kind, s.week, 1200, 1800)
                progress = progress.done(s.key, d, lastRun)
                lastRun = d
            }
        }
        // Monday and Thursday, every week.
        assertEquals((0 until 77).filter { it % 7 == 0 || it % 7 == 3 }.map(::day), days)
    }

    @Test fun `one that is done moves the next one, and two are enough for a week`() {
        assertEquals(day(0), trainDay(day(0), emptyList(), emptyList()))
        assertEquals(day(2), trainDay(day(0), emptyList(), listOf(strength(0, null))))
        assertEquals(day(2), trainDay(day(1), emptyList(), listOf(strength(0, Workout.A))))
        assertEquals(day(7), trainDay(day(3), emptyList(), listOf(strength(0, Workout.A), strength(2, Workout.B))))
        // Sunday and then not Monday.
        assertEquals(day(8), trainDay(day(7), emptyList(), listOf(strength(6, Workout.A))))
        // A bit of one does not count.
        assertEquals(day(0), trainDay(day(0), emptyList(), listOf(strength(0, Workout.A, complete = false))))
    }

    @Test fun `quiet days before a race, and somebody who runs hard every day still gets a day`() {
        assertEquals(day(6), trainDay(day(2), listOf(day(5) to run(RunKind.RACE)), emptyList()))
        val hard = (0..30).map { day(it) to run(if (it % 7 == 5) RunKind.LONG else RunKind.SPEED) }
        assertEquals(day(5), trainDay(day(4), hard, emptyList()))
        assertEquals(day(1), trainDay(day(1), hard, emptyList()))
    }
}
