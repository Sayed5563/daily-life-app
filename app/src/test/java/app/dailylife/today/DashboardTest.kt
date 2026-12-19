package app.dailylife.today

import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.prayer.SlotTime
import app.dailylife.core.stats.ReadingEntry
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardTest {
    private val zone = ZoneId.of("Europe/London")
    private val date = LocalDate.of(2026, 12, 19)
    private val yesterday = date.minusDays(1)

    private fun block(id: String, kind: BlockKind, minutes: Int, limit: Int? = null) =
        Block(id, kind, anchor = Anchor.Clock(LocalTime.of(9, 0)), durationMinutes = minutes, timeLimitMinutes = limit)

    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(date, LocalTime.of(h, m), zone)

    private fun planned(id: String, startH: Int, endH: Int, kind: BlockKind = BlockKind.STUDY, afterDayEnd: Boolean = false) =
        TimelineItem.Planned(block(id, kind, (endH - startH) * 60), at(startH), at(endH), afterDayEnd)

    private fun prayer(slot: PrayerSlot, startH: Int, endH: Int) = TimelineItem.Prayer(SlotTime(slot, at(startH), at(endH)))

    private fun record(id: String, used: Int, over: Int = 0) =
        TimeLimitRecord(id, Instant.EPOCH, 60, used, over)

    private val tomorrowFajr = at(5).plusDays(1)

    private fun tiles(
        blocks: List<Block> = emptyList(),
        done: Set<String> = emptySet(),
        prayed: Map<PrayerSlot, Boolean> = emptyMap(),
        limits: List<Pair<LocalDate, TimeLimitRecord>> = emptyList(),
        reading: List<ReadingEntry> = emptyList(),
    ) = tilesFor(date, blocks, done, prayed, PrayerSlot.entries.size, limits, reading)

    @Test fun emptyDayIsAllZero() {
        val t = tiles()
        assertEquals(Tiles(0, 3, 0, 0, 0, 0, 0), t)
        assertFalse(t.gamingPlanned)
        assertEquals(0, t.gamingLeftMin)
        assertEquals(0, t.gamingOverMin)
    }

    @Test fun prayersCountLateMarksToo() {
        val t = tiles(prayed = mapOf(PrayerSlot.FAJR to true, PrayerSlot.DHUHR_ASR to false))
        assertEquals(2, t.prayersMarked)
        assertEquals(3, t.prayerSlots)
    }

    @Test fun focusSumsStudyAndWorkIncludingAfterDayEnd() {
        val blocks = listOf(
            block("s", BlockKind.STUDY, 60), block("w", BlockKind.WORK, 90), block("r", BlockKind.READING, 30),
        )
        val t = tiles(blocks, done = setOf("s", "r"))
        assertEquals(60, t.focusDoneMin)
        assertEquals(150, t.focusPlannedMin)
    }

    @Test fun gamingLeftAndOver() {
        val blocks = listOf(block("g", BlockKind.GAMING, 60, limit = 60))
        val a = tiles(blocks, limits = listOf(date to record("g", 45)))
        assertTrue(a.gamingPlanned)
        assertEquals(60, a.gamingAllowanceMin)
        assertEquals(45, a.gamingUsedMin)
        assertEquals(15, a.gamingLeftMin)
        assertEquals(0, a.gamingOverMin)
        // The core counts overtime inside used: 70 minutes used of 60 is 10 over.
        val b = tiles(blocks, limits = listOf(date to record("g", 70, 10)))
        assertEquals(70, b.gamingUsedMin)
        assertEquals(0, b.gamingLeftMin)
        assertEquals(10, b.gamingOverMin)
    }

    @Test fun gamingRecordsFromOtherDaysIgnored() {
        val blocks = listOf(block("g", BlockKind.GAMING, 60, limit = 60))
        val t = tiles(blocks, limits = listOf(yesterday to record("g", 55), date to record("g", 10)))
        assertEquals(10, t.gamingUsedMin)
        assertEquals(50, t.gamingLeftMin)
    }

    @Test fun readingSumsTodaysPagesOnly() {
        val t = tiles(reading = listOf(
            ReadingEntry(date, "a", 12, 10), ReadingEntry(date, "b", 8, 5), ReadingEntry(yesterday, "a", 30, 20),
        ))
        assertEquals(20, t.readingPagesToday)
    }

    @Test fun upNextTakesNextThreeNotDone() {
        val items = (1..5).map { planned("b$it", 10 + it, 11 + it) }
        val r = upNext(items, setOf("b1"), emptyMap(), at(10), tomorrowFajr) as UpNext.Items
        assertEquals(listOf("b2", "b3", "b4"), r.items.map { (it as TimelineItem.Planned).block.id })
    }

    @Test fun upNextKeepsAStartedBlockThatIsNotDone() {
        val items = listOf(planned("started", 9, 11), planned("later", 12, 13))
        val r = upNext(items, emptySet(), emptyMap(), at(10), tomorrowFajr) as UpNext.Items
        assertEquals(listOf("started", "later"), r.items.map { (it as TimelineItem.Planned).block.id })
        val dropped = upNext(items, emptySet(), emptyMap(), at(11, 30), tomorrowFajr) as UpNext.Items
        assertEquals(listOf("later"), dropped.items.map { (it as TimelineItem.Planned).block.id })
    }

    @Test fun upNextSkipsMarkedAndPastPrayers() {
        val items = listOf(
            prayer(PrayerSlot.FAJR, 5, 7),
            prayer(PrayerSlot.DHUHR_ASR, 12, 16),
            prayer(PrayerSlot.MAGHRIB_ISHA, 17, 22),
        )
        val r = upNext(items, emptySet(), mapOf(PrayerSlot.DHUHR_ASR to true), at(8), tomorrowFajr) as UpNext.Items
        assertEquals(listOf(PrayerSlot.MAGHRIB_ISHA), r.items.map { (it as TimelineItem.Prayer).slot.slot })
    }

    @Test fun upNextAfterLastItemIsDayDoneWithTomorrowsFajr() {
        val items = listOf(planned("a", 9, 10), prayer(PrayerSlot.MAGHRIB_ISHA, 17, 22))
        assertEquals(UpNext.DayDone(tomorrowFajr), upNext(items, emptySet(), emptyMap(), at(23), tomorrowFajr))
        assertEquals(UpNext.DayDone(tomorrowFajr), upNext(emptyList(), emptySet(), emptyMap(), at(9), tomorrowFajr))
    }
}
