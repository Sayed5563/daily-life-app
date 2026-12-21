package app.dailylife.core.live

import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.prayer.SlotTime
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private inline fun <reified T> assertIs(value: Any?): T = value as? T ?: throw AssertionError("Expected ${T::class.simpleName}, was $value")

class LiveCountdownTest {
    private val zone = ZoneId.of("Asia/Bahrain")
    private val date = LocalDate.of(2027, 3, 20)
    private fun at(h: Int, m: Int, s: Int = 0, d: LocalDate = date): ZonedDateTime = d.atTime(h, m, s).atZone(zone)
    private fun day(d: LocalDate) = PrayerDay(
        d,
        listOf(
            SlotTime(PrayerSlot.FAJR, at(4, 30, d = d), at(5, 45, d = d)),
            SlotTime(PrayerSlot.DHUHR_ASR, at(11, 45, d = d), at(17, 50, d = d)),
            SlotTime(PrayerSlot.MAGHRIB_ISHA, at(18, 5, d = d), at(23, 10, d = d)),
        ),
    )
    private val lock = NightLockSettings(LocalTime.of(23, 0), LocalTime.of(4, 50))

    private fun plan(
        now: ZonedDateTime, reminder: Int = 15, prayed: Set<Pair<LocalDate, PrayerSlot>> = emptySet(),
        lock: NightLockSettings? = null, challenge: Pair<ZonedDateTime, ZonedDateTime>? = null, dismissed: Set<String> = emptySet(),
    ) = LiveCountdown.plan(now, listOf(day(now.toLocalDate()), day(now.toLocalDate().plusDays(1))), reminder, prayed, lock, challenge, dismissed)

    @Test
    fun appearsExactlyTheChosenMinutesBefore() {
        for (minutes in listOf(5, 10, 15, 20, 30)) {
            val start = at(18, 5).minusMinutes(minutes.toLong())
            val before = plan(start.minusSeconds(1), minutes)
            assertNull(before.show)
            assertEquals(start, before.next)
            val soon = assertIs<Live.PrayerSoon>(plan(start, minutes).show)
            assertEquals(PrayerSlot.MAGHRIB_ISHA to at(18, 5), soon.slot to soon.until)
        }
    }

    @Test
    fun offMeansNoPrayerCountdown() {
        assertEquals(LivePlan(null, null), plan(at(18, 0), 0))
        assertNull(plan(at(18, 5), 0).show)
    }

    @Test
    fun saysNowForFiveMinutesThenGoes() {
        assertIs<Live.PrayerSoon>(plan(at(18, 4, 59)).show)
        assertIs<Live.PrayerNow>(plan(at(18, 5)).show)
        assertEquals(at(18, 10), plan(at(18, 5)).next)
        assertIs<Live.PrayerNow>(plan(at(18, 9, 59)).show)
        assertNull(plan(at(18, 10)).show)
    }

    @Test
    fun tickingThePrayerRemovesIt() {
        assertNull(plan(at(18, 6), prayed = setOf(date to PrayerSlot.MAGHRIB_ISHA)).show)
        // Yesterday's tick does not count for today.
        assertIs<Live.PrayerNow>(plan(at(18, 6), prayed = setOf(date.minusDays(1) to PrayerSlot.MAGHRIB_ISHA)).show)
    }

    @Test
    fun aDismissedCountdownStaysAwayButThePrayerItselfIsStillAnnounced() {
        val key = plan(at(17, 55)).show!!.key
        assertNull(plan(at(17, 56), dismissed = setOf(key)).show)
        assertNull(plan(at(17, 56), reminder = 30, dismissed = setOf(key)).show)
        assertIs<Live.PrayerNow>(plan(at(18, 5), dismissed = setOf(key)).show)
    }

    @Test
    fun nightLockIsAnnouncedShownAndEndsWithTheLock() {
        assertNull(plan(at(22, 44, 59), lock = lock).show)
        assertEquals(at(23, 0), assertIs<Live.LockSoon>(plan(at(22, 45), lock = lock).show).until)
        assertEquals(at(4, 50, d = date.plusDays(1)), assertIs<Live.LockOn>(plan(at(23, 0), lock = lock).show).until)
        // After midnight, but past dawn's five minutes, it is still last night's lock.
        assertEquals(at(4, 50), assertIs<Live.LockOn>(plan(at(4, 40), lock = lock).show).until)
        assertNull(plan(at(4, 50), lock = lock).show)
    }

    @Test
    fun aPrayerBeatsTheNightLockAndTheRunningChallengeBeatsBoth() {
        assertIs<Live.PrayerSoon>(plan(at(4, 20), lock = lock).show)
        assertIs<Live.Challenge>(plan(at(4, 20), lock = lock, challenge = at(4, 10) to at(4, 25)).show)
    }

    @Test
    fun theChallengeEndsByItself() {
        val c = at(14, 0) to at(14, 15)
        assertEquals(at(14, 15), plan(at(14, 0), challenge = c).next)
        assertIs<Live.ChallengeOver>(plan(at(14, 15), challenge = c).show)
        assertNull(plan(at(14, 18), challenge = c).show)
    }

    @Test
    fun aLockWithinOneDay() {
        val nap = NightLockSettings(LocalTime.of(1, 0), LocalTime.of(9, 0))
        assertIs<Live.LockSoon>(plan(at(0, 45), lock = nap).show)
        assertEquals(at(9, 0), assertIs<Live.LockOn>(plan(at(8, 0), lock = nap).show).until)
    }
}
