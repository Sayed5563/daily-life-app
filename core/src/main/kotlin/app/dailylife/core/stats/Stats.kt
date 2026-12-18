package app.dailylife.core.stats

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class Habit { PRAYERS, READING, CHALLENGE, SKILLS }

data class WeekStats(
    val prayersOnTime: Int,
    val prayersTotal: Int,
    val limitPlannedMinutes: Int,
    val limitUsedMinutes: Int,
    val overtimeMinutes: Int,
    val pages: Int,
    val challengesDone: Int,
    val practiceMinutes: Int,
    val lockOffCount: Int,
)

object Stats {
    private const val PRAYERS_PER_WEEK = 21

    fun week(start: LocalDate, logs: Logs, zone: ZoneId): WeekStats {
        val end = start.plusDays(6)
        fun inWeek(d: LocalDate) = d >= start && d <= end
        val from = start.atStartOfDay(zone).toInstant()
        val to = start.plusDays(7).atStartOfDay(zone).toInstant()
        val limits = logs.limits.filter { inWeek(it.first) }.map { it.second }
        return WeekStats(
            prayersOnTime = logs.prayers.count { inWeek(it.date) && it.onTime },
            prayersTotal = PRAYERS_PER_WEEK,
            limitPlannedMinutes = limits.sumOf { it.plannedMinutes },
            limitUsedMinutes = limits.sumOf { it.usedMinutes },
            overtimeMinutes = limits.sumOf { it.overtimeMinutes },
            pages = logs.reading.filter { inWeek(it.date) }.sumOf { it.pages },
            challengesDone = logs.challenges.count { inWeek(it.date) && it.done },
            practiceMinutes = logs.practice.filter { inWeek(it.date) }.sumOf { it.minutes },
            lockOffCount = logs.lockOff.count { it.at >= from && it.at < to },
        )
    }

    fun heatLevel(habit: Habit, date: LocalDate, logs: Logs): Int = when (habit) {
        Habit.PRAYERS -> minOf(3, logs.prayers.count { it.date == date && it.onTime })
        Habit.READING -> bucket(logs.reading.filter { it.date == date }.sumOf { it.pages }, 10, 25)
        Habit.CHALLENGE -> if (logs.challenges.any { it.date == date && it.done }) 3 else 0
        Habit.SKILLS -> bucket(logs.practice.filter { it.date == date }.sumOf { it.minutes }, 15, 30)
    }

    /** 0 for none, 1 below [mid], 2 below [high], otherwise 3. */
    private fun bucket(total: Int, mid: Int, high: Int): Int = when {
        total <= 0 -> 0
        total < mid -> 1
        total < high -> 2
        else -> 3
    }

    fun month(habit: Habit, month: YearMonth, logs: Logs): Map<LocalDate, Int> {
        val result = LinkedHashMap<LocalDate, Int>()
        for (day in 1..month.lengthOfMonth()) {
            val date = month.atDay(day)
            result[date] = heatLevel(habit, date, logs)
        }
        return result
    }

    fun streak(habit: Habit, today: LocalDate, logs: Logs): Int {
        fun counts(date: LocalDate): Boolean {
            val level = heatLevel(habit, date, logs)
            return if (habit == Habit.PRAYERS) level == 3 else level > 0
        }
        var day = if (counts(today)) today else today.minusDays(1)
        var n = 0
        while (counts(day)) {
            n++
            day = day.minusDays(1)
        }
        return n
    }
}
