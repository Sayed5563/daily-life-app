package app.dailylife.core.stats

import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.prayer.PrayerSlot
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StatsTest {
    private val zone = ZoneId.of("Europe/London")
    private val start = LocalDate.of(2027, 3, 1)
    private val empty = Logs(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

    private fun marks(date: LocalDate, onTime: Int, late: Int = 0): List<PrayerMark> {
        val slots = PrayerSlot.values()
        return (0 until onTime + late).map { PrayerMark(date, slots[it % 3], it < onTime) }
    }

    private fun pages(date: LocalDate, n: Int) = ReadingEntry(date, "b", n, 10)
    private fun done(date: LocalDate, done: Boolean = true) = ChallengeEntry(date, null, null, "t", done)
    private fun practice(date: LocalDate, m: Int) = PracticeEntry(date, "s", null, m)

    @Test
    fun weekCountsOnTimePrayersOnly() {
        val prayers = (0 until 7).flatMap { marks(start.plusDays(it.toLong()), 3) }
            .mapIndexed { i, m -> if (i < 2) m.copy(onTime = false) else m }
        val w = Stats.week(start, empty.copy(prayers = prayers), zone)
        assertEquals(19, w.prayersOnTime)
        assertEquals(21, w.prayersTotal)
    }

    @Test
    fun weekSumsLimits() {
        val t = Instant.parse("2027-03-02T15:00:00Z")
        val limits = listOf(
            start to TimeLimitRecord("a", t, 120, 130, 10),
            start.plusDays(1) to TimeLimitRecord("b", t, 180, 120, 0),
            start.plusDays(7) to TimeLimitRecord("c", t, 999, 999, 999),
        )
        val w = Stats.week(start, empty.copy(limits = limits), zone)
        assertEquals(300, w.limitPlannedMinutes)
        assertEquals(250, w.limitUsedMinutes)
        assertEquals(10, w.overtimeMinutes)
    }

    @Test
    fun weekSumsOtherLogsAndLockOffInZone() {
        val logs = empty.copy(
            reading = listOf(pages(start, 5), pages(start.plusDays(6), 7), pages(start.plusDays(7), 100)),
            challenges = listOf(done(start), done(start.plusDays(1), false), done(start.plusDays(8))),
            practice = listOf(practice(start, 20), practice(start.plusDays(3), 10)),
            lockOff = listOf(
                LockOffEvent(Instant.parse("2027-03-01T00:00:00Z")),
                LockOffEvent(Instant.parse("2027-03-07T23:59:00Z")),
                LockOffEvent(Instant.parse("2027-03-08T00:00:00Z")),
                LockOffEvent(Instant.parse("2027-02-28T23:59:00Z")),
            ),
        )
        val w = Stats.week(start, logs, zone)
        assertEquals(12, w.pages)
        assertEquals(1, w.challengesDone)
        assertEquals(30, w.practiceMinutes)
        assertEquals(2, w.lockOffCount)
    }

    @Test
    fun heatLevels() {
        val d = start
        assertEquals(0, Stats.heatLevel(Habit.PRAYERS, d, empty))
        assertEquals(2, Stats.heatLevel(Habit.PRAYERS, d, empty.copy(prayers = marks(d, 2, 1))))
        assertEquals(3, Stats.heatLevel(Habit.PRAYERS, d, empty.copy(prayers = marks(d, 3))))
        listOf(0 to 0, 1 to 1, 9 to 1, 10 to 2, 24 to 2, 25 to 3, 80 to 3).forEach { (p, lvl) ->
            val logs = if (p == 0) empty else empty.copy(reading = listOf(pages(d, p)))
            assertEquals(lvl, Stats.heatLevel(Habit.READING, d, logs), "pages $p")
        }
        assertEquals(3, Stats.heatLevel(Habit.CHALLENGE, d, empty.copy(challenges = listOf(done(d)))))
        assertEquals(0, Stats.heatLevel(Habit.CHALLENGE, d, empty.copy(challenges = listOf(done(d, false)))))
        listOf(0 to 0, 1 to 1, 14 to 1, 15 to 2, 29 to 2, 30 to 3).forEach { (m, lvl) ->
            val logs = if (m == 0) empty else empty.copy(practice = listOf(practice(d, m)))
            assertEquals(lvl, Stats.heatLevel(Habit.SKILLS, d, logs), "minutes $m")
        }
    }

    @Test
    fun streakAllowsTodayNotYetDone() {
        val today = start
        val logs = empty.copy(reading = (1L..3L).map { pages(today.minusDays(it), 5) })
        assertEquals(3, Stats.streak(Habit.READING, today, logs))
        val withToday = logs.copy(reading = logs.reading + pages(today, 5))
        assertEquals(4, Stats.streak(Habit.READING, today, withToday))
    }

    @Test
    fun prayersStreakNeedsAllThree() {
        val today = start
        val prayers = marks(today.minusDays(1), 3) + marks(today.minusDays(2), 2, 1) + marks(today.minusDays(3), 3)
        assertEquals(1, Stats.streak(Habit.PRAYERS, today, empty.copy(prayers = prayers)))
    }

    @Test
    fun streakBreaksOnGap() {
        val today = start
        val logs = empty.copy(
            reading = listOf(pages(today, 5), pages(today.minusDays(1), 5), pages(today.minusDays(3), 5)),
        )
        assertEquals(2, Stats.streak(Habit.READING, today, logs))
        assertEquals(0, Stats.streak(Habit.READING, today, empty))
    }

    @Test
    fun monthHasEveryDay() {
        val m = Stats.month(Habit.READING, YearMonth.of(2027, 2), empty.copy(reading = listOf(pages(LocalDate.of(2027, 2, 3), 30))))
        assertEquals(28, m.size)
        assertEquals(LocalDate.of(2027, 2, 1), m.keys.first())
        assertEquals(LocalDate.of(2027, 2, 28), m.keys.last())
        assertEquals(3, m[LocalDate.of(2027, 2, 3)])
        assertEquals(0, m[LocalDate.of(2027, 2, 4)])
    }
}
