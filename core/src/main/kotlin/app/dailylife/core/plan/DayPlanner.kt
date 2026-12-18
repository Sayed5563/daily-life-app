package app.dailylife.core.plan

import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.SlotTime
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface TimelineItem {
    val start: ZonedDateTime

    data class Prayer(val slot: SlotTime) : TimelineItem {
        override val start: ZonedDateTime get() = slot.start
    }

    data class Planned(
        val block: Block,
        override val start: ZonedDateTime,
        val end: ZonedDateTime,
        val afterDayEnd: Boolean,
    ) : TimelineItem
}

object DayPlanner {
    fun blocksFor(
        date: LocalDate,
        week: Map<DayOfWeek, DayTemplate>,
        templateBlocks: Map<DayTemplate, List<Block>>,
        overrides: Map<LocalDate, List<Block>>,
    ): List<Block> {
        overrides[date]?.let { return it }
        val template = week[date.dayOfWeek] ?: return emptyList()
        return templateBlocks[template].orEmpty()
    }

    fun timeline(
        blocks: List<Block>,
        prayers: PrayerDay,
        zone: ZoneId,
        bedtime: LocalTime,
    ): List<TimelineItem> {
        val prayerItems = prayers.slots.map { TimelineItem.Prayer(it) }
        val planned = blocks.map { block ->
            val start = when (val a = block.anchor) {
                is Anchor.Clock -> prayers.date.atTime(a.time).atZone(zone)
                is Anchor.AfterPrayer -> prayers[a.slot].start.plusMinutes(a.minutes.toLong())
            }
            val afterDayEnd = start.toLocalDate().isAfter(prayers.date) ||
                (start.toLocalDate() == prayers.date && start.toLocalTime() >= bedtime)
            TimelineItem.Planned(block, start, start.plusMinutes(block.durationMinutes.toLong()), afterDayEnd)
        }
        // sortedWith is stable: prayers come first in the input, so they win ties.
        return (prayerItems + planned).sortedWith(compareBy<TimelineItem> { it.start.toInstant() })
    }
}
