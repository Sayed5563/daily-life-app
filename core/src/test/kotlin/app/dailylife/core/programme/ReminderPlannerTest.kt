package app.dailylife.core.programme

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReminderPlannerTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), zone)
    private fun run(id: String = "a", start: String = "2026-12-19", days: Int = 7, time: String? = "20:00", done: Boolean = false) =
        ReminderInput(id, LocalDate.parse(start), days, time?.let(LocalTime::parse), done)

    @Test
    fun nextOccurrenceToday() {
        val p = ReminderPlanner.plan(listOf(run()), at("2026-12-19T10:00"))
        assertEquals(at("2026-12-19T20:00"), p.single().at)
        assertEquals(201, p.single().requestCode)
    }

    @Test
    fun afterTimeGoesTomorrow() {
        val p = ReminderPlanner.plan(listOf(run()), at("2026-12-19T21:00"))
        assertEquals(at("2026-12-20T20:00"), p.single().at)
    }

    @Test
    fun noTimeNoAlarm() {
        assertTrue(ReminderPlanner.plan(listOf(run(time = null)), at("2026-12-19T10:00")).isEmpty())
    }

    @Test
    fun notAfterLastDay() {
        // Day 7 is 25 December; after its reminder nothing is left.
        assertTrue(ReminderPlanner.plan(listOf(run()), at("2026-12-25T21:00")).isEmpty())
        assertEquals(at("2026-12-25T20:00"), ReminderPlanner.plan(listOf(run()), at("2026-12-25T10:00")).single().at)
    }

    @Test
    fun codesByOrder() {
        val p = ReminderPlanner.plan(listOf(run("a"), run("b", time = null), run("c"), run("d")), at("2026-12-19T10:00"))
        assertEquals(listOf("a" to 201, "c" to 203), p.map { it.runId to it.requestCode })
    }

    @Test
    fun notYetStartedWaitsForDayOne() {
        val p = ReminderPlanner.plan(listOf(run(start = "2026-12-21")), at("2026-12-19T10:00"))
        assertEquals(at("2026-12-21T20:00"), p.single().at)
    }

    @Test
    fun doneTodaySkipsToTomorrow() {
        val p = ReminderPlanner.plan(listOf(run(done = true)), at("2026-12-19T10:00"))
        assertEquals(at("2026-12-20T20:00"), p.single().at)
    }

    @Test
    fun smallHoursBelongToTheDayBefore() {
        // 01:00 on the 20th is still programme day 19 (before the 04:00 cutoff).
        val p = ReminderPlanner.plan(listOf(run(time = "01:00", done = true)), at("2026-12-19T23:00"))
        assertEquals(at("2026-12-21T01:00"), p.single().at)
    }
}
