package app.dailylife.core.things

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue

class ThingsTest {
    private val zone = ZoneId.of("Europe/London")
    private val saturday = LocalDate.of(2027, 3, 20)
    private val now = ZonedDateTime.of(saturday, LocalTime.of(13, 0), zone)
    private fun thing(id: String, time: String? = null, vararg days: DayOfWeek) =
        Thing(id, id, time?.let(LocalTime::parse), if (days.isEmpty()) DayOfWeek.entries.toSet() else days.toSet())

    @Test
    fun onlyTheDaysChosen() {
        val gym = thing("gym", null, DayOfWeek.MONDAY)
        val read = thing("read")
        assertEquals(listOf(read), Things.on(saturday, listOf(gym, read)))
        assertEquals(listOf(gym, read), Things.on(saturday.plusDays(2), listOf(gym, read)))
    }

    @Test
    fun remindersComeInOrderAndOnlyForTimes() {
        val r = Things.reminders(listOf(thing("late", "20:00"), thing("any"), thing("early", "15:00")), now)
        assertEquals(listOf("early", "late"), r.take(2).map { it.things.single().id })
        assertEquals(now.withHour(15), r[0].at)
        assertTrue(r.none { t -> t.things.any { it.id == "any" } })
    }

    @Test
    fun aPassedOrDoneThingWaitsForItsNextDay() {
        assertEquals(saturday.plusDays(1), Things.reminders(listOf(thing("a", "12:00")), now).first().at.toLocalDate())
        assertEquals(saturday.plusDays(1), Things.reminders(listOf(thing("a", "15:00")), now, setOf("a")).first().at.toLocalDate())
        // Once a week, and today's has gone: next week's is still found.
        assertEquals(saturday.plusDays(7), Things.reminders(listOf(thing("a", "12:00", DayOfWeek.SATURDAY)), now).single().at.toLocalDate())
    }

    @Test
    fun sameMinuteIsOneReminder() {
        assertEquals(listOf("a", "b"), Things.reminders(listOf(thing("a", "15:00"), thing("b", "15:00")), now).first().things.map { it.id })
    }

    @Test
    fun aTimeTheClocksSkipStillReminds() {
        // 28 March 2027, 01:30 does not exist in London.
        val r = Things.reminders(listOf(thing("a", "01:30", DayOfWeek.SUNDAY)), now.plusDays(7)).first()
        assertEquals(LocalTime.of(2, 30), r.at.toLocalTime())
    }

    @Test
    fun gamingOpensAfterOneThing() {
        val list = listOf(thing("a"), thing("b"))
        assertTrue(GamingBudget.locked(true, list, emptySet()))
        assertFalse(GamingBudget.locked(true, list, setOf("b")))
        assertFalse(GamingBudget.locked(false, list, emptySet()))
        assertFalse(GamingBudget.locked(true, emptyList(), emptySet()))
        assertEquals(0, GamingBudget.left(90, 105))
        assertEquals(30, GamingBudget.left(90, 60))
    }
}
