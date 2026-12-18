package app.dailylife.ui.motion

import android.provider.Settings
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.settings.Lang
import app.dailylife.ui.theme.DailyLifeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MotionTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun setAnimatorScale(scale: Float) {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
    }

    @Test
    fun removeAnimationsMakesEveryTokenZero() {
        setAnimatorScale(0f)
        val m = MotionPrefs.read(context)
        assertTrue(m.reduced)
        assertEquals(listOf(0, 0, 0, 0, 0, 0), listOf(m.quick, m.screen, m.pill, m.theme, m.pressDown, m.count))
        assertFalse("staggers are off", m.staggers)
    }

    @Test
    fun normalMotionKeepsTheDesignDurations() {
        setAnimatorScale(1f)
        val m = MotionPrefs.read(context)
        assertFalse(m.reduced)
        assertEquals(listOf(150, 250, 300, 350), listOf(m.quick, m.screen, m.pill, m.theme))
        assertTrue("staggers are on", m.staggers)
        // Nothing may be slower than 400 ms.
        assertTrue(listOf(m.quick, m.screen, m.pill, m.theme, m.count).all { it <= 400 })
        // The curve starts quickly and stops softly: well past the linear value early on, and it ends at 1.
        assertTrue(Motion.EaseOut.transform(0.2f) > 0.4f)
        assertEquals(1f, Motion.EaseOut.transform(1f), 0.001f)
    }

    @Test
    fun theThemeReadsTheReduceMotionSetting() {
        setAnimatorScale(0f)
        var reduced: Boolean? = null
        rule.setContent { DailyLifeTheme(Lang.EN) { reduced = LocalMotion.current.reduced } }
        rule.waitForIdle()
        assertEquals(true, reduced)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun rippleIsGone() {
        var config: Any? = "unset"
        var indication: Any? = null
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                config = LocalRippleConfiguration.current
                indication = LocalIndication.current
            }
        }
        rule.waitForIdle()
        assertNull("the theme provides no ripple configuration", config)
        assertFalse("plain clickables draw no ripple", indication!!.javaClass.name.contains("Ripple", ignoreCase = true))
    }

    @Test
    fun animatedCountEndsOnTheTarget() {
        var target by mutableStateOf(3)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { AnimatedCount(target) { Text(it.toString(), Modifier.testTag("count")) } }
        }
        // First appearance shows the number at once.
        rule.onNodeWithTag("count").assertTextEquals("3")
        target = 12
        rule.waitForIdle()
        rule.onNodeWithTag("count").assertTextEquals("12")
        target = 0
        rule.waitForIdle()
        rule.onNodeWithTag("count").assertTextEquals("0")
    }

    @Test
    fun animatedCountMovesThroughInBetweenNumbers() {
        var target by mutableStateOf(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            DailyLifeTheme(Lang.EN) { AnimatedCount(target) { Text(it.toString(), Modifier.testTag("count")) } }
        }
        rule.mainClock.advanceTimeBy(100)
        target = 100
        rule.mainClock.advanceTimeBy(150)
        val midway = rule.onNodeWithTag("count").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text.toInt()
        assertTrue("was $midway", midway in 1..99)
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("count").assertTextEquals("100")
    }

    @Test
    fun tapTicksOnlyOnTheTapNeverOnLoad() {
        val haptic = FakeHaptic()
        var clicks = 0
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                CompositionLocalProvider(LocalHaptic provides haptic) {
                    Column {
                        Box(Modifier.size(48.dp).tap({ clicks++ }, haptic = true).testTag("important"))
                        Box(Modifier.size(48.dp).tap({ clicks++ }).testTag("plain"))
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals("loading does not tick", 0, haptic.ticks)
        rule.onNodeWithTag("plain").performClick()
        assertEquals("an ordinary tap does not tick", 0, haptic.ticks)
        rule.onNodeWithTag("important").performClick()
        assertEquals(1, haptic.ticks)
        assertEquals(2, clicks)
    }

    @Test
    fun staggerFinishesWithinAboutQuarterOfASecondAndTheLastItemStartsInTime() {
        val lastStart = (Motion.MAX_STAGGERED - 1) * Motion.STAGGER
        assertTrue("last item starts at $lastStart ms", lastStart <= 100)
        assertTrue(lastStart + Motion.QUICK <= 250)
        assertEquals(20, Motion.STAGGER)
    }

    // ── Slow phones ────────────────────────────────────────────────────────────────────────

    private val ms = 1_000_000L

    @Test
    fun slowFramesForThreeSecondsSwitchTheExtrasOffOnce() {
        var fired = 0
        val d = SlowFrameDetector { fired++ }
        var t = 0L
        while (t < 2_900 * ms) { d.onFrame(t, 40 * ms); t += 40 * ms }
        assertEquals(0, fired)
        repeat(5) { d.onFrame(t, 40 * ms); t += 40 * ms }
        assertEquals(1, fired)
        repeat(100) { d.onFrame(t, 40 * ms); t += 40 * ms }
        assertEquals("only once", 1, fired)
    }

    @Test
    fun aFastFrameOrAPauseRestartsTheCount() {
        var fired = 0
        val d = SlowFrameDetector { fired++ }
        var t = 0L
        while (t < 2_000 * ms) { d.onFrame(t, 40 * ms); t += 40 * ms }
        d.onFrame(t, 10 * ms); t += 16 * ms // one smooth frame
        while (t < 4_000 * ms) { d.onFrame(t, 40 * ms); t += 40 * ms }
        assertEquals(0, fired)
        t += 10_000 * ms // the screen sat still: no frames at all
        d.onFrame(t, 40 * ms)
        d.onFrame(t + 40 * ms, 40 * ms)
        assertEquals(0, fired)
    }

    @Test
    fun liteModeTurnsStaggersOffButNotMotionItself() {
        val m = MotionPrefs()
        assertTrue(m.staggers)
        LiteMode.on = true
        try {
            assertTrue(m.lite)
            assertFalse(m.staggers)
            assertEquals(150, m.quick)
        } finally {
            LiteMode.on = false
        }
    }
}
