package app.dailylife.core.plan

import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DayPlannerTest {
    private val leeds = Coordinates(53.8008, -1.5491)
    private val zone = ZoneId.of("Europe/London")
    private val bedtime = LocalTime.of(23, 0)

    private fun label(i: TimelineItem) = when (i) {
        is TimelineItem.Prayer -> i.slot.slot.name
        is TimelineItem.Planned -> i.block.kind.name
    }

    @Test
    fun studentTimelineMarch() {
        val prayers = PrayerSchedule.day(LocalDate.of(2027, 3, 20), leeds, zone)
        val items = DayPlanner.timeline(Templates.blocks(DayTemplate.STUDENT), prayers, zone, bedtime)
        assertEquals(
            listOf(
                "FAJR", "RUN", "SHOWER", "STUDY", "DHUHR_ASR", "READING", "GAMING",
                "MAGHRIB_ISHA", "COOKING", "FRIENDS", "NIGHT_READING",
            ),
            items.map(::label),
        )
        val reading = items.filterIsInstance<TimelineItem.Planned>().first { it.block.kind == BlockKind.READING }
        assertEquals(LocalTime.of(12, 44), reading.start.toLocalTime())
        assertEquals(reading.start.plusMinutes(30), reading.end)
        val cooking = items.filterIsInstance<TimelineItem.Planned>().first { it.block.kind == BlockKind.COOKING }
        assertEquals(LocalTime.of(19, 11), cooking.start.toLocalTime())
        assertTrue(items.filterIsInstance<TimelineItem.Planned>().none { it.afterDayEnd })
    }

    @Test
    fun juneMaghribBlocksSortAndFlagAfterBedtime() {
        val prayers = PrayerSchedule.day(LocalDate.of(2027, 6, 21), leeds, zone)
        val extra = Block("extra", BlockKind.CUSTOM, "Late", Anchor.AfterPrayer(PrayerSlot.MAGHRIB_ISHA, 90), 30)
        val blocks = Templates.blocks(DayTemplate.STUDENT) + extra
        val items = DayPlanner.timeline(blocks, prayers, zone, bedtime)
        val planned = items.filterIsInstance<TimelineItem.Planned>()
        val order = items.map(::label)
        assertTrue(order.indexOf("COOKING") > order.indexOf("NIGHT_READING"))
        assertFalse(planned.first { it.block.kind == BlockKind.COOKING }.afterDayEnd)
        assertEquals(LocalTime.of(22, 39), planned.first { it.block.kind == BlockKind.COOKING }.start.toLocalTime())
        val late = planned.first { it.block.id == "extra" }
        assertTrue(late.afterDayEnd)
        assertEquals(LocalTime.of(23, 39), late.start.toLocalTime())
        assertEquals("extra", planned.last().block.id)
    }

    @Test
    fun blockPastMidnightIsOnLaterDateAndFlagged() {
        val prayers = PrayerSchedule.day(LocalDate.of(2027, 6, 21), leeds, zone)
        val b = Block("x", BlockKind.CUSTOM, "x", Anchor.AfterPrayer(PrayerSlot.MAGHRIB_ISHA, 200), 10)
        val item = DayPlanner.timeline(listOf(b), prayers, zone, bedtime).last() as TimelineItem.Planned
        assertEquals(LocalDate.of(2027, 6, 22), item.start.toLocalDate())
        assertTrue(item.afterDayEnd)
    }

    @Test
    fun prayerBeforeBlockAtSameMinute() {
        val prayers = PrayerSchedule.day(LocalDate.of(2027, 3, 20), leeds, zone)
        val at = prayers[PrayerSlot.DHUHR_ASR].start
        val b = Block("same", BlockKind.CUSTOM, "same", Anchor.AfterPrayer(PrayerSlot.DHUHR_ASR, 0), 10)
        val items = DayPlanner.timeline(listOf(b), prayers, zone, bedtime)
        val order = items.map { if (it is TimelineItem.Planned) "same" else label(it) }
        assertEquals(at, items.first { it is TimelineItem.Planned }.start)
        assertEquals(order.indexOf("DHUHR_ASR") + 1, order.indexOf("same"))
    }

    @Test
    fun equalStartsKeepListOrder() {
        val prayers = PrayerSchedule.day(LocalDate.of(2027, 3, 20), leeds, zone)
        val a = Block("a", BlockKind.CUSTOM, "a", Anchor.Clock(LocalTime.of(10, 0)), 10)
        val b = Block("b", BlockKind.CUSTOM, "b", Anchor.Clock(LocalTime.of(10, 0)), 10)
        val ids = DayPlanner.timeline(listOf(a, b), prayers, zone, bedtime)
            .filterIsInstance<TimelineItem.Planned>().map { it.block.id }
        assertEquals(listOf("a", "b"), ids)
    }
}
