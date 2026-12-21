package app.dailylife.learn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LessonStatus
import app.dailylife.core.learn.ReviewItem
import app.dailylife.core.learn.TodayPick
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp")
class LearnHomeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val sample: String =
        javaClass.getResourceAsStream("/learn/sample-path.json")!!.bufferedReader().use { it.readText() }
    private val today = LocalDate.of(2026, 12, 22)
    private val path: LearnPath = LearnJson.parsePath(sample)!!
    private val other: LearnPath = path.copy(id = "other")

    private fun row(p: LearnPath, done: Int, status: LessonStatus? = LessonStatus.OPEN) = PathRow(
        p, done, p.lessons.getOrNull(done), status, finished = false,
    )

    private fun ui(
        pick: TodayPick = TodayPick.Open(path, path.lessons[2], 2),
        streak: Int = 0,
        reviews: Int = 0,
        started: List<PathRow> = listOf(row(path, 2)),
        notStarted: List<PathRow> = listOf(row(other, 0)),
        finished: List<PathRow> = emptyList(),
        lastDone: LessonDone? = null,
    ) = LearnHomeUi(
        today, streak, pick, lastDone,
        (1..reviews).map { ReviewItem("q$it", path.id, "lesson-1", today, 1) },
        started, notStarted, finished,
    )

    private var lessonOpened: Pair<String, String>? = null

    private fun show(ui: LearnHomeUi, lang: Lang = Lang.EN) {
        rule.setContent {
            DailyLifeTheme(lang) {
                LearnHomeContent(ui, onOpenLesson = { p, l -> lessonOpened = p to l }, onOpenReview = {}, onOpenPath = {})
            }
        }
    }

    @Test
    fun streakHiddenAtZero() {
        show(ui(streak = 0))
        rule.onAllNodesWithTag("learn_streak").assertCountEquals(0)
    }

    @Test
    fun streakShownAboveZero() {
        show(ui(streak = 6))
        rule.onNodeWithTag("learn_streak").assertTextContains("6", substring = true)
    }

    @Test
    fun heroOpenShowsStartAndLessonNofTen() {
        show(ui())
        rule.onNodeWithText("Lesson 3 of 10", substring = true).assertIsDisplayed()
        rule.onNodeWithText(path.lessons[2].title.en).assertIsDisplayed()
        rule.onNodeWithTag("learn_hero_start").performClick()
        assertEquals(path.id to path.lessons[2].id, lessonOpened)
    }

    @Test
    fun heroDoneForToday() {
        show(ui(pick = TodayPick.DoneForToday, lastDone = LessonDone(path, path.lessons[1], 2)))
        rule.onNodeWithText("Done for today").assertIsDisplayed()
        rule.onNodeWithTag("learn_hero_score").assertTextContains("2 of 3", substring = true)
        rule.onNodeWithText("Next lesson tomorrow").assertIsDisplayed()
        rule.onNodeWithTag("learn_hero_read_again").performClick()
        assertEquals(path.id to path.lessons[1].id, lessonOpened)
        rule.onAllNodesWithTag("learn_hero_start").assertCountEquals(0)
    }

    @Test
    fun heroAllDone() {
        show(ui(pick = TodayPick.AllDone, started = emptyList(), notStarted = emptyList(), finished = listOf(PathRow(path, 10, null, null, true))))
        rule.onNodeWithText("All paths done").assertIsDisplayed()
        rule.onNodeWithTag("learn_finished_${path.id}").assertExists()
    }

    @Test
    fun reviewRowOnlyWhenDue() {
        show(ui(reviews = 0))
        rule.onAllNodesWithTag("learn_review").assertCountEquals(0)
    }

    @Test
    fun reviewRowShowsCount() {
        show(ui(reviews = 4))
        rule.onNodeWithTag("learn_review").assertTextContains("4 questions you missed before", substring = true)
    }

    @Test
    fun startedPathRowShowsProgressAndStart() {
        show(ui())
        rule.onNodeWithTag("learn_path_${path.id}").assertTextContains("2/10", substring = true)
        rule.onNodeWithTag("learn_start_${path.id}").performClick()
        assertEquals(path.id to path.lessons[2].id, lessonOpened)
        rule.onNodeWithTag("learn_more_other").assertTextContains("10 lessons", substring = true)
    }

    @Test
    fun waitingPathRowHasNoStart() {
        show(ui(started = listOf(row(path, 2, LessonStatus.WAITING))))
        rule.onAllNodesWithTag("learn_start_${path.id}").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp")
    fun arabicStringsPresent() {
        show(ui(pick = TodayPick.AllDone), Lang.AR)
        rule.onNodeWithText("أنهيت كل المسارات").assertIsDisplayed()
        rule.onNodeWithText("تعلّم").assertIsDisplayed()
    }

    @Test
    fun noPathsHidesHero() {
        show(ui(started = emptyList(), notStarted = emptyList()))
        rule.onAllNodesWithTag("learn_hero").assertCountEquals(0)
    }
}
