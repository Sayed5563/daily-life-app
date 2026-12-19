package app.dailylife.core.programme

import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class StartCheck { OK, LIMIT_REACHED, ALREADY_ACTIVE }

object ProgrammeRules {
    /** A programme day runs from 04:00 to 03:59 the next morning, local time. */
    const val DAY_CUTOFF_HOUR = 4
    const val MAX_ACTIVE = 3
    private const val EVENING_HOUR = 18

    fun programmeDate(now: ZonedDateTime): LocalDate = now.toLocalDateTime().minusHours(DAY_CUTOFF_HOUR.toLong()).toLocalDate()

    /** 1-based; zero or negative before the start date. */
    fun dayNumber(start: LocalDate, today: LocalDate): Int =
        (ChronoUnit.DAYS.between(start, today) + 1).toInt()

    /** ceil(0.8 x days) using integer maths. */
    fun badgeNeeded(days: Int): Int = (days * 4 + 4) / 5

    data class Progress(
        val day: Int,
        val days: Int,
        val done: Int,
        val missed: Int,
        val todayDone: Boolean,
        val notStarted: Boolean,
        val over: Boolean,
        val earned: Boolean,
    )

    fun progress(days: Int, start: LocalDate, doneDays: Set<Int>, today: LocalDate): Progress {
        val raw = dayNumber(start, today)
        val notStarted = raw <= 0
        val day = if (notStarted) 0 else raw
        val over = day > days
        val done = doneDays.count { it in 1..days }
        val missed = if (notStarted) 0 else (1 until minOf(day, days + 1)).count { it !in doneDays }
        return Progress(
            day = day,
            days = days,
            done = done,
            missed = missed,
            todayDone = !notStarted && !over && day in doneDays,
            notStarted = notStarted,
            over = over,
            earned = over && done >= badgeNeeded(days),
        )
    }

    fun canStart(programmeId: String, activeIds: List<String>): StartCheck = when {
        programmeId in activeIds -> StartCheck.ALREADY_ACTIVE
        activeIds.size >= MAX_ACTIVE -> StartCheck.LIMIT_REACHED
        else -> StartCheck.OK
    }

    fun defaultStartsToday(now: ZonedDateTime, nightly: Boolean): Boolean =
        nightly || now.hour < EVENING_HOUR

    /** Task, why and tip for [day] (1-based, clamped to the programme); level overrides win. */
    fun task(p: Programme, level: Level, day: Int): Triple<Text, Text, Text> {
        val index = day.coerceIn(1, p.days).coerceAtMost(p.dayList.size) - 1
        val d = p.dayList[index]
        val o = d.levels[level]
        val target = p.levels[level]?.target
        fun fill(t: Text) = if (target == null) t else Text(
            t.en.replace("{target}", target.en),
            t.ar.replace("{target}", target.ar),
        )
        return Triple(fill(o?.task ?: d.task), fill(o?.why ?: d.why), fill(o?.tip ?: d.tip))
    }

    fun nextLevel(level: Level): Level? = when (level) {
        Level.EASY -> Level.MEDIUM
        Level.MEDIUM -> Level.HARD
        Level.HARD -> null
    }
}
