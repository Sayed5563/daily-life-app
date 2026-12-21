package app.dailylife.core.plan

import java.time.DayOfWeek
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MakeItMineTest {
    @Test
    fun atMostTwoGoalsInTapOrder() {
        var g = MakeItMine.toggle(emptyList(), Goal.GET_FIT)
        g = MakeItMine.toggle(g, Goal.LESS_PHONE)
        assertEquals(listOf(Goal.GET_FIT, Goal.LESS_PHONE), g)
        assertEquals(listOf(Goal.GET_FIT, Goal.FAMILY), MakeItMine.toggle(g, Goal.FAMILY))
        assertEquals(listOf(Goal.LESS_PHONE), MakeItMine.toggle(g, Goal.GET_FIT))
    }

    @Test
    fun oneGoalGivesBoth() =
        assertEquals(Suggestion("no-shorts-in-bed", "study-smarter"), MakeItMine.suggest(listOf(Goal.LESS_PHONE)))

    @Test
    fun firstGivesTheProgrammeSecondTheLessons() =
        assertEquals(Suggestion("get-fit", "money-basics"), MakeItMine.suggest(listOf(Goal.GET_FIT, Goal.SAVE_MONEY)))

    @Test
    fun aGoalWithoutAProgrammeStillGetsItsLessonsWhenTappedFirst() =
        assertEquals(Suggestion("get-fit", "money-basics"), MakeItMine.suggest(listOf(Goal.SAVE_MONEY, Goal.GET_FIT)))

    @Test
    fun moneyAloneHasLessonsOnly() = assertEquals(Suggestion(null, "money-basics"), MakeItMine.suggest(listOf(Goal.SAVE_MONEY)))

    @Test
    fun noGoalsSuggestNothing() = assertEquals(Suggestion(null, null), MakeItMine.suggest(emptyList()))

    @Test
    fun whatIsAlreadyGoingOrFinishedIsPassedOver() {
        val goals = listOf(Goal.LESS_PHONE, Goal.FAMILY)
        assertEquals("call-family", MakeItMine.suggest(goals, skipProgrammes = setOf("no-shorts-in-bed")).programmeId)
        assertEquals("study-smarter", MakeItMine.suggest(goals, skipPaths = setOf("life-skills")).pathId)
        assertNull(MakeItMine.suggest(listOf(Goal.FAMILY), setOf("call-family"), setOf("life-skills")).programmeId)
    }

    @Test
    fun busyDaysGetTheChosenDayAndTheRestAreFree() {
        val w = MakeItMine.week(DayTemplate.STUDENT, setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY))
        assertEquals(DayTemplate.STUDENT, w[DayOfWeek.SUNDAY])
        assertEquals(DayTemplate.WEEKEND, w[DayOfWeek.TUESDAY])
        assertEquals(setOf(DayTemplate.EMPTY), MakeItMine.week(DayTemplate.EMPTY, setOf(DayOfWeek.MONDAY)).values.toSet())
    }

    @Test
    fun theUsualWeekIsTheSameAsBefore() =
        assertEquals(Templates.weekAssignment(DayTemplate.WORKER), MakeItMine.week(DayTemplate.WORKER, MakeItMine.WORK_WEEK))

    @Test
    fun savedWeekGivesItsAnswersBack() {
        DayTemplate.entries.forEach { t ->
            val (chosen, busy) = MakeItMine.answersFor(MakeItMine.week(t, MakeItMine.WORK_WEEK))
            assertEquals(t to MakeItMine.WORK_WEEK, chosen to busy)
        }
    }
}
