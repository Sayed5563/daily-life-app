package app.dailylife.learn

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LessonStatus
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp")
class PathScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val path: LearnPath = LearnJson.parsePath(
        javaClass.getResourceAsStream("/learn/sample-path.json")!!.bufferedReader().use { it.readText() },
    )!!
    private var opened: Pair<String, String>? = null
    private var backs = 0

    /** Two done (3 and 2 right), then one open or waiting, then the rest locked. */
    private fun show(third: LessonStatus = LessonStatus.OPEN, lang: Lang = Lang.EN) {
        val statuses = List(path.lessons.size) { i ->
            when {
                i < 2 -> LessonStatus.DONE
                i == 2 -> third
                else -> LessonStatus.LOCKED
            }
        }
        val detail = PathDetail(path, statuses, mapOf(path.lessons[0].id to 3, path.lessons[1].id to 2))
        rule.setContent {
            DailyLifeTheme(lang) { PathContent(detail, onBack = { backs++ }, onOpenLesson = { p, l -> opened = p to l }) }
        }
    }

    private fun id(i: Int) = path.lessons[i].id

    @Test
    fun pathRowsShowStatuses() {
        show()
        rule.onNodeWithTag("path_progress").assertTextContains("2 of 10")
        rule.onNodeWithTag("path_sub_${id(0)}", useUnmergedTree = true).assertTextContains("3 of 3 right")
        rule.onNodeWithTag("path_sub_${id(1)}", useUnmergedTree = true).assertTextContains("2 of 3 right")
        rule.onNodeWithTag("path_sub_${id(2)}", useUnmergedTree = true).assertTextContains("Today · ${path.lessons[2].minutes} min")
        rule.onNodeWithTag("path_start_${id(2)}", useUnmergedTree = true).assertTextContains("Start")
        // Locked rows keep their title visible and have no sub line or Start.
        rule.onAllNodesWithText(path.lessons[3].title.en, useUnmergedTree = true).assertCountEquals(1)
        rule.onNodeWithTag("path_locked_${id(3)}", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithText("Opens tomorrow", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("path_footer").performScrollTo().assertTextContains("Finish all 10 to earn the badge", substring = true)
    }

    @Test
    fun doneRowOpensReadAgain() {
        show()
        rule.onNodeWithTag("path_row_${id(1)}").performScrollTo().performClick()
        assertEquals(path.id to id(1), opened)
    }

    @Test
    fun openRowStartOpensLesson() {
        show()
        rule.onNodeWithTag("path_row_${id(2)}").performClick()
        assertEquals(path.id to id(2), opened)
    }

    @Test
    fun waitingRowSaysOpensTomorrow() {
        show(third = LessonStatus.WAITING)
        rule.onNodeWithTag("path_sub_${id(2)}", useUnmergedTree = true).assertTextContains("Opens tomorrow")
        rule.onAllNodesWithText("Start", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("path_row_${id(2)}").performClick()
        assertNull(opened)
    }

    @Test
    fun backGoesBack() {
        show()
        rule.onNodeWithTag("path_back").performClick()
        assertEquals(1, backs)
    }
}
