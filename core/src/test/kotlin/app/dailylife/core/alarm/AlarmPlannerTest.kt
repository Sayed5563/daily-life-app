package app.dailylife.core.alarm

import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.prayer.SlotTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AlarmPlannerTest {
    private val zone = ZoneId.of("Europe/London")

    private fun at(date: String, time: String): ZonedDateTime =
        ZonedDateTime.of(LocalDate.parse(date), java.time.LocalTime.parse(time), zone)

    private fun day(date: String, fajr: String, dhuhr: String, maghrib: String): PrayerDay {
        fun slot(s: PrayerSlot, start: String, end: String) = SlotTime(s, at(date, start), at(date, end))
        return PrayerDay(
            LocalDate.parse(date),
            listOf(
                slot(PrayerSlot.FAJR, fajr, "06:00"),
                slot(PrayerSlot.DHUHR_ASR, dhuhr, "17:30"),
                slot(PrayerSlot.MAGHRIB_ISHA, maghrib, "23:50"),
            ),
        )
    }

    private val today = day("2027-03-20", "04:24", "12:14", "18:41")
    private val tomorrow = day("2027-03-21", "04:22", "12:14", "18:43")
    private val lock = NightLockSettings()

    private fun plan(
        now: ZonedDateTime,
        reminder: Int = 15,
        lock: NightLockSettings = this.lock,
        limit: TimeLimitSession? = null,
    ) = AlarmPlanner.plan(now, today, tomorrow, reminder, lock, limit)

    private fun List<PlannedAlarm>.byCode(code: Int) = single { it.requestCode == code }

    @Test
    fun afternoonPlan() {
        val now = at("2027-03-20", "13:00")
        val alarms = plan(now)
        assertEquals(at("2027-03-20", "18:26"), alarms.byCode(103).at)
        assertEquals(at("2027-03-20", "18:41"), alarms.byCode(113).at)
        assertEquals(at("2027-03-21", "04:07"), alarms.byCode(101).at)
        assertEquals(at("2027-03-21", "04:22"), alarms.byCode(111).at)
        assertEquals(at("2027-03-21", "11:59"), alarms.byCode(102).at)
        assertEquals(at("2027-03-21", "12:14"), alarms.byCode(112).at)
        assertEquals(at("2027-03-20", "23:00"), alarms.byCode(120).at)
        assertEquals(AlarmKind.Bedtime, alarms.byCode(120).kind)
        assertEquals(7, alarms.size)
        assertTrue(alarms.all { it.at.isAfter(now) })
        assertEquals(alarms.sortedBy { it.at }, alarms)
    }

    @Test
    fun reminderZeroMeansNoReminders() {
        val alarms = plan(at("2027-03-20", "13:00"), reminder = 0)
        assertTrue(alarms.none { it.kind is AlarmKind.PrayerReminder })
        assertEquals(4, alarms.size)
    }

    @Test
    fun reminderAlreadyPassedButStartAhead() {
        val alarms = plan(at("2027-03-20", "18:30"))
        assertEquals(at("2027-03-21", "18:28"), alarms.byCode(103).at)
        assertEquals(at("2027-03-20", "18:41"), alarms.byCode(113).at)
    }

    @Test
    fun lockDisabledNoBedtime() {
        val alarms = plan(at("2027-03-20", "13:00"), lock = lock.copy(enabled = false))
        assertTrue(alarms.none { it.kind == AlarmKind.Bedtime })
    }

    @Test
    fun activeLimitAddsEnd() {
        val now = at("2027-03-20", "13:00")
        val limit = TimeLimitSession("b1", now.toInstant().plusSeconds(60), 30)
        val end = plan(now, limit = limit).byCode(130)
        assertEquals(AlarmKind.TimeLimitEnd, end.kind)
        assertEquals(limit.endsAt, end.at.toInstant())
    }

    @Test
    fun overdueLimitStillFiresShortlyAfterNow() {
        val now = at("2027-03-20", "13:00")
        val limit = TimeLimitSession("b1", now.toInstant().minusSeconds(3600), 30)
        assertEquals(now.plusSeconds(1), plan(now, limit = limit).byCode(130).at)
    }

    @Test
    fun bedtimeAlarmUsesNewOffsetAfterClocksGoBack() {
        val now = ZonedDateTime.of(2027, 10, 30, 23, 30, 0, 0, zone)
        val bedtime = plan(now).byCode(120)
        assertEquals(Instant.parse("2027-10-31T23:00:00Z"), bedtime.at.toInstant())
    }

    @Test
    fun planAheadListsEveryOccurrenceInTheNext36Hours() {
        val now = at("2027-03-20", "23:30")
        val dayAfter = day("2027-03-22", "04:20", "12:13", "18:45")
        val ahead = AlarmPlanner.planAhead(now, listOf(today, tomorrow, dayAfter), 15, lock, null)
        val end = now.plusHours(36) // 11:30 on the 22nd
        assertTrue(ahead.all { it.at.isAfter(now) && !it.at.isAfter(end) })
        // Everything plan() would set now is included.
        AlarmPlanner.plan(now, today, tomorrow, 15, lock, null).forEach { p ->
            assertTrue(ahead.any { it.requestCode == p.requestCode && it.at == p.at }, "$p")
        }
        // And the occurrences after those: the 22nd's Fajr start and reminder, and two bedtimes.
        assertEquals(listOf(at("2027-03-21", "04:22"), at("2027-03-22", "04:20")), ahead.filter { it.requestCode == 111 }.map { it.at })
        assertEquals(listOf(at("2027-03-21", "04:07"), at("2027-03-22", "04:05")), ahead.filter { it.requestCode == 101 }.map { it.at })
        assertEquals(listOf(at("2027-03-21", "23:00")), ahead.filter { it.requestCode == 120 }.map { it.at })
        assertEquals(ahead.sortedBy { it.at.toInstant() }, ahead)
    }

    @Test
    fun planAheadKeepsTheTimeLimitEndAndHonoursSwitches() {
        val now = at("2027-03-20", "13:00")
        val session = TimeLimitSession("b", Instant.parse("2027-03-20T12:30:00Z"), 60, false)
        val ahead = AlarmPlanner.planAhead(now, listOf(today, tomorrow), 0, lock.copy(enabled = false), session)
        assertEquals(listOf(130), ahead.filter { it.kind == AlarmKind.TimeLimitEnd }.map { it.requestCode })
        assertTrue(ahead.none { it.kind is AlarmKind.PrayerReminder || it.kind == AlarmKind.Bedtime })
    }
}
