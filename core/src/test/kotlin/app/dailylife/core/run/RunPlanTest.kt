package app.dailylife.core.run

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The plan here is made up. */
class RunPlanTest {
    private val monday = LocalDate.of(2027, 3, 1)
    private fun easy(key: String, week: Int, load: RunLoad = RunLoad.LOW) =
        RunSession(key, week, RunKind.EASY, listOf(RunStep(StepKind.EASY, metres = 3000)), 3.0, load = load)

    private val plan = RunPlan(
        (1..4).map { w ->
            RunWeek(w, "build", 9.0, listOf(easy("$w-a", w), RunSession("$w-s", w, RunKind.STRENGTH, emptyList(), strength = 30), easy("$w-b", w, RunLoad.HIGH), easy("$w-c", w, RunLoad.HIGH)))
        },
    )
    private val start = RunProgress(plan)
    private fun ran(key: String, day: LocalDate, kind: RunKind = RunKind.EASY, km: Double? = 3.0) =
        RunRecord("$key-$day", day.toEpochDay(), day, key, kind, 1, 1200, 1300, km)

    @Test fun `runs follow the chosen days in order and strength holds nothing up`() {
        val ahead = start.ahead(monday, null).take(4).toList()
        assertEquals(listOf("1-a", "1-b", "1-c", "2-a"), ahead.map { it.second.key })
        assertEquals(listOf(0L, 2L, 5L, 7L), ahead.map { it.first.toEpochDay() - monday.toEpochDay() })
    }

    @Test fun `a missed day needs nothing`() {
        // Monday was missed: the same run is there on Wednesday, and on Saturday if that is missed too.
        assertEquals("1-a", start.next!!.key)
        assertEquals(monday.plusDays(2), start.nextDate(monday.plusDays(1), null))
        assertEquals(monday.plusDays(5), start.nextDate(monday.plusDays(3), null))
    }

    @Test fun `moving to another day, and a moved day that was missed`() {
        val moved = start.moveTo(monday.plusDays(3))
        assertEquals(monday.plusDays(3), moved.nextDate(monday, null))
        assertEquals(listOf(monday.plusDays(3), monday.plusDays(5)), moved.ahead(monday, null).take(2).map { it.first }.toList())
        assertEquals(monday.plusDays(5), moved.nextDate(monday.plusDays(4), null))
    }

    @Test fun `skipping leaves one out and the next keeps its day`() {
        val skipped = start.skip(monday, null)
        assertEquals("1-b", skipped.next!!.key)
        assertEquals(monday.plusDays(2), skipped.nextDate(monday, null))
        assertEquals("1-c", skipped.skip(monday, null).next!!.key)
        assertEquals(monday.plusDays(5), skipped.skip(monday, null).nextDate(monday, null))
    }

    @Test fun `a run that is done moves the plan on, a run of another plan does not`() {
        val done = start.done("1-a", monday, null)
        assertEquals("1-b", done.next!!.key)
        assertEquals(monday.plusDays(2), done.nextDate(monday, monday))
        assertEquals(start, start.done("w3-E", monday, null))
        assertEquals(done, done.done("1-a", monday, null))
        // Run on Tuesday instead of Wednesday: the next one is on Saturday, not the day after.
        val early = done.done("1-b", monday.plusDays(1), monday)
        assertEquals(monday.plusDays(5), early.nextDate(monday.plusDays(1), monday.plusDays(1)))
    }

    @Test fun `the plan ends`() {
        val end = start.copy(position = plan.sessions.size)
        assertNull(end.next)
        assertEquals(RunAdvice.FINISHED, end.advice(emptyList(), monday))
        assertEquals(0, end.ahead(monday, null).count())
        assertEquals("3-a", end.back(1).next!!.key)
        assertEquals("4-c", start.pick("4-c").next!!.key)
        assertEquals("4-b", start.pick("4-s").next!!.key)
    }

    @Test fun `advice after a break and after a run`() {
        val week3 = start.pick("3-a")
        fun after(days: Long, p: RunProgress = week3, key: String = "2-b") = p.advice(listOf(ran(key, monday)), monday.plusDays(days))
        assertEquals(RunAdvice.START, start.advice(emptyList(), monday))
        assertEquals(RunAdvice.DONE_TODAY, after(0))
        assertEquals(RunAdvice.READY, after(3))
        assertEquals(RunAdvice.BACK_ONE, after(10))
        assertEquals(RunAdvice.BACK_TWO, after(21))
        assertEquals(RunAdvice.REST_FIRST, after(1, start.pick("3-b")))
        assertEquals(RunAdvice.READY, after(1, start.pick("3-b"), "2-a"))
        assertEquals("1-a", week3.back(5).next!!.key)
    }

    @Test fun `strength is there until it is done`() {
        assertEquals("1-s", start.strength(emptyList(), monday)!!.key)
        assertNull(start.strength(listOf(ran("1-s", monday, RunKind.STRENGTH, null)), monday))
        assertEquals("1-s", start.strength(listOf(ran("1-s", monday.minusDays(40), RunKind.STRENGTH, null)), monday)!!.key)
    }

    @Test fun `numbers leave strength out`() {
        val log = listOf(ran("a", monday), ran("b", monday.minusDays(1), km = 5.0), ran("c", monday, RunKind.STRENGTH, null), ran("d", monday.minusWeeks(9), km = null))
        val stats = runStats(log, monday.plusDays(6))
        assertEquals(3, stats.runs)
        assertEquals(8.0, stats.km)
        assertEquals(5.0, stats.longestKm)
        assertEquals(RunWeekTotal(monday, 1, 3.0, 20), stats.thisWeek)
        assertEquals(1, stats.weeks[6].runs)
        assertEquals(8, stats.weeks.size)
    }

    @Test fun `the starter plan`() {
        val s = StarterPlan.plan.sessions
        assertEquals(36, s.size)
        assertEquals((20 + 10) * 60, s[0].seconds)
        assertEquals(60 * 60, s.last().runSeconds)
        assertEquals((5 + 4 * 3 + 3) * 60, s[1].runSeconds)
        assertTrue(StarterPlan.free(15).steps.size == 3)
        assertEquals(DayOfWeek.MONDAY, RunProgress(StarterPlan.plan).nextDate(monday, null).dayOfWeek)
    }
}
