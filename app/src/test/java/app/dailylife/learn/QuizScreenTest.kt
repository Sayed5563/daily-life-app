package app.dailylife.learn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h900dp")
class QuizScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var fx: LearnFixture
    private lateinit var vm: QuizViewModel
    private var closed = 0

    @Before
    fun setUp() {
        fx = LearnFixture()
        vm = fx.using(QuizViewModel(QuizMode.Lesson("path-a", "lesson-1"), fx.learn, fx.library, fx.clock, SavedStateHandle()))
    }

    @After
    fun tearDown() = fx.close()

    private fun show(lang: Lang = Lang.EN, done: Int = 1) {
        rule.setContent {
            DailyLifeTheme(lang) { QuizScreen(vm, fx.path, doneCount = done, onClose = { closed++ }) }
        }
    }

    private fun right() = vm.ui.value!!.let { it.order.indexOf(it.question.correct) }
    private fun wrong() = vm.ui.value!!.let { u -> u.order.indexOf(u.order.first { it != u.question.correct }) }

    @Test
    fun wrongPickShowsYourAnswerRightAndWhy() {
        show()
        rule.onNodeWithText("Question 1 of 3").assertIsDisplayed()
        rule.onNodeWithTag("quiz_why").assertDoesNotExist()
        val w = wrong()
        val r = right()
        rule.onNodeWithTag("quiz_option_$w").performClick()
        rule.onNodeWithText("Your answer").assertIsDisplayed()
        rule.onNodeWithText("✓ Right").assertIsDisplayed()
        rule.onNodeWithTag("quiz_option_$r").assertIsDisplayed()
        rule.onNodeWithTag("quiz_why").assertIsDisplayed()
        rule.onNodeWithText("Because.").assertIsDisplayed()
        rule.onNodeWithText("Next question").assertIsDisplayed()
        // The answer is locked: a second tap changes nothing.
        rule.onNodeWithTag("quiz_option_$r").performClick()
        rule.onNodeWithText("Your answer").assertIsDisplayed()
    }

    @Test
    fun rightPickShowsRightOnly() {
        show()
        rule.onNodeWithTag("quiz_option_${right()}").performClick()
        rule.onNodeWithText("✓ Right").assertIsDisplayed()
        rule.onNodeWithText("Your answer").assertDoesNotExist()
    }

    @Test
    fun resultShowsKofThree() {
        show()
        rule.onNodeWithTag("quiz_option_${right()}").performClick()
        rule.onNodeWithText("Next question").performClick()
        rule.onNodeWithText("Question 2 of 3").assertIsDisplayed()
        rule.onNodeWithTag("quiz_option_${wrong()}").performClick()
        rule.onNodeWithText("Next question").performClick()
        rule.onNodeWithTag("quiz_option_${right()}").performClick()
        rule.onNodeWithText("See result").performClick()
        rule.onNodeWithText("2 of 3 right").assertIsDisplayed()
        rule.onNodeWithText("Next lesson tomorrow").assertIsDisplayed()
        rule.onNodeWithText("Back to Learn").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun finishedPathShowsBadgeLine() {
        show(done = 10)
        repeat(2) { rule.onNodeWithTag("quiz_option_${right()}").performClick(); rule.onNodeWithText("Next question").performClick() }
        rule.onNodeWithTag("quiz_option_${right()}").performClick()
        rule.onNodeWithText("See result").performClick()
        rule.onNodeWithText("3 of 3 right").assertIsDisplayed()
        rule.onNodeWithText("Path finished!").assertIsDisplayed()
        rule.onNodeWithText("Next lesson tomorrow").assertDoesNotExist()
    }

    @Test
    fun aQuizWithNoQuestionsCloses() {
        val empty = fx.using(QuizViewModel(QuizMode.Review, fx.learn, fx.library, fx.clock, SavedStateHandle()))
        rule.setContent { DailyLifeTheme(Lang.EN) { QuizScreen(empty, path = null, doneCount = 0, onClose = { closed++ }) } }
        rule.waitForIdle()
        assertEquals(1, closed)
    }
}
