package app.dailylife.ui.nav

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.settings.Lang
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Quick taps on a page that is already closing: they must not close the page below, open one from it, or save twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1600dp", application = TodayTestApp::class)
class TwoTapsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val c get() = (rule.activity.application as DailyLifeApp).container

    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); there(tag) }
    private fun gone(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); !there(tag) }
    private fun open() { rule.setContent { DailyLifeTheme(Lang.EN) { AppNav() } }; wait("add_thing") }

    /** What a finger does faster than the page can go. */
    private fun quick(tag: String, times: Int) {
        wait(tag)
        val tap = rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { repeat(times) { tap() } }
    }

    @Test fun backThreeTimesClosesOnePage() {
        open()
        rule.onNodeWithTag("tab_me").performClick()
        wait("row_language")
        rule.onNodeWithTag("row_language").performScrollTo().performClick()
        gone("me_screen")
        quick("back", 3)
        gone("back")
        assertTrue(there("me_screen"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        wait("add_thing")
    }

    @Test fun aNewAlarmIsSavedOnce() {
        open()
        rule.onNodeWithTag("tab_wake").performClick()
        wait("wake_add")
        rule.onNodeWithTag("wake_add").performClick()
        wait("wake_save")
        quick("wake_save", 3)
        gone("wake_edit")
        assertEquals(1, c.wake.alarms.value.size)
        assertTrue(there("tab_wake"))
    }

    @Test fun aNewThingIsSavedOnce() {
        open()
        rule.onNodeWithTag("add_thing").performScrollTo().performClick()
        wait("thing_page")
        rule.onNodeWithTag("thing_name").performTextInput("Read")
        quick("thing_save", 3)
        gone("thing_page")
        rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); runBlocking { c.settings.settings.first().things.isNotEmpty() } }
        assertEquals(1, runBlocking { c.settings.settings.first().things.size })
        wait("add_thing")
    }

    @Test fun aPageThatWasLeftOpensNothing() {
        open()
        rule.onNodeWithTag("tab_run").performClick()
        wait("run_to_settings")
        val settings = rule.onNodeWithTag("run_to_settings").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed(); settings() }
        gone("run_to_settings")
        wait("add_thing")
        assertTrue(!there("run_settings_screen"))
    }
}
