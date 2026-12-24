package app.dailylife.core.wake

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WakePlanTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(zone).toInstant()
    private val every = DayOfWeek.entries.toSet()

    // 24 December 2026 is a Thursday.
    private fun alarm(time: String, days: Set<DayOfWeek> = emptySet(), since: String = "2026-12-24T12:00") =
        WakeAlarm(1, LocalTime.parse(time), days = days, doneUntil = at(since))

    @Test fun aOneTimeAlarmRingsAtTheNextSuchTime() {
        assertEquals(at("2026-12-24T13:00"), WakePlan.due(alarm("13:00"), zone))
        assertEquals(at("2026-12-25T07:00"), WakePlan.due(alarm("07:00"), zone))
        assertEquals(at("2026-12-25T00:00"), WakePlan.due(alarm("00:00", since = "2026-12-24T23:59"), zone))
        assertEquals(at("2026-12-25T12:00"), WakePlan.due(alarm("12:00"), zone)) // exactly now is tomorrow
    }

    @Test fun repeatDaysAreKept() {
        val a = alarm("07:00", setOf(MONDAY, FRIDAY))
        assertEquals(at("2026-12-25T07:00"), WakePlan.due(a, zone))
        assertEquals(at("2026-12-28T07:00"), WakePlan.due(a.copy(doneUntil = at("2026-12-25T07:00")), zone))
        // Today's day, but its time has passed: a week later.
        assertEquals(at("2026-12-28T07:00"), WakePlan.due(alarm("07:00", setOf(MONDAY), "2026-12-21T07:00"), zone))
    }

    @Test fun offNeverRings() = assertNull(WakePlan.due(alarm("07:00", every).copy(on = false), zone))

    @Test fun aRepeatGoesOnAfterStopAndAOneTimeAlarmSwitchesOff() {
        val ringing = WakePlan.ring(alarm("07:00", every), at("2026-12-25T07:00"))
        assertEquals(at("2026-12-26T07:00"), WakePlan.due(ringing, zone)) // already armed while it rings
        val stopped = WakePlan.stop(ringing)
        assertTrue(stopped.on)
        assertEquals(at("2026-12-26T07:00"), WakePlan.due(stopped, zone))

        val once = WakePlan.ring(alarm("07:00"), at("2026-12-25T07:00"))
        assertNull(WakePlan.due(once, zone))
        assertFalse(WakePlan.stop(once).on)
    }

    @Test fun snoozeRingsAgainAndLeavesTheRepeatAlone() {
        for (days in listOf(emptySet(), every)) {
            val snoozed = WakePlan.snooze(WakePlan.ring(alarm("07:00", days), at("2026-12-25T07:00")), at("2026-12-25T07:02"))
            assertTrue(snoozed.on)
            assertEquals(at("2026-12-25T07:07"), WakePlan.due(snoozed, zone))
            val twice = WakePlan.snooze(WakePlan.ring(snoozed, at("2026-12-25T07:07")), at("2026-12-25T07:08"))
            assertEquals(at("2026-12-25T07:13"), WakePlan.due(twice, zone))
            val stopped = WakePlan.stop(WakePlan.ring(twice, at("2026-12-25T07:13")))
            assertEquals(if (days.isEmpty()) null else at("2026-12-26T07:00"), WakePlan.due(stopped, zone))
        }
    }

    @Test fun aRestartOverTheAlarmTimeStillRings() {
        val a = alarm("07:00")
        val settled = WakePlan.settle(a, at("2026-12-25T07:20"), zone)
        assertFalse(settled.missed)
        assertEquals(at("2026-12-25T07:00"), WakePlan.due(settled.alarm, zone))
        // Restarted while it rang: "ringing" is cleared by the caller, and it is due again.
        assertEquals(at("2026-12-25T07:00"), WakePlan.due(WakePlan.ring(a, at("2026-12-25T07:00")).copy(ringing = null), zone))
    }

    @Test fun offForTooLongIsMissed() {
        val once = WakePlan.settle(alarm("07:00"), at("2026-12-25T09:00"), zone)
        assertTrue(once.missed)
        assertFalse(once.alarm.on)
        val daily = WakePlan.settle(alarm("07:00", every), at("2026-12-27T09:00"), zone)
        assertTrue(daily.missed)
        assertEquals(at("2026-12-28T07:00"), WakePlan.due(daily.alarm, zone))
        // Off for days, back ten minutes after today's: that one rings.
        val back = WakePlan.settle(alarm("07:00", every), at("2026-12-27T07:10"), zone)
        assertEquals(at("2026-12-27T07:00"), WakePlan.due(back.alarm, zone))
        val snooze = alarm("07:00", every).copy(doneUntil = at("2026-12-25T07:00"), snoozedUntil = at("2026-12-25T07:05"))
        assertTrue(WakePlan.settle(snooze, at("2026-12-25T09:00"), zone).missed)
        assertEquals(at("2026-12-26T07:00"), WakePlan.due(WakePlan.settle(snooze, at("2026-12-25T09:00"), zone).alarm, zone))
    }

    @Test fun nothingIsMissedWhenNothingWasDue() {
        val s = WakePlan.settle(alarm("07:00", every), at("2026-12-24T22:00"), zone)
        assertFalse(s.missed)
        assertEquals(alarm("07:00", every), s.alarm)
    }

    @Test fun aClockSetBackDoesNotSilenceIt() {
        // The date was a month ahead when it was set.
        val a = alarm("07:00", every, since = "2027-01-24T12:00")
        assertEquals(at("2026-12-25T07:00"), WakePlan.due(WakePlan.settle(a, at("2026-12-24T12:00"), zone).alarm, zone))
        val snoozed = alarm("07:00").copy(snoozedUntil = at("2027-01-24T12:05"))
        assertEquals(at("2026-12-24T12:05"), WakePlan.due(WakePlan.settle(snoozed, at("2026-12-24T12:00"), zone).alarm, zone))
        // A correction of a few seconds right after it rang does not ring it twice.
        val rang = alarm("07:00", every).copy(doneUntil = at("2026-12-25T07:00"))
        assertEquals(at("2026-12-26T07:00"), WakePlan.due(WakePlan.settle(rang, at("2026-12-25T06:59:58"), zone).alarm, zone))
    }

    @Test fun summerTimeKeepsTheWallClock() {
        assertEquals(at("2027-03-28T07:00"), WakePlan.due(alarm("07:00", every, "2027-03-27T07:00"), zone))
        // 01:30 does not exist on 28 March 2027: it rings an hour later, not never.
        assertEquals(at("2027-03-28T02:30"), WakePlan.due(alarm("01:30", every, "2027-03-27T12:00"), zone))
        // 01:30 comes twice on 31 October 2027: once is enough.
        val first = WakePlan.due(alarm("01:30", every, "2027-10-30T12:00"), zone)!!
        assertEquals(at("2027-11-01T01:30"), WakePlan.due(alarm("01:30", every).copy(doneUntil = first), zone))
    }

    @Test fun changingAnAlarmEndsItsSnooze() {
        val a = alarm("07:00", every).copy(snoozedUntil = at("2026-12-25T07:05"))
        assertEquals(at("2026-12-26T07:00"), WakePlan.due(WakePlan.fresh(a, true, at("2026-12-25T07:01")), zone))
    }
}
