package app.dailylife.learn

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h900dp")
class LessonScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var fx: LearnFixture
    private var closed = 0
    private var quizStarted = 0

    @Before
    fun setUp() {
        fx = LearnFixture()
    }

    @After
    fun tearDown() = fx.close()

    private fun show(readAgain: Boolean = false, lang: Lang = Lang.EN) {
        rule.setContent {
            DailyLifeTheme(lang) {
                LessonScreen(fx.path, fx.path.lessons[0], readAgain, onClose = { closed++ }, onStartQuiz = { quizStarted++ })
            }
        }
    }

    @Test
    fun nextBackAndLastButtonIsStartQuiz() {
        show()
        rule.onNodeWithText("Card 1.1").assertIsDisplayed()
        rule.onNodeWithTag("lesson_back").assertDoesNotExist()
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithText("More text.").assertIsDisplayed()
        rule.onNodeWithText("Next").assertDoesNotExist()
        rule.onNodeWithTag("lesson_back").performClick()
        rule.onNodeWithText("Card 1.1").assertIsDisplayed()
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithText("Start quiz").performClick()
        assertEquals(1, quizStarted)
    }

    @Test
    fun swipeMoves() {
        show()
        rule.onNodeWithTag("lesson_card").performTouchInput { swipeLeft() }
        rule.onNodeWithText("More text.").assertIsDisplayed()
        rule.onNodeWithTag("lesson_card").performTouchInput { swipeRight() }
        rule.onNodeWithText("Card 1.1").assertIsDisplayed()
    }

    @Test
    fun swipeIsMirroredInArabic() {
        show(lang = Lang.AR)
        rule.onNodeWithText("نص Card 1.1").assertIsDisplayed()
        rule.onNodeWithTag("lesson_card").performTouchInput { swipeRight() }
        rule.onNodeWithText("نص More text.").assertIsDisplayed()
        rule.onNodeWithTag("lesson_card").performTouchInput { swipeLeft() }
        rule.onNodeWithText("نص Card 1.1").assertIsDisplayed()
    }

    @Test
    fun readAgainHasNoQuiz() {
        show(readAgain = true)
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithText("Start quiz").assertDoesNotExist()
        rule.onNodeWithText("Done").performClick()
        assertEquals(1, closed)
        assertEquals(0, quizStarted)
    }

    @Test
    fun numbersAndTipShown() {
        show()
        rule.onNodeWithTag("lesson_numbers").assertIsDisplayed()
        rule.onNodeWithText("Label").assertIsDisplayed()
        rule.onNodeWithText("10").assertIsDisplayed()
        rule.onNodeWithTag("lesson_tip").assertIsDisplayed()
        rule.onNodeWithText("A tip.").assertIsDisplayed()
        rule.onNodeWithText("Next").performClick()
        rule.onAllNodesWithTag("lesson_numbers").assertCountEquals(0)
        rule.onAllNodesWithTag("lesson_tip").assertCountEquals(0)
    }

    @Test
    fun closeSavesNothing() {
        show()
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithTag("lesson_close").performClick()
        assertEquals(1, closed)
        runBlocking {
            assertTrue(fx.repo.progress.first().isEmpty())
            assertTrue(fx.repo.reviews.first().isEmpty())
        }
    }
}
