package app.dailylife.core.learn

import app.dailylife.core.programme.Text
import app.dailylife.core.plan.PathPick
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LearnRulesTest {
    private val today = LocalDate.of(2026, 12, 21)

    private fun t(s: String) = Text(s, s)

    private fun lesson(id: String) = Lesson(
        id = id, minutes = 4, title = t(id), summary = t(id),
        cards = listOf(LearnCard(null, listOf(t("p")), emptyList(), null)),
        quiz = listOf(Question("$id-q1", t("q"), listOf(t("a"), t("b"), t("c")), 0, t("why"))),
    )

    private fun path(
        id: String = "p",
        topic: LearnTopic? = LearnTopic.MONEY,
        ids: List<String> = (1..10).map { "l$it" },
    ) = LearnPath(id, 1, topic, null, null, t(id), t(id), ids.map(::lesson))

    private fun prog(id: String, first: LocalDate, last: LocalDate = first) = LessonProgress(id, first, 2, last)

    private fun progress(vararg p: LessonProgress) = p.associateBy { it.lessonId }

    @Test
    fun firstLessonOpenOthersLocked() {
        val expected = listOf(LessonStatus.OPEN) + List(9) { LessonStatus.LOCKED }
        assertEquals(expected, LearnRules.statuses(path(), emptyMap(), today))
    }

    @Test
    fun nextLessonWaitsUntilTomorrow() {
        val p = path()
        val doneToday = LearnRules.statuses(p, progress(prog("l1", today)), today)
        assertEquals(listOf(LessonStatus.DONE, LessonStatus.WAITING) + List(8) { LessonStatus.LOCKED }, doneToday)
        val tomorrow = LearnRules.statuses(p, progress(prog("l1", today)), today.plusDays(1))
        assertEquals(listOf(LessonStatus.DONE, LessonStatus.OPEN) + List(8) { LessonStatus.LOCKED }, tomorrow)
    }

    @Test
    fun clockBackKeepsLocked() {
        val s = LearnRules.statuses(path(), progress(prog("l1", today.plusDays(2))), today)
        assertEquals(LessonStatus.WAITING, s[1])
    }

    @Test
    fun contentChangeKeepsProgressSane() {
        val long = today.minusDays(30)
        val nine = (1..9).map { prog("l$it", long) } + prog("old-lesson", long)
        val p = path()
        val m = progress(*nine.toTypedArray())
        assertEquals(9, LearnRules.doneCount(p, m))
        assertFalse(LearnRules.isFinished(p, m))
        assertEquals(LessonStatus.OPEN, LearnRules.statuses(p, m, today)[9])

        val ids = listOf("l1", "l2", "l3", "l4", "l4b", "l5", "l6", "l7", "l8", "l9", "l10")
        val inserted = path(ids = ids)
        val all = progress(*(1..10).map { prog("l$it", long) }.toTypedArray())
        val s = LearnRules.statuses(inserted, all, today)
        assertEquals(LessonStatus.OPEN, s[4])
        assertEquals(10, s.count { it == LessonStatus.DONE })
        assertFalse(LearnRules.isFinished(inserted, all))
    }

    private fun doneUpTo(n: Int, first: LocalDate, last: LocalDate = first) =
        progress(*(1..n).map { prog("l$it", first, last) }.toTypedArray())

    @Test
    fun todayPickPrefersMostRecent() {
        val a = path("a", LearnTopic.MONEY)
        val b = path("b", LearnTopic.BODY)
        val old = today.minusDays(5)
        val recent = today.minusDays(2)
        val pick = LearnRules.todayPick(
            listOf(a, b),
            mapOf("a" to doneUpTo(2, old), "b" to doneUpTo(2, recent)),
            today,
        )
        pick as TodayPick.Open
        assertEquals("b", pick.path.id)
        assertEquals("l3", pick.lesson.id)
        assertEquals(2, pick.index)
    }

    @Test
    fun todayPickFallsBackToOldestStarted() {
        val a = path("a", LearnTopic.MONEY)
        val b = path("b", LearnTopic.BODY)
        val c = path("c", LearnTopic.HOW)
        // b is most recent but waiting (done today); a and c are open, c started earlier.
        val pick = LearnRules.todayPick(
            listOf(a, b, c),
            mapOf(
                "a" to doneUpTo(1, today.minusDays(3)),
                "b" to doneUpTo(1, today),
                "c" to doneUpTo(1, today.minusDays(9), today.minusDays(9)),
            ),
            today,
        )
        pick as TodayPick.Open
        assertEquals("c", pick.path.id)
        assertEquals(1, pick.index)
    }

    @Test
    fun todayPickDoneForToday() {
        val a = path("a", LearnTopic.MONEY)
        val b = path("b", LearnTopic.BODY)
        val pick = LearnRules.todayPick(
            listOf(a, b),
            mapOf("a" to doneUpTo(1, today)),
            today,
        )
        assertEquals(TodayPick.DoneForToday, pick)
    }

    @Test
    fun todayPickNothingStartedGivesFirstPathInTopicOrder() {
        val unknown = path("aaa", null)
        val body = path("bbb", LearnTopic.BODY)
        val money = path("zzz", LearnTopic.MONEY)
        val pick = LearnRules.todayPick(listOf(unknown, body, money), emptyMap(), today)
        pick as TodayPick.Open
        assertEquals("zzz", pick.path.id)
        assertEquals("l1", pick.lesson.id)
        assertEquals(0, pick.index)
    }

    @Test
    fun todayPickAllDone() {
        val a = path("a", LearnTopic.MONEY)
        val pick = LearnRules.todayPick(listOf(a), mapOf("a" to doneUpTo(10, today.minusDays(20))), today)
        assertEquals(TodayPick.AllDone, pick)
    }

    @Test
    fun reviewSteps() {
        val first = LearnRules.newReviews("p", "l1", listOf("q1"), today).single()
        assertEquals(ReviewItem("q1", "p", "l1", today.plusDays(1), 1), first)
        val second = LearnRules.afterReview(first, true, today)!!
        assertEquals(2, second.step)
        assertEquals(today.plusDays(3), second.due)
        val third = LearnRules.afterReview(second, true, today)!!
        assertEquals(3, third.step)
        assertEquals(today.plusDays(7), third.due)
        assertNull(LearnRules.afterReview(third, true, today))
        val back = LearnRules.afterReview(third, false, today)!!
        assertEquals(1, back.step)
        assertEquals(today.plusDays(1), back.due)
    }

    @Test
    fun dueOldestFirstMaxFive() {
        val items = (1..7).map { ReviewItem("q$it", "p", "l1", today.minusDays(it.toLong()), 1) } +
            ReviewItem("future", "p", "l1", today.plusDays(1), 1)
        val due = LearnRules.due(items, today)
        assertEquals(5, due.size)
        assertEquals(listOf("q7", "q6", "q5", "q4", "q3"), due.map { it.questionId })
        assertTrue(due.none { it.questionId == "future" })
    }

    @Test
    fun streakCounts() {
        assertEquals(3, LearnRules.streak(setOf(today, today.minusDays(1), today.minusDays(2)), today))
        assertEquals(2, LearnRules.streak(setOf(today.minusDays(1), today.minusDays(2)), today))
        assertEquals(0, LearnRules.streak(setOf(today.minusDays(2)), today))
        assertEquals(0, LearnRules.streak(emptySet(), today))
    }

    @Test
    fun optionOrderStableAndPermutation() {
        val a = LearnRules.optionOrder("l1", "q1", today, 3)
        assertEquals(a, LearnRules.optionOrder("l1", "q1", today, 3))
        assertEquals(listOf(0, 1, 2), a.sorted())
        val orders = (0 until 20).map { LearnRules.optionOrder("l1", "q1", today.plusDays(it.toLong()), 3) }.toSet()
        assertTrue(orders.size >= 2)
    }

    @Test
    fun aPickedPathComesFirstUntilItIsStarted() {
        val a = path("a", ids = (1..3).map { "a$it" })
        val b = path("b", ids = (1..3).map { "b$it" })
        val readA = mapOf("a" to progress(prog("a1", today.minusDays(3))))
        fun pick(p: Map<String, Map<String, LessonProgress>>, since: LocalDate = today) =
            LearnRules.todayPick(listOf(a, b), p, today, PathPick("b", since))

        assertEquals("b1", (pick(emptyMap()) as TodayPick.Open).lesson.id)
        assertEquals("b1", (pick(readA) as TodayPick.Open).lesson.id)
        // Reading another path after the pick wins over the pick.
        assertEquals("a2", (pick(readA, since = today.minusDays(5)) as TodayPick.Open).lesson.id)
        // Once started it is a path like the others: its lesson done today does not open a second one of its own.
        assertEquals(TodayPick.DoneForToday, pick(mapOf("b" to progress(prog("b1", today)))))
    }

    @Test
    fun aPickedPathThatIsGoneIsIgnored() {
        val a = path("a", ids = (1..3).map { "a$it" })
        val pick = LearnRules.todayPick(listOf(a), emptyMap(), today, PathPick("gone", today))
        assertEquals("a1", (pick as TodayPick.Open).lesson.id)
    }
}
