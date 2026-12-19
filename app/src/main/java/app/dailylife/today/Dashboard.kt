package app.dailylife.today

import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.stats.ReadingEntry
import java.time.LocalDate
import java.time.ZonedDateTime

/** Pages a day of reading aims for; the Reading tile's ring fills towards this. */
const val READING_TARGET_PAGES = 20

/**
 * The numbers the Today dashboard tiles draw. All derived values are safe on an empty day.
 * Gaming used is the sum of the records' used minutes; the core already counts overtime inside used
 * (overtime = used - limit), so it is not added again.
 */
data class Tiles(
    val prayersMarked: Int,
    val prayerSlots: Int,
    val focusDoneMin: Int,
    val focusPlannedMin: Int,
    val gamingUsedMin: Int,
    val gamingAllowanceMin: Int,
    val readingPagesToday: Int,
) {
    val gamingPlanned: Boolean get() = gamingAllowanceMin > 0
    val gamingLeftMin: Int get() = (gamingAllowanceMin - gamingUsedMin).coerceAtLeast(0)
    val gamingOverMin: Int get() = (gamingUsedMin - gamingAllowanceMin).coerceAtLeast(0)
}

fun tilesFor(
    date: LocalDate,
    blocks: List<Block>,
    done: Set<String>,
    prayed: Map<PrayerSlot, Boolean>,
    prayerSlots: Int,
    limits: List<Pair<LocalDate, TimeLimitRecord>>,
    reading: List<ReadingEntry>,
): Tiles {
    val focus = blocks.filter { it.kind == BlockKind.STUDY || it.kind == BlockKind.WORK }
    return Tiles(
        prayersMarked = prayed.size,
        prayerSlots = prayerSlots,
        focusDoneMin = focus.filter { it.id in done }.sumOf { it.durationMinutes },
        focusPlannedMin = focus.sumOf { it.durationMinutes },
        gamingUsedMin = limits.filter { it.first == date }.sumOf { it.second.usedMinutes },
        gamingAllowanceMin = blocks.sumOf { it.timeLimitMinutes ?: 0 },
        readingPagesToday = reading.filter { it.date == date }.sumOf { it.pages },
    )
}

sealed interface UpNext {
    data class Items(val items: List<TimelineItem>) : UpNext
    data class DayDone(val tomorrowFajr: ZonedDateTime) : UpNext
}

/** The next [count] things still ahead (or under way), in time order; [UpNext.DayDone] when nothing is left today. */
fun upNext(
    items: List<TimelineItem>,
    done: Set<String>,
    prayed: Map<PrayerSlot, Boolean>,
    now: ZonedDateTime,
    tomorrowFajr: ZonedDateTime,
    count: Int = 3,
): UpNext {
    val ahead = items.sortedBy { it.start }.filter {
        when (it) {
            is TimelineItem.Planned -> it.block.id !in done && it.end.isAfter(now)
            is TimelineItem.Prayer -> it.slot.slot !in prayed && it.slot.end.isAfter(now)
        }
    }.take(count)
    return if (ahead.isEmpty()) UpNext.DayDone(tomorrowFajr) else UpNext.Items(ahead)
}
