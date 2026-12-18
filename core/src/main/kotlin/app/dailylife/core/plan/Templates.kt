package app.dailylife.core.plan

import app.dailylife.core.prayer.PrayerSlot
import java.time.DayOfWeek
import java.time.LocalTime

object Templates {
    private fun block(
        template: DayTemplate,
        kind: BlockKind,
        anchor: Anchor,
        duration: Int,
        limit: Int? = null,
    ) = Block(
        id = "${template.name.lowercase()}-${kind.name.lowercase()}",
        kind = kind,
        anchor = anchor,
        durationMinutes = duration,
        timeLimitMinutes = limit,
    )

    private fun at(h: Int, m: Int) = Anchor.Clock(LocalTime.of(h, m))
    private fun after(slot: PrayerSlot, minutes: Int) = Anchor.AfterPrayer(slot, minutes)

    private val student = DayTemplate.STUDENT.let { t ->
        listOf(
            block(t, BlockKind.RUN, at(7, 0), 30),
            block(t, BlockKind.SHOWER, at(7, 30), 15),
            block(t, BlockKind.STUDY, at(8, 0), 180),
            block(t, BlockKind.READING, after(PrayerSlot.DHUHR_ASR, 30), 30),
            block(t, BlockKind.GAMING, at(15, 0), 120, limit = 120),
            block(t, BlockKind.COOKING, after(PrayerSlot.MAGHRIB_ISHA, 30), 45),
            block(t, BlockKind.FRIENDS, at(21, 0), 90),
            block(t, BlockKind.NIGHT_READING, at(22, 30), 30),
        )
    }

    private val worker = DayTemplate.WORKER.let { t ->
        listOf(
            block(t, BlockKind.RUN, at(6, 30), 30),
            block(t, BlockKind.SHOWER, at(7, 0), 15),
            block(t, BlockKind.WORK, at(8, 30), 480),
            block(t, BlockKind.READING, after(PrayerSlot.MAGHRIB_ISHA, 20), 30),
            block(t, BlockKind.FREE_TIME, at(20, 0), 60, limit = 60),
            block(t, BlockKind.NIGHT_READING, at(22, 30), 30),
        )
    }

    private val weekend = DayTemplate.WEEKEND.let { t ->
        listOf(
            block(t, BlockKind.RUN, at(8, 0), 45),
            block(t, BlockKind.SHOWER, at(8, 45), 15),
            block(t, BlockKind.CLEANING, at(9, 30), 60),
            block(t, BlockKind.READING, after(PrayerSlot.DHUHR_ASR, 30), 45),
            block(t, BlockKind.GAMING, at(15, 0), 120, limit = 120),
            block(t, BlockKind.CENTRE, after(PrayerSlot.MAGHRIB_ISHA, 30), 90),
            block(t, BlockKind.FRIENDS, at(21, 0), 90),
            block(t, BlockKind.NIGHT_READING, at(22, 30), 30),
        )
    }

    fun blocks(t: DayTemplate): List<Block> = when (t) {
        DayTemplate.STUDENT -> student
        DayTemplate.WORKER -> worker
        DayTemplate.WEEKEND -> weekend
        DayTemplate.EMPTY -> emptyList()
    }

    fun weekAssignment(chosen: DayTemplate): Map<DayOfWeek, DayTemplate> =
        DayOfWeek.values().associateWith { day ->
            val weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
            if (weekend && (chosen == DayTemplate.STUDENT || chosen == DayTemplate.WORKER)) {
                DayTemplate.WEEKEND
            } else {
                chosen
            }
        }
}
