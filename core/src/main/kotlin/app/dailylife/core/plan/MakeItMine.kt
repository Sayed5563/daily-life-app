package app.dailylife.core.plan

import java.time.DayOfWeek
import java.time.LocalDate

/** What a person wants from the app. Each goal names the content that fits it; [programmeId] is null when there is none yet. */
enum class Goal(val programmeId: String?, val pathId: String) {
    LESS_PHONE("no-shorts-in-bed", "study-smarter"),
    BETTER_SLEEP("water-and-sleep", "body-and-health"),
    GET_FIT("get-fit", "body-and-health"),
    READ_MORE("read-daily", "history-and-world"),
    STUDY_BETTER("type-faster", "study-smarter"),
    LEARN_NEW("read-daily", "how-things-work"),
    SAVE_MONEY(null, "money-basics"),
    FAMILY("call-family", "life-skills"),
}

/** The learning path picked in "Make it mine", and the day it was picked. */
data class PathPick(val pathId: String, val since: LocalDate)

data class Suggestion(val programmeId: String?, val pathId: String?)

object MakeItMine {
    const val MAX_GOALS = 2

    /** Taps a goal on or off. With [MAX_GOALS] already chosen, a new one takes the place of the last. */
    fun toggle(goals: List<Goal>, g: Goal): List<Goal> = if (g in goals) goals - g else goals.take(MAX_GOALS - 1) + g

    /**
     * One programme and one path for [goals], in the order they were tapped. The first goal that has a programme gives
     * it; the other goal gives the lessons, so both goals show up in the plan. Ids in the skip sets (already going,
     * already finished) are passed over.
     */
    fun suggest(goals: List<Goal>, skipProgrammes: Set<String> = emptySet(), skipPaths: Set<String> = emptySet()): Suggestion {
        val programmeGoal = goals.firstOrNull { it.programmeId != null && it.programmeId !in skipProgrammes }
        val path = (goals.filter { it != programmeGoal } + listOfNotNull(programmeGoal)).map { it.pathId }.firstOrNull { it !in skipPaths }
        return Suggestion(programmeGoal?.programmeId, path)
    }

    /** Busy days get [chosen] and the rest the free day; a week of free or empty days is the same every day. */
    fun week(chosen: DayTemplate, busy: Set<DayOfWeek>): Map<DayOfWeek, DayTemplate> = DayOfWeek.entries.associateWith { day ->
        if (hasBusyDays(chosen) && day !in busy) DayTemplate.WEEKEND else chosen
    }

    fun hasBusyDays(t: DayTemplate): Boolean = t == DayTemplate.STUDENT || t == DayTemplate.WORKER

    /** The answers that best describe a saved [week], to show as already chosen. */
    fun answersFor(week: Map<DayOfWeek, DayTemplate>): Pair<DayTemplate, Set<DayOfWeek>> {
        val busy = week.values.filter(::hasBusyDays)
        val chosen = busy.maxByOrNull { t -> busy.count { it == t } }
            ?: if (week.isNotEmpty() && week.values.all { it == DayTemplate.EMPTY }) DayTemplate.EMPTY else DayTemplate.WEEKEND
        val days = week.filterValues(::hasBusyDays).keys
        return chosen to days.ifEmpty { WORK_WEEK }
    }

    val WORK_WEEK: Set<DayOfWeek> = DayOfWeek.entries.take(5).toSet()
}
