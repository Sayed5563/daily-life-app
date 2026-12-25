package app.dailylife.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.things.Thing
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeEntry
import app.dailylife.core.wake.WakeOutcome
import app.dailylife.ui.motion.FakeHaptic
import app.dailylife.ui.motion.LocalHaptic
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class MorningTodayTestApp : TodayTestApp() {
    override val clock: Clock = Clock.fixed(Instant.parse("2027-03-20T08:00:00Z"), ZoneId.of("Europe/London"))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1600dp", application = MorningTodayTestApp::class)
class StartOfDayAppTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val c get() = (rule.activity.application as DailyLifeApp).container
    private val zone = TimeZone.getDefault()

    @Before fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
    @After fun tearDown() = TimeZone.setDefault(zone)

    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); what() }
    private fun wake() = c.wake.settings.record(listOf(WakeEntry(Instant.parse("2027-03-20T06:30:00Z"), "Up", WakeCategory.OTHER, WakeOutcome.STOPPED)))
    private fun open() = rule.setContent { DailyLifeTheme(Lang.EN) { AppNav() } }

    @Test fun afterTheAlarmTheMorningCardIsTheStartOfTheDay() {
        open()
        until { there("next_alarm") }
        assertEquals(false, there("start_close"))
        rule.runOnIdle { wake() }
        until { there("start_close") }
        rule.onAllNodes(hasTestTag("next_alarm")).assertCountEquals(0)
        assertEquals(true, there("meals_card") && there("run_row"))
        rule.onNodeWithTag("start_prayer_text", useUnmergedTree = true).assertTextContains("Not ticked yet")
        // Its time is over, so the usual question comes.
        rule.onNodeWithTag("start_prayed").performScrollTo().performClick()
        rule.onNodeWithTag("prayer_yes").performClick()
        until { !there("start_prayed") }
        rule.onNodeWithTag("start_close").performScrollTo().performClick()
        until { there("next_alarm") }
        assertEquals(false, there("start_close"))
    }

    @Test fun hiddenItStaysAway() {
        wake()
        runBlocking { c.settings.update { it.copy(hidden = setOf(Feature.TODAY_START)) } }
        open()
        until { there("next_alarm") }
        assertEquals(false, there("start_close"))
    }

    @Test fun aCompleteDayIsSaidOnceAndTakenBack() {
        val haptic = FakeHaptic()
        var complete by mutableStateOf(false)
        rule.setContent { DailyLifeTheme(Lang.EN) { CompositionLocalProvider(LocalHaptic provides haptic) { DayComplete(complete) } } }
        assertEquals(false, there("day_complete"))
        rule.runOnIdle { complete = true }
        until { there("day_complete") }
        assertEquals(1, haptic.ticks)
        rule.runOnIdle { complete = false }
        until { !there("day_complete") }
        assertEquals(1, haptic.ticks)
    }

    @Test fun aPageComesOutOfItsRowAndGoesBackIntoIt() {
        runBlocking { c.settings.update { it.copy(things = listOf(Thing("t", "Read"))) } }
        open()
        until { there("edit_t") }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("edit_t").performClick()
        // Still on its way: both are there.
        until { rule.mainClock.advanceTimeByFrame(); there("thing_page") }
        assertEquals(true, there("edit_t"))
        rule.mainClock.autoAdvance = true
        until { there("thing_page") && !there("edit_t") }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        until { there("edit_t") && !there("thing_page") }
        assertEquals("Read", runBlocking { c.settings.settings.first() }.things.single().name)
    }
}
