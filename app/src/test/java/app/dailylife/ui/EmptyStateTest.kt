package app.dailylife.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EmptyStateTest {
    @get:Rule
    val rule = createComposeRule()

    @Test fun showsTitleHintAndActionAndTheActionWorks() {
        var clicks = 0
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                EmptyState(FeatherPlus, "Nothing here", "Add one", "Add it", "empty_x") { clicks++ }
            }
        }
        rule.onNodeWithText("Nothing here").assertIsDisplayed()
        rule.onNodeWithText("Add one").assertIsDisplayed()
        rule.onNodeWithText("Add it").assertIsDisplayed()
        rule.onNodeWithTag("empty_x_action").performClick()
        assertEquals(1, clicks)
    }

    @Test fun withoutActionThereIsNoButton() {
        rule.setContent { DailyLifeTheme(Lang.EN) { EmptyState(FeatherPlus, "Nothing", "Hint", tag = "empty_y") } }
        rule.onNodeWithTag("empty_y").assertIsDisplayed()
        rule.onNodeWithTag("empty_y_action").assertDoesNotExist()
    }
}

