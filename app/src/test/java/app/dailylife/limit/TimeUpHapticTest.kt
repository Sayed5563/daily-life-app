package app.dailylife.limit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.FakeHaptic
import app.dailylife.ui.motion.LocalHaptic
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class TimeUpHapticTest {
    @get:Rule
    val rule = createComposeRule()

    private val now = ZonedDateTime.ofInstant(Instant.parse("2027-03-20T13:00:00Z"), ZoneId.of("Europe/London"))

    @Test
    fun stopAndFifteenMoreMinutesTickButShowingTheScreenDoesNot() {
        val haptic = FakeHaptic()
        var stops = 0
        var extends = 0
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                CompositionLocalProvider(LocalHaptic provides haptic) {
                    TimeUpScreen("Gaming", 45, TimeLimitSession("b", now.toInstant(), 120), null, now, onStop = { stops++ }, onExtend = { extends++ })
                }
            }
        }
        rule.waitForIdle()
        assertEquals(0, haptic.ticks)
        rule.onNodeWithTag("limit_extend").performClick()
        assertEquals(1, haptic.ticks)
        rule.onNodeWithTag("limit_stop").performClick()
        assertEquals(2, haptic.ticks)
        assertEquals(1 to 1, stops to extends)
    }
}
