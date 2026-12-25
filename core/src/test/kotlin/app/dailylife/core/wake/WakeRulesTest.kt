package app.dailylife.core.wake

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WakeRulesTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(day: Int, h: Int, m: Int = 0): Instant = ZonedDateTime.of(2027, 3, day, h, m, 0, 0, zone).toInstant()
    private val daily = DayOfWeek.entries.toSet()
    private fun alarm(h: Int, id: Int = 1, days: Set<DayOfWeek> = daily, important: Boolean = false) =
        WakeAlarm(id, LocalTime.of(h, 0), days = days, important = important, doneUntil = at(1, 12))
    private val night = QuietHours(true, LocalTime.of(22, 0), LocalTime.of(7, 0))

    @Test fun nothingIsSkippedByDefault() {
        for (h in 0..23) assertEquals(WakePlan.due(alarm(h), zone), WakePlan.nextRing(alarm(h), WakeRules(), zone))
    }

    @Test fun quietHoursRunPastMidnightAndEndOnTime() {
        assertTrue(night.covers(LocalTime.of(22, 0)))
        assertTrue(night.covers(LocalTime.of(3, 0)))
        assertFalse(night.covers(LocalTime.of(7, 0)))
        assertFalse(night.copy(on = false).covers(LocalTime.of(3, 0)))
        assertFalse(night.copy(to = LocalTime.of(22, 0)).covers(LocalTime.of(22, 0)))
        assertTrue(QuietHours(true, LocalTime.of(13, 0), LocalTime.of(15, 0)).covers(LocalTime.of(14, 0)))
    }

    @Test fun importantRingsUnlessEverythingIsMuted() {
        val r = WakeRules(night)
        assertEquals(WakeSkip.QUIET, r.skip(alarm(6), at(2, 6), zone))
        assertNull(r.skip(alarm(6, important = true), at(2, 6), zone))
        assertEquals(WakeSkip.QUIET, r.copy(quiet = night.copy(importantRings = false)).skip(alarm(6, important = true), at(2, 6), zone))
        assertNull(r.skip(alarm(8), at(2, 8), zone))
    }

    @Test fun aProfileSkipsTheOthersAndAnUnknownOneSkipsNothing() {
        val r = WakeRules(profiles = listOf(WakeProfile("p", "P", setOf(1))), activeProfile = "p")
        assertNull(r.skip(alarm(8, 1), at(2, 8), zone))
        assertEquals(WakeSkip.PROFILE, r.skip(alarm(8, 2), at(2, 8), zone))
        assertNull(r.copy(activeProfile = "gone").skip(alarm(8, 2), at(2, 8), zone))
        assertNull(r.with(2).skip(alarm(8, 2), at(2, 8), zone))
        assertEquals(WakeSkip.PROFILE, r.with(2).without(2).skip(alarm(8, 2), at(2, 8), zone))
    }

    @Test fun theNextRingIsTheOneThatRings() {
        assertNull(WakePlan.nextRing(alarm(6), WakeRules(night), zone))
        assertEquals(at(2, 8), WakePlan.nextRing(alarm(8), WakeRules(night), zone))
        // Snoozed into the quiet hours: it rang, so it rings again.
        val snoozed = alarm(21).copy(snoozedUntil = at(1, 22, 5))
        assertEquals(at(1, 22, 5), WakePlan.nextRing(snoozed, WakeRules(night), zone))
        assertNull(WakePlan.nextRing(alarm(8).copy(on = false), WakeRules(), zone))
    }

    @Test fun aSkippedMomentIsOver() {
        assertEquals(at(3, 6), WakePlan.due(WakePlan.skip(alarm(6), at(2, 6)), zone))
        assertFalse(WakePlan.skip(alarm(6, days = emptySet()), at(2, 6)).on)
    }

    @Test fun theTimerRingsToTheSecondAndIsNeverSkipped() {
        val end = at(1, 23, 10).plusSeconds(7)
        val t = WakeAlarm(9, LocalTime.of(23, 10), at = end, doneUntil = at(1, 23, 0))
        assertEquals(end, WakePlan.due(t, zone))
        val all = WakeRules(night.copy(importantRings = false), listOf(WakeProfile("p", "P")), "p")
        assertEquals(end, WakePlan.nextRing(t, all, zone))
        assertNull(WakePlan.due(WakePlan.stop(WakePlan.ring(t, end)), zone))
        assertFalse(WakePlan.settle(t, end.plusSeconds(60), zone).missed)
        assertTrue(WakePlan.settle(t, end.plusSeconds(3600), zone).missed)
    }

    @Test fun statisticsCountOnlyWhatRang() {
        fun e(day: Int, o: WakeOutcome, snoozes: Int = 0, task: Boolean = false, timer: Boolean = false) =
            WakeEntry(at(day, 7), "Up", WakeCategory.OTHER, o, snoozes, task, timer = timer)
        val s = WakeStats.of(
            listOf(
                e(10, WakeOutcome.STOPPED, 2), e(9, WakeOutcome.SOLVED, task = true), e(8, WakeOutcome.GAVE_UP, task = true),
                e(7, WakeOutcome.STOPPED), e(10, WakeOutcome.SKIPPED_QUIET), e(10, WakeOutcome.STOPPED, timer = true),
            ),
            at(10, 20), zone,
        )
        assertEquals(2, s.streak)
        assertEquals(2, s.snoozesToday)
        assertEquals(4, s.rings)
        assertEquals(50, s.tasksSolved)
        assertEquals(75, s.answered)
        assertEquals("Up", s.mostUsed)
        assertNull(WakeStats.of(emptyList(), at(10, 20), zone).answered)
    }

    @Test fun strangeExtrasBecomeSane() {
        val e = WakeExtras(ringMinutes = 999, preVolume = 0, afterVolume = 500, qr = " ").sane()
        assertEquals(WakeExtras.RING_MINUTES, e.ringMinutes)
        assertEquals(20, e.preVolume)
        assertEquals(100, e.afterVolume)
        assertNull(e.qr)
    }
}
