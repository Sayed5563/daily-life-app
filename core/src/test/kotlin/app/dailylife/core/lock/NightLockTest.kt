package app.dailylife.core.lock

import app.dailylife.core.settings.Lang
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightLockTest {
    private val yt = "com.google.android.youtube"
    private val s = NightLockSettings()
    private val london = ZoneId.of("Europe/London")

    private fun at(day: Int, h: Int, m: Int, sec: Int = 0): ZonedDateTime =
        ZonedDateTime.of(2027, 3, day, h, m, sec, 0, london)

    @Test fun windowCrossesMidnight() {
        assertFalse(NightLock.inWindow(LocalTime.of(22, 59), s))
        assertTrue(NightLock.inWindow(LocalTime.of(23, 0), s))
        assertTrue(NightLock.inWindow(LocalTime.of(2, 0), s))
        assertFalse(NightLock.inWindow(LocalTime.of(6, 0), s))
    }

    @Test fun windowAfterMidnightBedtime() {
        val late = s.copy(bedtime = LocalTime.of(0, 30))
        assertTrue(NightLock.inWindow(LocalTime.of(0, 30), late))
        assertFalse(NightLock.inWindow(LocalTime.of(23, 50), late))
    }

    @Test fun nightKey() {
        assertEquals(LocalDate.of(2027, 3, 20), NightLock.nightKey(LocalDateTime.of(2027, 3, 21, 2, 0), s))
        assertEquals(LocalDate.of(2027, 3, 20), NightLock.nightKey(LocalDateTime.of(2027, 3, 20, 23, 30), s))
    }

    @Test fun decide() {
        val st = LockState()
        assertEquals(LockDecision.Block(1), NightLock.decide(yt, at(20, 23, 30), s, st))
        assertEquals(LockDecision.Allow, NightLock.decide("com.whatsapp", at(20, 23, 30), s, st))
        assertEquals(LockDecision.Allow, NightLock.decide(yt, at(20, 22, 0), s, st))
        assertEquals(LockDecision.Allow, NightLock.decide(yt, at(20, 23, 30), s.copy(enabled = false), st))
    }

    @Test fun waitThenSubmit() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        assertFalse(NightLock.canSubmit(t.plusSeconds(59).toInstant(), waiting))
        assertTrue(NightLock.canSubmit(t.plusSeconds(60).toInstant(), waiting))
        assertNull(NightLock.submit("I choose to open YouTube", "YouTube", Lang.EN, t.plusSeconds(70), s, waiting))
        val done = NightLock.submit("  i choose to open youtube   now ", "YouTube", Lang.EN, t.plusSeconds(70), s, waiting)!!
        assertEquals(ActiveUnlock(yt, t.plusSeconds(70).plusMinutes(10).toInstant()), done.active)
        assertNull(done.wait)
        assertEquals(1, done.unlocksUsed[LocalDate.of(2027, 3, 20)])
    }

    @Test fun submitTooEarlyIsRejected() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        assertNull(NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, t.plusSeconds(30), s, waiting))
    }

    @Test fun submitWithoutWaitIsRejected() {
        assertNull(NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, at(20, 23, 30), s, LockState()))
    }

    @Test fun unlockedAppIsAllowedUntilExpiry() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        val done = NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, t.plusSeconds(60), s, waiting)!!
        assertEquals(LockDecision.Allow, NightLock.decide(yt, t.plusSeconds(60).plusMinutes(9), s, done))
        assertEquals(LockDecision.Block(0), NightLock.decide(yt, t.plusSeconds(60).plusMinutes(10), s, done))
    }

    @Test fun unlockOnlyAppliesToWaitedPackage() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        val done = NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, t.plusSeconds(60), s, waiting)!!
        val other = s.copy(lockedPackages = setOf(yt, "com.other"))
        assertEquals(LockDecision.Block(0), NightLock.decide("com.other", t.plusSeconds(120), other, done))
    }

    @Test fun noSecondUnlockSameNight() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        val done = NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, t.plusSeconds(60), s, waiting)!!
        assertNull(NightLock.startWait(yt, t.plusMinutes(30), s, done))
    }

    @Test fun unlockUsedBeforeMidnightStillCountsAfterMidnight() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        val done = NightLock.submit("I choose to open YouTube now", "YouTube", Lang.EN, t.plusSeconds(60), s, waiting)!!
        assertNull(NightLock.startWait(yt, at(21, 2, 0), s, done))
        assertNotNull(NightLock.startWait(yt, at(21, 23, 30), s, done))
    }

    @Test fun leavingDuringWaitRestartsTheWait() {
        val t = at(20, 23, 30)
        val first = NightLock.startWait(yt, t, s, LockState())!!
        val cancelled = NightLock.cancelWait(first)
        assertNull(cancelled.wait)
        val again = NightLock.startWait(yt, t.plusSeconds(31), s, cancelled)!!
        assertFalse(NightLock.canSubmit(t.plusSeconds(61).toInstant(), again))
        assertTrue(NightLock.canSubmit(t.plusSeconds(91).toInstant(), again))
    }

    @Test fun arabicSentence() {
        assertEquals("أختار أن أفتح يوتيوب الآن", NightLock.sentence("يوتيوب", Lang.AR))
    }

    @Test fun unicodeSpacesCountAsSpaces() {
        val t = at(20, 23, 30)
        val waiting = NightLock.startWait(yt, t, s, LockState())!!
        val typed = "I\u00A0choose\u2009to open\u3000YouTube\u202Fnow"
        assertNotNull(NightLock.submit(typed, "YouTube", Lang.EN, t.plusSeconds(70), s, waiting))
    }

    @Test fun nextBedtimeIsTonightOrTomorrow() {
        assertEquals(at(20, 23, 0), NightLock.nextBedtime(at(20, 22, 55), s))
        assertEquals(at(21, 23, 0), NightLock.nextBedtime(at(20, 23, 0), s))
        assertEquals(at(21, 23, 0), NightLock.nextBedtime(at(20, 23, 30), s))
        assertEquals(at(21, 23, 0), NightLock.nextBedtime(at(21, 2, 0), s))
    }

    @Test fun nextBedtimeAcrossTheClockChange() {
        // 28 March 2027: clocks go forward at 01:00 GMT, so 23:00 that evening is BST.
        val next = NightLock.nextBedtime(at(28, 12, 0), s)
        assertEquals(ZonedDateTime.of(2027, 3, 28, 23, 0, 0, 0, london), next)
        assertEquals(java.time.Instant.parse("2027-03-28T22:00:00Z"), next.toInstant())
    }

    // --- R23: inside the window, nothing may weaken the lock ---

    @Test fun guardOnlyInsideTheWindowOfAnEnabledLock() {
        assertTrue(NightLock.changesGuarded(at(20, 23, 30), s))
        assertTrue(NightLock.changesGuarded(at(21, 5, 59), s))
        assertFalse(NightLock.changesGuarded(at(20, 14, 0), s))
        assertFalse(NightLock.changesGuarded(at(20, 23, 30), s.copy(enabled = false)))
    }

    @Test fun weakeningChanges() {
        assertTrue(NightLock.weakens(s, s.copy(enabled = false)))
        assertTrue(NightLock.weakens(s, s.copy(lockedPackages = emptySet())))
        assertTrue(NightLock.weakens(s, s.copy(bedtime = LocalTime.of(23, 15))))
        assertTrue(NightLock.weakens(s, s.copy(bedtime = LocalTime.of(1, 0)))) // later, past midnight
        assertTrue(NightLock.weakens(s, s.copy(wake = LocalTime.of(5, 0))))
    }

    @Test fun tighteningChanges() {
        assertFalse(NightLock.weakens(s, s))
        assertFalse(NightLock.weakens(s, s.copy(lockedPackages = s.lockedPackages + "com.example.game")))
        assertFalse(NightLock.weakens(s, s.copy(bedtime = LocalTime.of(22, 0))))
        assertFalse(NightLock.weakens(s, s.copy(wake = LocalTime.of(7, 0))))
        assertFalse(NightLock.weakens(s.copy(enabled = false), s))
        // A switched-off lock has nothing to weaken.
        assertFalse(NightLock.weakens(s.copy(enabled = false), s.copy(enabled = false, bedtime = LocalTime.of(1, 0))))
    }
}
