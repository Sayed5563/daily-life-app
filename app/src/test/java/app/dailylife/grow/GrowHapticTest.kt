package app.dailylife.grow

import app.dailylife.HANG_GUARD_MS
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.FakeHaptic
import app.dailylife.ui.motion.LocalHaptic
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
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class GrowHapticTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container
    private val haptic = FakeHaptic()

    @Before fun noFreeRunningTicker() { GrowTicker.auto = false }
    @After fun restore() { GrowTicker.auto = true }

    @Test
    fun startAndDoneTickButLoadingAndAnotherIdeaDoNot() {
        val vm = GrowViewModel(container.library, container.logs, container.settings, app.clock, container.challengeSession)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { CompositionLocalProvider(LocalHaptic provides haptic) { GrowScreen(vm) {} } }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("challenge_text")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        assertEquals("loading does not tick", 0, haptic.ticks)

        rule.onNodeWithTag("challenge_another").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(0, haptic.ticks)

        rule.onNodeWithTag("challenge_start").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, haptic.ticks)

        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("challenge_finish")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("challenge_finish").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("Done ticks too", 2, haptic.ticks)
    }
}
