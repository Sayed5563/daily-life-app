package app.dailylife.core.stats

import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.prayer.PrayerSlot
import java.time.Instant
import java.time.LocalDate

data class PrayerMark(val date: LocalDate, val slot: PrayerSlot, val onTime: Boolean)

data class ReadingEntry(val date: LocalDate, val bookId: String, val pages: Int, val minutes: Int)

data class ChallengeEntry(
    val date: LocalDate,
    val ideaId: String?,
    val skillStepId: String?,
    val text: String,
    val done: Boolean,
    val note: String = "",
)

data class PracticeEntry(
    val date: LocalDate,
    val skillId: String,
    val stepId: String?,
    val minutes: Int,
    val note: String = "",
)

data class LockOffEvent(val at: Instant)

data class Logs(
    val prayers: List<PrayerMark>,
    val limits: List<Pair<LocalDate, TimeLimitRecord>>,
    val reading: List<ReadingEntry>,
    val challenges: List<ChallengeEntry>,
    val practice: List<PracticeEntry>,
    val lockOff: List<LockOffEvent>,
)
