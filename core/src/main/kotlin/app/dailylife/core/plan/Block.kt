package app.dailylife.core.plan

import app.dailylife.core.prayer.PrayerSlot
import java.time.LocalTime

enum class BlockKind {
    RUN, SHOWER, STUDY, WORK, CLEANING, READING, GAMING, FREE_TIME, COOKING, CENTRE, FRIENDS, NIGHT_READING, CUSTOM,
}

sealed interface Anchor {
    data class Clock(val time: LocalTime) : Anchor
    data class AfterPrayer(val slot: PrayerSlot, val minutes: Int) : Anchor
}

data class Block(
    val id: String,
    val kind: BlockKind,
    val customTitle: String? = null,
    val anchor: Anchor,
    val durationMinutes: Int,
    val timeLimitMinutes: Int? = null,
)

enum class DayTemplate { STUDENT, WORKER, WEEKEND, EMPTY }
