package app.dailylife.core.prayer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** Leeds is served from Sistani's office table (see LeedsTableTest), so the expected times here are the table's. */
class PrayerScheduleTest {
    private val leeds = Coordinates(53.8008, -1.5491)
    private val london = ZoneId.of("Europe/London")
    private val date = LocalDate.of(2027, 3, 20)

    private fun near(expected: String, actual: ZonedDateTime) {
        val d = abs(Duration.between(LocalTime.parse(expected), actual.toLocalTime()).toMinutes())
        assertTrue(d <= 1, "expected $expected, got ${actual.toLocalTime()}")
    }

    private fun at(d: LocalDate, time: String) = ZonedDateTime.of(d, LocalTime.parse(time), london)

    private fun day(d: LocalDate = date, nudges: Map<PrayerSlot, Int> = emptyMap()) =
        PrayerSchedule.day(d, leeds, london, nudges)

    @Test
    fun slotsSpanStartToEnd() {
        val day = day()
        near("04:52", day[PrayerSlot.FAJR].start)
        near("06:09", day[PrayerSlot.FAJR].end)
        near("12:13", day[PrayerSlot.DHUHR_ASR].start)
        near("18:19", day[PrayerSlot.DHUHR_ASR].end)
        near("18:39", day[PrayerSlot.MAGHRIB_ISHA].start)
        near("23:35", day[PrayerSlot.MAGHRIB_ISHA].end)
    }

    @Test
    fun nudgeMovesStartOnly() {
        val day = day(nudges = mapOf(PrayerSlot.MAGHRIB_ISHA to 3))
        near("18:42", day[PrayerSlot.MAGHRIB_ISHA].start)
        near("23:35", day[PrayerSlot.MAGHRIB_ISHA].end)
    }

    @Test
    fun nudgeIsClamped() {
        assertEquals(30, PrayerSchedule.clampNudge(45))
        assertEquals(-30, PrayerSchedule.clampNudge(-45))
        assertEquals(7, PrayerSchedule.clampNudge(7))
        val unclamped = day()[PrayerSlot.FAJR].start
        val nudged = day(nudges = mapOf(PrayerSlot.FAJR to 45))[PrayerSlot.FAJR].start
        assertEquals(30, Duration.between(unclamped, nudged).toMinutes())
    }

    @Test
    fun nextAtLunchIsMaghrib() {
        val now = at(date, "13:42")
        val next = PrayerSchedule.next(now, day(), day(date.plusDays(1)))
        assertEquals(PrayerSlot.MAGHRIB_ISHA, next.slot)
        assertEquals(Duration.between(now, next.at), next.remaining)
        val expected = Duration.ofHours(4).plusMinutes(57)
        assertTrue(abs(next.remaining.minus(expected).toMinutes()) <= 1, "remaining ${next.remaining}")
    }

    @Test
    fun nextLateEveningIsTomorrowsFajr() {
        val now = at(date, "23:30")
        val next = PrayerSchedule.next(now, day(), day(date.plusDays(1)))
        assertEquals(PrayerSlot.FAJR, next.slot)
        assertEquals(LocalDate.of(2027, 3, 21), next.at.toLocalDate())
    }

    @Test
    fun withinSlot() {
        val slot = day()[PrayerSlot.DHUHR_ASR]
        assertTrue(PrayerSchedule.isWithinSlot(slot, at(date, "18:00")))
        assertFalse(PrayerSchedule.isWithinSlot(slot, at(date, "18:30")))
    }
}
