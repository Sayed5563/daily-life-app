package app.dailylife.core.stats

import app.dailylife.core.meals.MealBook
import app.dailylife.core.run.RunRecord
import app.dailylife.core.wake.WakeEntry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * One week in numbers, from its Monday to [last]. [mealsOf]: how many meals the plan had, 0 without one. [upAt]: the average time the
 * first alarm of a morning was stopped; null when none was.
 */
data class WeekNumbers(
    val prayers: Int, val prayersOf: Int, val runs: Int, val km: Double, val runMinutes: Int, val meals: Int, val mealsOf: Int,
    val mornings: Int, val upAt: LocalTime?, val snoozes: Int, val last: LocalDate,
) {
    val isEmpty: Boolean get() = prayers == 0 && runs == 0 && meals == 0 && mornings == 0
}

/** A week beside the one before it, both over the same days, so a week that is still going on is compared fairly. */
data class WeekReview(val monday: LocalDate, val now: WeekNumbers, val before: WeekNumbers?) {
    companion object {
        fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        fun of(monday: LocalDate, today: LocalDate, prayers: List<PrayerMark>, runs: List<RunRecord>, meals: MealBook, wake: List<WakeEntry>, zone: ZoneId): WeekReview {
            fun week(start: LocalDate, last: LocalDate): WeekNumbers {
                fun has(d: LocalDate) = d >= start && d <= last
                val days = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= last }.toList()
                val ran = runs.filter { it.isRun && has(it.day) }
                // Days before the first one with a tick had no plan to follow yet.
                val planned = meals.firstDay?.let { first -> days.filter { it >= first } }.orEmpty()
                val rang = wake.filter { !it.timer && !it.outcome.skipped && has(it.at.atZone(zone).toLocalDate()) }
                val ups = rang.filter { it.outcome.answered }.map { (it.end ?: it.at).atZone(zone) }.filter { it.hour in 3..11 }
                    .groupBy { it.toLocalDate() }.map { (_, all) -> all.min().toLocalTime().toSecondOfDay() }
                return WeekNumbers(
                    prayers.count { it.onTime && has(it.date) }, days.size * 3, ran.size, ran.sumOf { it.km ?: 0.0 }, ran.sumOf { it.runSeconds } / 60,
                    planned.sumOf { meals.eaten(it) }, planned.sumOf { meals.planFor(it)?.plan?.meals?.size ?: 0 },
                    ups.size, ups.takeIf { it.isNotEmpty() }?.average()?.let { LocalTime.ofSecondOfDay(it.toLong()).withSecond(0) }, rang.sumOf { it.snoozes }, last,
                )
            }
            val last = minOf(today, monday.plusDays(6))
            return WeekReview(monday, week(monday, last), week(monday.minusWeeks(1), last.minusWeeks(1)).takeUnless { it.isEmpty })
        }
    }
}
