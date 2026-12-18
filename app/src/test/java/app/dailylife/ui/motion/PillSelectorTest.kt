package app.dailylife.ui.motion

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import app.dailylife.ui.theme.Slate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PillSelectorTest {
    @get:Rule
    val rule = createComposeRule()

    private val options = listOf("one", "two", "three")

    private fun show(direction: LayoutDirection, haptic: Haptic, chosen: MutableList<String>, initial: String = "one") {
        rule.setContent {
            var selected by mutableStateOf(initial)
            DailyLifeTheme(Lang.EN) {
                CompositionLocalProvider(LocalLayoutDirection provides direction, LocalHaptic provides haptic) {
                    PillSelector(
                        options = options, selected = selected, onSelect = { chosen += it; selected = it },
                        pillColor = Slate, cornerRadius = 50.dp, tag = { "opt_$it" },
                    ) { item, _ -> Text(item, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                }
            }
        }
    }

    private fun check(direction: LayoutDirection) {
        val haptic = FakeHaptic()
        val chosen = mutableListOf<String>()
        show(direction, haptic, chosen)
        rule.waitForIdle()
        assertEquals("loading does not tick", 0, haptic.ticks)
        rule.onNodeWithTag("opt_one").assertIsSelected()
        rule.onNodeWithTag("opt_two").assertIsNotSelected()

        rule.onNodeWithTag("opt_two").performClick()
        rule.waitForIdle()
        assertEquals(listOf("two"), chosen)
        rule.onNodeWithTag("opt_two").assertIsSelected()
        rule.onNodeWithTag("opt_one").assertIsNotSelected()
        assertEquals("choosing an option ticks once", 1, haptic.ticks)

        rule.onNodeWithTag("opt_three").performClick()
        rule.waitForIdle()
        assertEquals(listOf("two", "three"), chosen)
        rule.onNodeWithTag("opt_three").assertIsSelected()
    }

    @Test fun tappingAnOptionSelectsItLeftToRight() = check(LayoutDirection.Ltr)

    @Test fun tappingAnOptionSelectsItRightToLeft() = check(LayoutDirection.Rtl)

    @Test
    fun optionsFollowTheLayoutDirection() {
        val left = { tag: String -> rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().left }
        show(LayoutDirection.Ltr, FakeHaptic(), mutableListOf())
        rule.waitForIdle()
        assertTrue(left("opt_one") < left("opt_three"))
    }

    @Test
    fun optionsFlipInRightToLeft() {
        val left = { tag: String -> rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().left }
        show(LayoutDirection.Rtl, FakeHaptic(), mutableListOf())
        rule.waitForIdle()
        assertTrue(left("opt_one") > left("opt_three"))
    }

    @Test
    fun selectionIsCorrectWhileThePillIsStillTravelling() {
        // With the clock held the pill is mid-slide; the selection (what screen readers and the app see) is already the new option.
        val chosen = mutableListOf<String>()
        rule.mainClock.autoAdvance = false
        show(LayoutDirection.Ltr, FakeHaptic(), chosen)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("opt_three").performClick()
        rule.mainClock.advanceTimeBy(150)
        rule.onNodeWithTag("opt_three").assertIsSelected()
        rule.mainClock.advanceTimeBy(400)
        assertEquals(listOf("three"), chosen)
    }
}
