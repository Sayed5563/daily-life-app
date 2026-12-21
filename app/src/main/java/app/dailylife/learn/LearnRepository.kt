package app.dailylife.learn

import androidx.room.withTransaction
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LearnRules
import app.dailylife.core.learn.LessonProgress
import app.dailylife.core.learn.ReviewItem
import app.dailylife.data.AppDatabase
import app.dailylife.data.LearnDayEntity
import app.dailylife.data.LearnLessonEntity
import app.dailylife.data.LearnPathDoneEntity
import app.dailylife.data.LearnReviewEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Learn progress, reviews, the streak days and path badges. Every write is one transaction. */
class LearnRepository(private val db: AppDatabase) {
    private val dao = db.learnDao()

    /** pathId -> lessonId -> progress. */
    val progress: Flow<Map<String, Map<String, LessonProgress>>> = dao.lessons().map { rows ->
        rows.groupBy { it.pathId }.mapValues { (_, list) ->
            list.associate {
                it.lessonId to LessonProgress(
                    it.lessonId,
                    LocalDate.ofEpochDay(it.firstDoneDate),
                    it.bestScore,
                    LocalDate.ofEpochDay(it.lastDoneDate),
                )
            }
        }
    }

    val reviews: Flow<List<ReviewItem>> = dao.reviews().map { rows ->
        rows.map { ReviewItem(it.questionId, it.pathId, it.lessonId, LocalDate.ofEpochDay(it.dueDate), it.step) }
    }

    val days: Flow<Set<LocalDate>> = dao.days().map { rows -> rows.map { LocalDate.ofEpochDay(it) }.toSet() }

    val pathsDone: Flow<Map<String, LocalDate>> =
        dao.pathsDone().map { rows -> rows.associate { it.pathId to LocalDate.ofEpochDay(it.date) } }

    /**
     * Best score only rises and the first finish date is kept. Review items come only from the first finish,
     * so a repeat (back stack, double tap) adds none. The badge is recorded once, when every lesson is done.
     */
    suspend fun finishLesson(path: LearnPath, lessonId: String, score: Int, wrongIds: List<String>, date: LocalDate) {
        db.withTransaction {
            val existing = dao.lesson(path.id, lessonId)
            dao.upsertLesson(
                LearnLessonEntity(
                    pathId = path.id,
                    lessonId = lessonId,
                    firstDoneDate = existing?.firstDoneDate ?: date.toEpochDay(),
                    bestScore = maxOf(existing?.bestScore ?: 0, score),
                    lastDoneDate = date.toEpochDay(),
                ),
            )
            if (existing == null) {
                dao.insertReviews(
                    LearnRules.newReviews(path.id, lessonId, wrongIds, date).map {
                        LearnReviewEntity(it.questionId, it.pathId, it.lessonId, it.due.toEpochDay(), it.step)
                    },
                )
            }
            dao.insertDay(LearnDayEntity(date.toEpochDay()))
            val done = dao.doneLessonIds(path.id).toSet()
            if (path.lessons.all { it.id in done }) dao.insertPathDone(LearnPathDoneEntity(path.id, date.toEpochDay()))
        }
    }

    /** A wrong answer starts the item over; a right one moves it on, and after the last step it is deleted. */
    suspend fun answerReview(item: ReviewItem, right: Boolean, date: LocalDate) {
        db.withTransaction {
            val next = LearnRules.afterReview(item, right, date)
            if (next == null) {
                dao.deleteReview(item.questionId)
            } else {
                dao.upsertReview(LearnReviewEntity(next.questionId, next.pathId, next.lessonId, next.due.toEpochDay(), next.step))
            }
            dao.insertDay(LearnDayEntity(date.toEpochDay()))
        }
    }

    /** Drops review items whose question no longer exists in any of [paths]. */
    suspend fun dropMissing(paths: List<LearnPath>) {
        db.withTransaction {
            val known = paths.flatMap { p -> p.lessons.flatMap { l -> l.quiz.map { it.id } } }.toSet()
            dao.reviewQuestionIds().filter { it !in known }.forEach { dao.deleteReview(it) }
        }
    }
}
