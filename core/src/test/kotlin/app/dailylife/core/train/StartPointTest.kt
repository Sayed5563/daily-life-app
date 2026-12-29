package app.dailylife.core.train

import app.dailylife.core.run.RunAdvice
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunProgress
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.StarterPlan
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartPointTest {
    private val every = RunNow.entries.flatMap { r -> Lately.entries.flatMap { l -> PushUps.entries.flatMap { p -> Hold.entries.flatMap { h -> listOf(false, true).map { StartAnswers(r, l, p, h, it) } } } } }

    @Test fun `five kilometres and running often begins at week five`() {
        val s = startPoint(StartAnswers(RunNow.FIVE_KM, Lately.SOME, PushUps.MANY, Hold.SOME))
        assertEquals(5, s.week)
        assertEquals(25 to 35, StarterPlan.easy(5) to StarterPlan.long(5))
        assertEquals("w5-E", StarterPlan.plan.sessions[s.position!!].key)
        assertEquals(Place(1, 8), s.places[Slot.PUSH])
        assertEquals(Place(1, 20), s.places[Slot.PLANK])
    }

    @Test fun `five kilometres last year begins lower`() = assertEquals(2, startPoint(StartAnswers(RunNow.FIVE_KM, Lately.NONE)).week)

    @Test fun `more is never lower and pain is always the first week`() {
        for (a in every) {
            val w = startPoint(a).week!!
            if (a.pain) assertEquals(1, w)
            a.run!!.let { r -> RunNow.entries.getOrNull(r.ordinal + 1)?.let { assertTrue(startPoint(a.copy(run = it)).week!! >= w) } }
            a.lately!!.let { l -> Lately.entries.getOrNull(l.ordinal + 1)?.let { assertTrue(startPoint(a.copy(lately = it)).week!! >= w) } }
        }
    }

    @Test fun `every start fits its exercise and no week of rest`() {
        for (a in every) for (shift in -12..12) {
            val s = startPoint(a, shift)
            assertTrue(s.week!! !in setOf(4, 8, 12), "$a $shift")
            assertEquals(Slot.entries.toSet(), s.places.keys)
            s.places.forEach { (slot, p) -> assertEquals(p, slot.fit(p)) }
        }
    }

    @Test fun `easier and harder move the week and the exercises`() {
        val a = StartAnswers(RunNow.FIVE_KM, Lately.SOME, PushUps.MANY, Hold.SOME)
        assertEquals(listOf(3, 5, 6), (-1..1).map { startPoint(a, it).week })
        assertEquals(listOf(7, 8, 10), (-1..1).map { startPoint(a, it).places[Slot.PUSH]!!.target })
        assertEquals(1, startPoint(a, -9).week)
        assertEquals(11, startPoint(a, 9).week)
    }

    @Test fun `what was not asked is not chosen`() {
        val runs = startPoint(StartAnswers(RunNow.TEN_KM, Lately.MANY))
        assertEquals(9 to emptyMap<Slot, Place>(), runs.week to runs.places)
        val moves = startPoint(StartAnswers(push = PushUps.FEW, hold = Hold.SHORT))
        assertNull(moves.week)
        assertNull(moves.position)
        assertEquals(Place(0, 6), moves.places[Slot.PUSH])
    }

    private fun ran(at: Long, effort: Int?, kind: RunKind = RunKind.EASY, complete: Boolean = true) = RunRecord("r$at", at, LocalDate.of(2027, 3, 1), "w1-E", kind, 1, 1200, 1800, effort = effort, complete = complete)

    @Test fun `two very easy or very hard runs in a row ask once`() {
        assertNull(runFeel(listOf(ran(1, 1)), 0))
        assertEquals(RunFeel.TOO_EASY, runFeel(listOf(ran(1, 4), ran(2, 1), ran(3, 1)), 0))
        assertEquals(RunFeel.TOO_HARD, runFeel(listOf(ran(3, 5), ran(2, 5)), 0))
        assertNull(runFeel(listOf(ran(2, 1), ran(3, 2)), 0))
        assertNull(runFeel(listOf(ran(2, 1), ran(3, null)), 0))
        assertNull(runFeel(listOf(ran(2, 1), ran(3, 1)), 2), "one of them was asked about")
        assertNull(runFeel(listOf(ran(2, 1), ran(3, 1, RunKind.FREE)), 0))
        assertNull(runFeel(listOf(ran(2, 5), ran(3, 5, complete = false)), 0))
    }

    @Test fun `the next harder week leaves out the rest`() {
        assertEquals(listOf(2, 3, 5, 5), (1..4).map(StarterPlan::harder))
        assertNull(StarterPlan.harder(11))
        assertNull(StarterPlan.harder(12))
    }

    @Test fun `a chosen start is not answered with go back`() {
        val today = LocalDate.of(2027, 5, 1)
        val old = listOf(ran(1, 3))
        val p = RunProgress(StarterPlan.plan).toWeek(5)
        assertEquals("w5-E", p.next!!.key)
        assertEquals(RunAdvice.BACK_TWO, p.advice(old, today))
        assertEquals(RunAdvice.READY, p.advice(old, today, today))
        assertEquals(RunAdvice.READY, p.advice(old, today, today.minusDays(5)))
        assertEquals(RunAdvice.BACK_ONE, p.advice(old, today, today.minusDays(12)))
        assertEquals(RunAdvice.DONE_TODAY, p.advice(listOf(ran(1, 3).copy(day = today)), today, today))
    }
}
