package app.dailylife.core.learn

import app.dailylife.core.plan.PathPick
import java.time.LocalDate
import java.util.Random

object LearnRules {
    const val REVIEW_LIMIT = 5

    private val sortOrder = compareBy<LearnPath>({ it.topic?.ordinal ?: Int.MAX_VALUE }, { it.id })

    fun sortPaths(paths: List<LearnPath>): List<LearnPath> = paths.sortedWith(sortOrder)

    fun statuses(path: LearnPath, progress: Map<String, LessonProgress>, today: LocalDate): List<LessonStatus> {
        var openFound = false
        return path.lessons.mapIndexed { i, lesson ->
            when {
                progress.containsKey(lesson.id) -> LessonStatus.DONE
                openFound -> LessonStatus.LOCKED
                else -> {
                    openFound = true
                    val before = if (i == 0) null else progress[path.lessons[i - 1].id]
                    if (i == 0 || (before != null && before.firstDone < today)) LessonStatus.OPEN else LessonStatus.WAITING
                }
            }
        }
    }

    fun doneCount(path: LearnPath, progress: Map<String, LessonProgress>): Int =
        path.lessons.count { progress.containsKey(it.id) }

    fun isFinished(path: LearnPath, progress: Map<String, LessonProgress>): Boolean =
        path.lessons.all { progress.containsKey(it.id) }

    /**
     * Today's lesson. A path picked in "Make it mine" comes first until its first lesson is done, unless another path
     * was read on a later day than the pick: what the person does wins over what they once chose.
     */
    fun todayPick(
        paths: List<LearnPath>,
        progress: Map<String, Map<String, LessonProgress>>,
        today: LocalDate,
        picked: PathPick? = null,
    ): TodayPick {
        val sorted = sortPaths(paths)
        fun of(p: LearnPath) = progress[p.id].orEmpty()
        fun done(p: LearnPath) = p.lessons.mapNotNull { of(p)[it.id] }

        if (sorted.all { isFinished(it, of(it)) }) return TodayPick.AllDone

        fun openPick(p: LearnPath): TodayPick.Open? {
            val index = statuses(p, of(p), today).indexOf(LessonStatus.OPEN)
            return if (index < 0) null else TodayPick.Open(p, p.lessons[index], index)
        }

        val chosen = picked?.let { pick -> sorted.firstOrNull { it.id == pick.pathId } }
        if (chosen != null && done(chosen).isEmpty() && sorted.flatMap { done(it) }.none { it.lastDone > picked.since }) {
            openPick(chosen)?.let { return it }
        }
        val started = sorted.filter { done(it).isNotEmpty() && !isFinished(it, of(it)) }
        if (started.isNotEmpty()) {
            // sortedByDescending is stable, so a tie keeps sort order.
            val best = started.sortedByDescending { p -> done(p).maxOf { it.lastDone } }.first()
            openPick(best)?.let { return it }
            started.filter { it !== best }
                .sortedBy { p -> done(p).minOf { it.firstDone } }
                .firstNotNullOfOrNull { openPick(it) }
                ?.let { return it }
            return TodayPick.DoneForToday
        }
        val first = sorted.firstOrNull { !isFinished(it, of(it)) } ?: return TodayPick.AllDone
        return openPick(first) ?: TodayPick.DoneForToday
    }

    fun newReviews(pathId: String, lessonId: String, wrongQuestionIds: List<String>, today: LocalDate): List<ReviewItem> =
        wrongQuestionIds.map { ReviewItem(it, pathId, lessonId, today.plusDays(1), 1) }

    fun afterReview(item: ReviewItem, right: Boolean, today: LocalDate): ReviewItem? = when {
        !right -> item.copy(due = today.plusDays(1), step = 1)
        item.step <= 1 -> item.copy(due = today.plusDays(3), step = 2)
        item.step == 2 -> item.copy(due = today.plusDays(7), step = 3)
        else -> null
    }

    fun due(items: List<ReviewItem>, today: LocalDate, limit: Int = REVIEW_LIMIT): List<ReviewItem> =
        items.filter { it.due <= today }
            .sortedWith(compareBy({ it.due }, { it.questionId }))
            .take(limit)

    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minusDays(1)
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun optionOrder(lessonId: String, questionId: String, date: LocalDate, count: Int): List<Int> {
        val order = (0 until count).toMutableList()
        order.shuffle(Random("$lessonId|$questionId|$date".hashCode().toLong()))
        return order
    }
}
