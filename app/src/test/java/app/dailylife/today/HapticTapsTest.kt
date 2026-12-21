package app.dailylife.today

import app.dailylife.HANG_GUARD_MS
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.FakeHaptic
import app.dailylife.ui.motion.LocalHaptic
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The light tick is for important taps only: marking done, starting the challenge, choosing a language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = TodayTestApp::class)
class HapticTapsTest {
    @get:Rule
    val rule = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<DailyLifeApp>().container
    private val haptic = FakeHaptic()

    private fun show() {
        val c = container
        val vm = TodayViewModel(
            c.settings, c.plan, c.logs, c.clock, c.challengeSession, SystemChecks({ true }, { true }, { true }), newId = { "new-block" },
        )
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                CompositionLocalProvider(LocalHaptic provides haptic) {
                    TodayScreen(vm, onSetCity = {})
                }
            }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("countdown")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun tap(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performClick(); rule.waitForIdle() }

    @Test
    fun loadingTheScreenDoesNotTick() {
        show()
        assertEquals(0, haptic.ticks)
    }

    @Test
    fun markingABlockDoneTicks() {
        show()
        // The first block still ahead is in "Up next".
        val check = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("check circle") {
            it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("check_") == true
        }).fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
        tap(check)
        assertEquals(1, haptic.ticks)
    }

    @Test
    fun tappingAPrayerTicks() {
        show()
        tap("prayer_DHUHR_ASR")
        assertEquals(1, haptic.ticks)
    }

    @Test
    fun startingTheChallengeTicksButAnotherIdeaDoesNot() {
        show()
        tap("challenge_another")
        assertEquals("another idea is not an important tap", 0, haptic.ticks)
        tap("challenge_start")
        assertEquals(1, haptic.ticks)
    }

    @Test
    fun choosingALanguageTicks() {
        show()
        tap("lang_ar")
        assertEquals(1, haptic.ticks)
    }
}
