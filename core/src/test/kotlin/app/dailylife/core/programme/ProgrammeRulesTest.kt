package app.dailylife.core.programme

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue

class ProgrammeRulesTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(s: String): ZonedDateTime = LocalDateTime.parse(s).atZone(zone)
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun cutoffAt4am() {
        assertEquals(d("2026-12-19"), ProgrammeRules.programmeDate(at("2026-12-20T00:30")))
        assertEquals(d("2026-12-19"), ProgrammeRules.programmeDate(at("2026-12-20T03:59")))
        assertEquals(d("2026-12-20"), ProgrammeRules.programmeDate(at("2026-12-20T04:00")))
    }

    @Test
    fun cutoffOnSpringForwardDay() {
        assertEquals(d("2027-03-28"), ProgrammeRules.programmeDate(at("2027-03-28T04:00")))
        assertEquals(d("2027-03-27"), ProgrammeRules.programmeDate(at("2027-03-28T03:59")))
    }

    @Test
    fun dayNumbers() {
        val start = d("2026-12-19")
        assertEquals(1, ProgrammeRules.dayNumber(start, d("2026-12-19")))
        assertEquals(5, ProgrammeRules.dayNumber(start, d("2026-12-23")))
        assertEquals(0, ProgrammeRules.dayNumber(start, d("2026-12-18")))
    }

    @Test
    fun badgeThresholds() {
        assertEquals(6, ProgrammeRules.badgeNeeded(7))
        assertEquals(12, ProgrammeRules.badgeNeeded(14))
        assertEquals(24, ProgrammeRules.badgeNeeded(30))
    }

    @Test
    fun progressHonestCalendar() {
        val p = ProgrammeRules.progress(14, d("2026-12-15"), setOf(1, 2, 4), d("2026-12-19"))
        assertEquals(5, p.day)
        assertEquals(3, p.done)
        assertEquals(1, p.missed)
        assertFalse(p.todayDone)
        assertFalse(p.over)
        assertFalse(p.notStarted)
    }

    @Test
    fun progressNotStarted() {
        val p = ProgrammeRules.progress(7, d("2026-12-20"), emptySet(), d("2026-12-19"))
        assertTrue(p.notStarted)
        assertEquals(0, p.day)
        assertEquals(0, p.missed)
        assertFalse(p.over)
    }

    @Test
    fun progressOverAndEarned() {
        val start = d("2026-12-01")
        val today = start.plusDays(14)
        val earned = ProgrammeRules.progress(14, start, (1..12).toSet(), today)
        assertTrue(earned.over)
        assertTrue(earned.earned)
        val short = ProgrammeRules.progress(14, start, (1..11).toSet(), today)
        assertTrue(short.over)
        assertFalse(short.earned)
        assertEquals(3, short.missed)
    }

    @Test
    fun limitAndDuplicate() {
        assertEquals(StartCheck.LIMIT_REACHED, ProgrammeRules.canStart("x", listOf("a", "b", "c")))
        assertEquals(StartCheck.ALREADY_ACTIVE, ProgrammeRules.canStart("a", listOf("a", "b", "c")))
        assertEquals(StartCheck.OK, ProgrammeRules.canStart("x", listOf("a", "b")))
    }

    @Test
    fun startDefault() {
        assertTrue(ProgrammeRules.defaultStartsToday(at("2026-12-19T17:59"), false))
        assertFalse(ProgrammeRules.defaultStartsToday(at("2026-12-19T18:00"), false))
        assertTrue(ProgrammeRules.defaultStartsToday(at("2026-12-19T23:00"), true))
    }

    @Test
    fun taskTextWithTargetAndOverride() {
        val p = Programme(
            id = "p", version = 1, topic = Topic.MIND, area = null, icon = null, days = 7,
            nightly = false, reminder = null,
            title = Text("T", "ت"), why = Text("W", "و"), badgeName = Text("B", "ش"),
            levels = mapOf(
                Level.EASY to LevelDef(Text("5", "٥")),
                Level.MEDIUM to LevelDef(Text("10", "١٠")),
                Level.HARD to LevelDef(Text("20", "٢٠")),
            ),
            dayList = listOf(
                ProgrammeDay(
                    task = Text("Read {target} pages", "اقرأ {target} صفحات"),
                    why = Text("Why {target}", "لماذا {target}"),
                    tip = Text("Tip", "نصيحة"),
                    levels = mapOf(Level.HARD to DayText(Text("Hard {target}", "صعب {target}"), null, null)),
                ),
            ) + List(6) { ProgrammeDay(Text("t", "ت"), Text("w", "و"), Text("p", "ن")) },
        )
        val (task, why, tip) = ProgrammeRules.task(p, Level.MEDIUM, 1)
        assertEquals("Read 10 pages", task.en)
        assertEquals("اقرأ ١٠ صفحات", task.ar)
        assertEquals("Why 10", why.en)
        assertEquals("Tip", tip.en)
        val hard = ProgrammeRules.task(p, Level.HARD, 1)
        assertEquals("Hard 20", hard.first.en)
        assertEquals("Why 20", hard.second.en)
        assertEquals("Tip", hard.third.en)
        assertEquals("t", ProgrammeRules.task(p, Level.EASY, 99).first.en)
        assertEquals("Read 5 pages", ProgrammeRules.task(p, Level.EASY, 0).first.en)
        assertEquals(Level.MEDIUM, ProgrammeRules.nextLevel(Level.EASY))
        assertEquals(Level.HARD, ProgrammeRules.nextLevel(Level.MEDIUM))
        assertNull(ProgrammeRules.nextLevel(Level.HARD))
    }
}
