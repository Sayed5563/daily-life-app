package app.dailylife.core.prayer

import app.dailylife.core.alarm.AlarmKind
import app.dailylife.core.alarm.AlarmPlanner
import app.dailylife.core.lock.NightLockSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class LeedsTableTest {
    private val leeds = Coordinates(53.8008, -1.5491)
    private val london = ZoneId.of("Europe/London")

    private fun day(date: String, place: Coordinates = leeds, nudges: Map<PrayerSlot, Int> = emptyMap(), zone: ZoneId = london) =
        PrayerSchedule.day(LocalDate.parse(date), place, zone, nudges)

    private fun at(date: String, time: String): ZonedDateTime =
        ZonedDateTime.of(LocalDateTime.parse("${date}T$time"), london)

    private fun assertDay(
        d: PrayerDay, date: String, fajr: String, sunrise: String, dhuhr: String, sunset: String, maghrib: String,
        midnight: String, midnightDate: String = date,
    ) {
        assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, d.source)
        assertEquals(at(date, fajr), d[PrayerSlot.FAJR].start, "fajr")
        assertEquals(at(date, sunrise), d[PrayerSlot.FAJR].end, "sunrise")
        assertEquals(at(date, dhuhr), d[PrayerSlot.DHUHR_ASR].start, "dhuhr")
        assertEquals(at(date, sunset), d[PrayerSlot.DHUHR_ASR].end, "sunset")
        assertEquals(at(date, maghrib), d[PrayerSlot.MAGHRIB_ISHA].start, "maghrib")
        assertEquals(at(midnightDate, midnight), d[PrayerSlot.MAGHRIB_ISHA].end, "midnight")
    }

    @Test
    fun leedsMarch20() = assertDay(day("2027-03-20"), "2027-03-20", "04:52", "06:09", "12:13", "18:19", "18:39", "23:35")

    @Test
    fun leedsJune21() = assertDay(day("2027-06-21"), "2027-06-21", "01:58", "04:34", "13:07", "21:40", "22:05", "23:49")

    @Test
    fun leedsDec21() {
        val d = day("2027-12-21")
        assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, d.source)
        assertEquals(at("2027-12-21", "06:52"), d[PrayerSlot.FAJR].start)
        assertEquals(at("2027-12-21", "12:04"), d[PrayerSlot.DHUHR_ASR].start)
        assertEquals(at("2027-12-21", "16:06"), d[PrayerSlot.MAGHRIB_ISHA].start)
        assertEquals(at("2027-12-21", "23:19"), d[PrayerSlot.MAGHRIB_ISHA].end)
    }

    /** The 2026 page shows 30 Oct as GMT (Dawn 05:43, Noon 11:49, Maghrib 16:57). 30 Oct 2027 is still BST. */
    @Test
    fun leedsOct30ShiftsForBst2027() {
        val d = day("2027-10-30")
        assertEquals(at("2027-10-30", "06:43"), d[PrayerSlot.FAJR].start)
        assertEquals(at("2027-10-30", "12:49"), d[PrayerSlot.DHUHR_ASR].start)
        assertEquals(at("2027-10-30", "17:57"), d[PrayerSlot.MAGHRIB_ISHA].start)
        // The same row on 31 Oct 2027 (GMT again) is one hour earlier on the clock, not shifted.
        assertEquals(at("2027-10-31", "05:44"), day("2027-10-31")[PrayerSlot.FAJR].start)
    }

    /**
     * The 2026 page's own 28 March row is still GMT (Dawn 04:31, Noon 12:11) and its 29 March row is BST
     * (Dawn 05:29, Noon 13:11). In 2027 the clocks go forward on 28 March, so 28 March 2027 is already BST:
     * the same row must show an hour LATER than the page (05:31, 13:11), not the page's 04:31 / 12:11.
     * 29 March agrees with the page in both years. Midnight falls after 00:00, on the next calendar day.
     */
    @Test
    fun leedsMarch28And29AroundClockChange() {
        assertDay(day("2027-03-28"), "2027-03-28", "05:31", "06:49", "13:11", "19:33", "19:53", "00:32", "2027-03-29")
        assertDay(day("2027-03-29"), "2027-03-29", "05:29", "06:47", "13:11", "19:35", "19:55", "00:32", "2027-03-30")
    }

    /**
     * 2028 clocks go forward on 26 March. The table's 25 March row (GMT in 2026 and in 2028) is shown as printed
     * for a GMT day, and the 26 March row an hour later than 2026's GMT print because 2028 is already BST.
     */
    @Test
    fun conversionFollowsTheTargetYearInALeapYear() {
        assertEquals(at("2028-03-25", "04:39"), day("2028-03-25")[PrayerSlot.FAJR].start)
        assertEquals(at("2028-03-26", "05:37"), day("2028-03-26")[PrayerSlot.FAJR].start)
    }

    @Test
    fun leapDayUsesFeb28() {
        val feb28 = day("2028-02-28")
        val feb29 = day("2028-02-29")
        assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, feb29.source)
        PrayerSlot.entries.forEach {
            assertEquals(feb28[it].start.toLocalTime(), feb29[it].start.toLocalTime())
            assertEquals(feb28[it].end.toLocalTime(), feb29[it].end.toLocalTime())
        }
        assertEquals(LocalDate.parse("2028-02-29"), feb29[PrayerSlot.FAJR].start.toLocalDate())
    }

    @Test
    fun outsideLeedsUsesCalculation() {
        val date = LocalDate.parse("2027-03-20")
        val york = Coordinates(53.9600, -1.0873)
        val thirtyKm = Coordinates(53.8008 + 30.0 / 111.195, -1.5491)
        val tenKm = Coordinates(53.8008 + 10.0 / 111.195, -1.5491)
        listOf(york, thirtyKm).forEach { p ->
            val d = PrayerSchedule.day(date, p, london)
            assertEquals(PrayerSource.CALCULATED, d.source)
            assertEquals(PrayerCalculator.times(date, p, london).fajr, d[PrayerSlot.FAJR].start)
        }
        val near = PrayerSchedule.day(date, tenKm, london)
        assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, near.source)
        assertEquals(at("2027-03-20", "04:52"), near[PrayerSlot.FAJR].start)
    }

    /** R27: the table applies by distance only; a phone that reported GMT, UTC or GB still gets the office times. */
    @Test
    fun leedsTableIgnoresTheStoredZone() {
        listOf("GMT", "UTC", "GB").forEach { id ->
            val zone = ZoneId.of(id)
            val march = day("2027-03-20", zone = zone)
            assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, march.source, id)
            assertEquals(at("2027-03-20", "04:52").toInstant(), march[PrayerSlot.FAJR].start.toInstant(), id)
            assertEquals(day("2027-03-20")[PrayerSlot.FAJR].start, march[PrayerSlot.FAJR].start, id)
            val june = day("2027-06-21", zone = zone)
            assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, june.source, id)
            // 01:58 BST, built in Europe/London.
            assertEquals(at("2027-06-21", "01:58"), june[PrayerSlot.FAJR].start, id)
            PrayerSlot.entries.forEach { s ->
                assertEquals(day("2027-06-21")[s].start.toInstant(), june[s].start.toInstant(), "$id $s")
                assertEquals(day("2027-06-21")[s].end.toInstant(), june[s].end.toInstant(), "$id $s")
            }
        }
    }

    @Test
    fun nudgeStillApplies() {
        val d = day("2027-03-20", nudges = mapOf(PrayerSlot.FAJR to 5, PrayerSlot.DHUHR_ASR to -99))
        assertEquals(at("2027-03-20", "04:57"), d[PrayerSlot.FAJR].start)
        assertEquals(at("2027-03-20", "06:09"), d[PrayerSlot.FAJR].end)
        assertEquals(at("2027-03-20", "11:43"), d[PrayerSlot.DHUHR_ASR].start) // 12:13 - 30 (clamped)
    }

    @Test
    fun tableCovers365Days() {
        var date = LocalDate.parse("2027-01-01")
        var n = 0
        while (date.year == 2027) {
            val d = day(date.toString())
            assertEquals(PrayerSource.LEEDS_SISTANI_OFFICE, d.source, "$date")
            val starts = d.slots.map { it.start }
            assertEquals(starts.sorted(), starts, "$date starts in order")
            d.slots.forEach { assertNotEquals(it.start, it.end, "$date ${it.slot}") }
            date = date.plusDays(1); n++
        }
        assertEquals(365, n)
    }

    @Test
    fun fajrReminderUsesTable() {
        val today = day("2027-03-20")
        val tomorrow = day("2027-03-21")
        val plan = AlarmPlanner.plan(at("2027-03-20", "00:05"), today, tomorrow, 15, NightLockSettings(), null)
        val reminder = plan.first { it.kind == AlarmKind.PrayerReminder(PrayerSlot.FAJR) }
        assertEquals(at("2027-03-20", "04:37"), reminder.at)
    }
}
