package app.dailylife.learn

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.learn.LearnCard
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LearnTopic
import app.dailylife.core.learn.Lesson
import app.dailylife.core.learn.Question
import app.dailylife.core.learn.ReviewItem
import app.dailylife.core.programme.Text
import app.dailylife.data.AppDatabase
import app.dailylife.data.LearnReviewEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearnRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LearnRepository
    private val d1 = LocalDate.of(2026, 12, 21)
    private val d2 = d1.plusDays(1)

    private fun t(s: String) = Text(s, "ع$s")

    private fun lesson(id: String) = Lesson(
        id, 4, t(id), t("s"), listOf(LearnCard(null, listOf(t("p")), emptyList(), null)),
        (1..3).map { Question("$id-q$it", t("q"), listOf(t("a"), t("b")), 0, t("why")) },
    )

    private fun path(count: Int) = LearnPath(
        "p1", 1, LearnTopic.MONEY, null, null, t("Path"), t("d"), (1..count).map { lesson("l$it") },
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = LearnRepository(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun finishTwiceKeepsFirstReviewsAndBestScore() = runBlocking {
        val p = path(10)
        repo.finishLesson(p, "l1", 1, listOf("l1-q2", "l1-q3"), d1)
        assertEquals(2, repo.reviews.first().size)

        repo.finishLesson(p, "l1", 3, emptyList(), d2)
        var lesson = repo.progress.first().getValue("p1").getValue("l1")
        assertEquals(3, lesson.bestScore)
        assertEquals(d1, lesson.firstDone)
        assertEquals(d2, lesson.lastDone)
        assertEquals(listOf("l1-q2", "l1-q3"), repo.reviews.first().map { it.questionId })

        repo.finishLesson(p, "l1", 0, listOf("l1-q1"), d2)
        lesson = repo.progress.first().getValue("p1").getValue("l1")
        assertEquals(3, lesson.bestScore)
        assertEquals(2, repo.reviews.first().size)
        assertEquals(setOf(d1, d2), repo.days.first())
    }

    @Test
    fun finishingLastLessonRecordsBadgeOnce() = runBlocking {
        val p = path(2)
        repo.finishLesson(p, "l1", 3, emptyList(), d1)
        assertTrue(repo.pathsDone.first().isEmpty())
        repo.finishLesson(p, "l2", 3, emptyList(), d2)
        assertEquals(mapOf("p1" to d2), repo.pathsDone.first())
        repo.finishLesson(p, "l2", 3, emptyList(), d2.plusDays(1))
        assertEquals(mapOf("p1" to d2), repo.pathsDone.first())
    }

    @Test
    fun badgeStaysAfterContentChange() = runBlocking {
        repo.finishLesson(path(2), "l1", 3, emptyList(), d1)
        repo.finishLesson(path(2), "l2", 3, emptyList(), d2)
        // The library later ships a longer version; the earned badge is not taken back.
        repo.dropMissing(listOf(path(3)))
        assertEquals(setOf("p1"), repo.pathsDone.first().keys)
        assertEquals(2, repo.progress.first().getValue("p1").size)
    }

    @Test
    fun answerReviewStepsAndCountsDay() = runBlocking {
        repo.finishLesson(path(10), "l1", 2, listOf("l1-q1"), d1)
        val item = repo.reviews.first().single()
        assertEquals(ReviewItem("l1-q1", "p1", "l1", d2, 1), item)

        repo.answerReview(item, true, d2)
        val next = repo.reviews.first().single()
        assertEquals(ReviewItem("l1-q1", "p1", "l1", d2.plusDays(3), 2), next)
        assertTrue(d2 in repo.days.first())

        repo.answerReview(next, false, d2.plusDays(3))
        assertEquals(ReviewItem("l1-q1", "p1", "l1", d2.plusDays(4), 1), repo.reviews.first().single())
    }

    @Test
    fun answerReviewRightAtStep3Deletes() = runBlocking {
        db.learnDao().upsertReview(LearnReviewEntity("l1-q1", "p1", "l1", d1.toEpochDay(), 3))
        repo.answerReview(ReviewItem("l1-q1", "p1", "l1", d1, 3), true, d1)
        assertTrue(repo.reviews.first().isEmpty())
        assertEquals(setOf(d1), repo.days.first())
    }

    @Test
    fun reviewForMissingQuestionIsDropped() = runBlocking {
        val p = path(10)
        repo.finishLesson(p, "l1", 1, listOf("l1-q1", "l1-q2"), d1)
        val changed = p.copy(
            lessons = p.lessons.map { l ->
                if (l.id == "l1") l.copy(quiz = l.quiz.filter { it.id != "l1-q2" }) else l
            },
        )
        repo.dropMissing(listOf(changed))
        assertEquals(listOf("l1-q1"), repo.reviews.first().map { it.questionId })
    }
}
