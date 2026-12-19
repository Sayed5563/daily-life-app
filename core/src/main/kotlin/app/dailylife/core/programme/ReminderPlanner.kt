package app.dailylife.core.programme

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** One active run as the planner sees it; [time] is null when the run has no reminder. */
data class ReminderInput(val runId: String, val start: LocalDate, val days: Int, val time: LocalTime?, val todayDone: Boolean)

/** Chooses the next daily reminder for each active run. */
object ReminderPlanner {
    const val FIRST_CODE = 201
    const val MAX_RUNS = ProgrammeRules.MAX_ACTIVE

    data class Planned(val runId: String, val requestCode: Int, val at: ZonedDateTime)

    /**
     * [runs] must be sorted by creation time; the first three get codes 201 to 203 by position. A run with no time
     * is skipped (its code stays free). The reminder is the next occurrence of the time that falls in one of the
     * run's programme days; a day already done gets none.
     */
    fun plan(runs: List<ReminderInput>, now: ZonedDateTime): List<Planned> {
        val today = ProgrammeRules.programmeDate(now)
        return runs.take(MAX_RUNS).mapIndexedNotNull { index, run ->
            val time = run.time ?: return@mapIndexedNotNull null
            // A time before the 04:00 cutoff belongs to the programme day that began the evening before.
            val nextCalendarDay = if (time.hour < ProgrammeRules.DAY_CUTOFF_HOUR) 1L else 0L
            (1..run.days).asSequence()
                .map { run.start.plusDays((it - 1).toLong()) }
                .filter { !(it == today && run.todayDone) }
                .map { it.plusDays(nextCalendarDay).atTime(time).atZone(now.zone) }
                .firstOrNull { it.isAfter(now) }
                ?.let { Planned(run.runId, FIRST_CODE + index, it) }
        }
    }
}
