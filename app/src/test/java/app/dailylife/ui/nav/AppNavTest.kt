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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SetupDoneTestApp::class)
class AppNavTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun showsThreeTabs() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        // Each tab name appears in the bar; the selected tab's stub repeats it.
        rule.onAllNodesWithText("Today").onFirst().assertExists()
        rule.onAllNodesWithText("Grow").assertCountEquals(1)
        rule.onAllNodesWithText("Me").assertCountEquals(1)

        rule.onNodeWithTag("today_no_place").assertExists()
        rule.onAllNodesWithText("Grow").onFirst().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("grow_screen")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theSelectedTabFollowsTheScreenAndEachTabIsATab() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_today").assertIsSelected()
        rule.onNodeWithTag("tab_grow").assertIsNotSelected()
        rule.onNodeWithTag("tab_grow").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("grow_screen")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_grow").assertIsSelected()
        rule.onNodeWithTag("tab_today").assertIsNotSelected()
        rule.onNodeWithTag("tab_me").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("me_screen")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_me").assertIsSelected()
    }

    @Test
    fun fourTabsLearnBetweenGrowAndMe() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        val lefts = listOf("today", "grow", "learn", "me").map { rule.onNodeWithTag("tab_$it").getBoundsInRoot().left.value }
        assertEquals(lefts.sorted(), lefts)
        assertEquals(4, lefts.toSet().size)
        rule.onNodeWithTag("tab_learn").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("tab_learn_selected"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun selectedTabIsTheBlackPill() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        // Only the chosen tab carries the "_selected" marker on its bold label.
        fun marked(route: String) = rule.onAllNodes(hasTestTag("tab_${route}_selected"), useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(1, marked("today"))
        assertEquals(0, marked("grow"))
        rule.onNodeWithTag("tab_grow").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("grow_screen")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(HANG_GUARD_MS) { marked("grow") == 1 }
        assertEquals(0, marked("today"))
    }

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

    @Test
    @Config(application = app.dailylife.today.TodayTestApp::class)
    fun fullDayKeepsTodayTabSelected() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_hero")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("full_day_link").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("full_day")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_today").assertIsSelected()
        rule.onNodeWithTag("tab_grow").assertIsNotSelected()
    }

    @Test
    @Config(application = app.dailylife.today.TodayTestApp::class)
    fun fullDayLinkOpensTimelineAndBackReturns() {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_hero")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("full_day_link").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("full_day")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tab_today").assertExists()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_hero")).fetchSemanticsNodes().isNotEmpty() }
    }
}
