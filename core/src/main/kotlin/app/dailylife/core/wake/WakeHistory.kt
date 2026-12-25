package app.dailylife.core.wake

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class WakeOutcome {
    STOPPED, SOLVED, GAVE_UP, MISSED, SKIPPED_QUIET, SKIPPED_PROFILE;

    val skipped: Boolean get() = this == SKIPPED_QUIET || this == SKIPPED_PROFILE
    val answered: Boolean get() = this == STOPPED || this == SOLVED
}

/** One alarm that rang, was missed or was skipped. [at]: the time it was set for. */
data class WakeEntry(
    val at: Instant,
    val name: String,
    val category: WakeCategory,
    val outcome: WakeOutcome,
    val snoozes: Int = 0,
    val task: Boolean = false,
    val wrong: Int = 0,
    val timer: Boolean = false,
    val end: Instant? = null,
)

/** The day has started: an alarm of this morning (from three o'clock) was stopped, and it is not noon yet. The timer is no alarm. */
fun startOfDay(history: List<WakeEntry>, now: Instant, zone: ZoneId): Boolean {
    val here = now.atZone(zone)
    return here.hour < 12 && history.any { e ->
        val at = e.at.atZone(zone)
        !e.timer && e.outcome.answered && e.at <= now && at.toLocalDate() == here.toLocalDate() && at.hour >= 3
    }
}

data class WakeStats(
    val streak: Int,
    val snoozesToday: Int,
    val averageSnoozes: Double,
    val mostUsed: String?,
    /** Percent of alarms with a task that were stopped by solving it; null without any. */
    val tasksSolved: Int?,
    val rings: Int,
    /** Percent that were answered at all. */
    val answered: Int?,
) {
    companion object {
        /** Everything comes from what really happened; the timer and skipped alarms do not count as rings. */
        fun of(all: List<WakeEntry>, now: Instant, zone: ZoneId): WakeStats {
            val real = all.filter { !it.timer && !it.outcome.skipped }
            fun day(e: WakeEntry): LocalDate = e.at.atZone(zone).toLocalDate()
            val today = now.atZone(zone).toLocalDate()
            val good = real.filter { it.outcome.answered }.map(::day).toSet()
            var streak = 0
            var d = if (today in good) today else today.minusDays(1)
            while (d in good) { streak++; d = d.minusDays(1) }
            val tasks = real.filter { it.task && it.outcome != WakeOutcome.MISSED }
            return WakeStats(
                streak, real.filter { day(it) == today }.sumOf { it.snoozes }, if (real.isEmpty()) 0.0 else real.sumOf { it.snoozes } / real.size.toDouble(),
                real.map { it.name }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
                percent(tasks.count { it.outcome == WakeOutcome.SOLVED }, tasks.size), real.size, percent(real.count { it.outcome.answered }, real.size),
            )
        }

        private fun percent(part: Int, of: Int) = if (of == 0) null else Math.round(part * 100f / of)
    }
}

/** How long the QR task is alone; then another task is offered, so there is always a way to stop the alarm. */
val QR_ALONE: Duration = Duration.ofMinutes(1)
