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

/** The light tick is for important taps only: marking something done, starting to play. */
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
    fun tickingAThingTicks() {
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(things = listOf(app.dailylife.core.things.Thing("a", "Read"))) } }
        show()
        tap("thing_a")
        assertEquals(1, haptic.ticks)
    }

    @Test
    fun tappingAPrayerTicks() {
        show()
        tap("prayer_DHUHR_ASR")
        assertEquals(1, haptic.ticks)
    }
}
