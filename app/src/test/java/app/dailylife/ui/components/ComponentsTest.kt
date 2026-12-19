package app.dailylife.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherTarget
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ComponentsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun ringProgress(tag: String) =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test fun ringClampsProgress() {
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                ProgressRing(1.7f, Area.PRAYER, 80.dp, 8.dp, Modifier.testTag("hi"))
                ProgressRing(-0.2f, Area.PRAYER, 80.dp, 8.dp, Modifier.testTag("lo"))
            }
        }
        assertEquals(1f, ringProgress("hi"), 0f)
        assertEquals(0f, ringProgress("lo"), 0f)
    }

    @Test fun statTileWithoutProgressHasNoBar() {
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                StatTile(FeatherTarget, Area.FOCUS, "Focus", "0 min", progress = null, tag = "t")
                StatTile(FeatherTarget, Area.GAMING, "Gaming", "30 min", progress = 0.5f, tag = "u")
            }
        }
        rule.onNodeWithTag("t").assertExists()
        rule.onAllNodesWithTagCount("t_bar", 0)
        // The tile is one merged TalkBack node, so the bar is only in the unmerged tree.
        rule.onNodeWithTag("u_bar", useUnmergedTree = true).assertExists()
    }

    @Test fun primaryPillClicks() {
        var clicks = 0
        rule.setContent { DailyLifeTheme(Lang.EN) { PrimaryPill("Go", { clicks++ }, Modifier.testTag("p")) } }
        rule.onNodeWithTag("p").performClick()
        assertEquals(1, clicks)
    }

    @Test fun secondaryPillClicks() {
        var clicks = 0
        rule.setContent { DailyLifeTheme(Lang.EN) { SecondaryPill("Go", Area.GROW, { clicks++ }, Modifier.testTag("s")) } }
        rule.onNodeWithTag("s").performClick()
        assertEquals(1, clicks)
    }

    @Test fun disabledPillsIgnoreTapsAndAreDisabledForAccessibility() {
        var clicks = 0
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                PrimaryPill("A", { clicks++ }, Modifier.testTag("a"), enabled = false)
                SecondaryPill("B", Area.GROW, { clicks++ }, Modifier.testTag("b"), enabled = false)
                LightPill("C", Area.GROW, { clicks++ }, Modifier.testTag("c"), enabled = false)
                GlassPill("D", { clicks++ }, Modifier.testTag("d"), enabled = false)
            }
        }
        listOf("a", "b", "c", "d").forEach { tag ->
            rule.onNodeWithTag(tag).assertIsNotEnabled()
            rule.onNodeWithTag(tag).performClick()
        }
        assertEquals(0, clicks)
    }

    @Test fun lightPillClicks() {
        var clicks = 0
        rule.setContent { DailyLifeTheme(Lang.EN) { LightPill("Go", Area.GROW, { clicks++ }, Modifier.testTag("l")) } }
        rule.onNodeWithTag("l").assertIsEnabled().performClick()
        assertEquals(1, clicks)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String, n: Int) {
        assertEquals(n, onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
