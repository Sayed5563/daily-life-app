package app.dailylife.ui.nav

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.activity.compose.setContent
import app.dailylife.MainActivity
import app.dailylife.setup.SetupDoneTestApp
import androidx.compose.ui.test.hasTestTag
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.flow.first
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SetupDoneTestApp::class)
class AppNavTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "ar")
    fun arabicIsRightToLeft() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("اليوم").onFirst().assertExists()

        var direction: LayoutDirection? = null
        rule.runOnUiThread {
            rule.activity.setContent {
                DailyLifeTheme(Lang.AR) { direction = LocalLayoutDirection.current }
            }
        }
        rule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, direction)
    }

    private fun wait(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty() }

    @Test
    fun onlyTodayAndMeAndTheChosenOneIsTheBlackPill() {
        wait("today_no_place")
        for (t in listOf("grow", "learn")) rule.onAllNodes(hasTestTag("tab_$t")).assertCountEquals(0)
        rule.onNodeWithTag("tab_today").assertIsSelected()
        rule.onNodeWithTag("tab_me").assertIsNotSelected()
        rule.onNodeWithTag("tab_me").performClick()
        wait("me_screen")
        rule.onNodeWithTag("tab_me").assertIsSelected()
        rule.onNodeWithTag("tab_today").assertIsNotSelected()
        fun marked(route: String) = rule.onAllNodes(hasTestTag("tab_${route}_selected"), useUnmergedTree = true).fetchSemanticsNodes().size
        rule.waitUntil(HANG_GUARD_MS) { marked("me") == 1 && marked("today") == 0 }
        for (row in listOf("row_mine", "row_days")) rule.onAllNodes(hasTestTag(row)).assertCountEquals(0)
    }

    @Test
    @Config(application = app.dailylife.today.TodayTestApp::class)
    fun addChangeDeleteAndUndoAThing() {
        val c = (rule.activity.application as app.dailylife.DailyLifeApp).container
        fun list() = kotlinx.coroutines.runBlocking { c.settings.settings.first().things }
        // The save goes through the main thread: let it run between looks.
        fun saved(check: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); check() }
        wait("add_thing")
        rule.onNodeWithTag("things_empty").assertExists()
        rule.onNodeWithTag("add_thing").performScrollTo().performClick()
        wait("thing_page")
        rule.onAllNodes(hasTestTag("tab_today")).assertCountEquals(0)
        rule.onNodeWithTag("thing_save").assertIsNotEnabled()
        rule.onNodeWithTag("thing_name").performTextInput(" Read ")
        rule.onNodeWithTag("thing_save").performScrollTo().performClick()
        gone("thing_page")
        saved { list().size == 1 }
        val t = list().single()
        assertEquals("Read", t.name)
        assertEquals(null, t.time)
        assertEquals(7, t.days.size)

        wait("edit_${t.id}")
        rule.onNodeWithTag("edit_${t.id}").performScrollTo().performClick()
        wait("thing_page")
        rule.onNodeWithTag("thing_set").performScrollTo().performClick()
        rule.onNodeWithTag("thing_day_SATURDAY").performScrollTo().performClick()
        rule.onNodeWithTag("thing_save").performScrollTo().performClick()
        gone("thing_page")
        saved { list().single().time == java.time.LocalTime.of(17, 0) }
        assertEquals(java.time.DayOfWeek.entries.toSet() - java.time.DayOfWeek.SATURDAY, list().single().days)
        // The day is a Saturday: it is still there to be found, under the other days.
        wait("other_days")

        rule.onNodeWithTag("edit_${t.id}").performScrollTo().performClick()
        wait("thing_page")
        rule.onNodeWithTag("thing_delete").performScrollTo().performClick()
        saved { list().isEmpty() }
        wait("message_action")
        rule.onNodeWithTag("message_action").performClick()
        saved { list().map { it.id } == listOf(t.id) }
    }
}
