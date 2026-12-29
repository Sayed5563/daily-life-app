package app.dailylife.today

import android.Manifest
import android.content.Context
import android.location.LocationManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.alarm.Notifications
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.PrayerMark
import app.dailylife.core.things.Thing
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.save.saveDesign
import app.dailylife.save.savedDesign
import app.dailylife.save.lookPrefs
import app.dailylife.ui.motion.PageSpeed
import app.dailylife.ui.motion.SmoothLog
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.nav.RouteRequest
import app.dailylife.ui.theme.Backdrop
import app.dailylife.ui.theme.DailyLifeTheme
import app.dailylife.ui.theme.Design
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Sunday evening; tomorrow is a day with a run. */
class SundayTestApp : TodayTestApp() {
    override val clock: Clock = Clock.fixed(Instant.parse("2027-03-21T20:00:00Z"), ZoneId.of("Europe/London"))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp", application = SundayTestApp::class)
class WeekAndAheadTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = rule.activity.application as DailyLifeApp
    private val c get() = app.container
    private val zone = TimeZone.getDefault()

    @Before fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
    @After fun tearDown() { c.live.clear(); c.live.flush(); TimeZone.setDefault(zone) }

    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); what() }
    private var request by mutableStateOf<RouteRequest?>(null)
    private fun open(route: String? = null) {
        request = route?.let { RouteRequest(it) }
        rule.setContent { DailyLifeTheme(Lang.EN) { AppNav(request) } }
    }

    private fun mark(vararg days: String) = runBlocking { days.forEach { c.logs.markPrayer(PrayerMark(LocalDate.parse(it), PrayerSlot.FAJR, true)) } }

    @Test fun onSundayTheWeekIsOnTodayAndOpens() {
        mark("2027-03-15", "2027-03-16", "2027-03-10")
        open()
        until { there("week_row") }
        rule.onNodeWithTag("week_row_text", useUnmergedTree = true).assertTextContains("2 of 21", substring = true)
        rule.onNodeWithTag("week_row").performScrollTo().performClick()
        until { there("wk_prayers_vs") }
        rule.onNodeWithTag("wk_prayers_vs", useUnmergedTree = true).assertTextContains("1 more than the week before")
        assertEquals(false, there("week_newer"))
        rule.onNodeWithTag("week_older").performClick()
        until { there("week_newer") && !there("wk_prayers_vs") }
        // Two weeks ago there is nothing at all.
        rule.onNodeWithTag("week_older").performClick()
        until { there("week_none") }
    }

    @Test fun hiddenOrEmptyTheWeekStaysAway() {
        mark("2027-03-15")
        runBlocking { c.settings.update { it.copy(hidden = setOf(Feature.TODAY_WEEK)) } }
        open()
        until { there("next_alarm") }
        assertEquals(false, there("week_row"))
    }

    @Test fun aTapOnATimeSetsOneAlarmAndTheCardIsDone() {
        open(Notifications.ROUTE_WAKE)
        until { there("wake_ideas") }
        assertEquals("nothing is set by itself", 0, c.wake.alarms.value.size)
        rule.onNodeWithTag("idea_SUNRISE").performClick()
        until { !there("wake_ideas") }
        val a = c.wake.alarms.value.single()
        assertEquals(true, a.on && a.once && a.name == "Before sunrise")
        assertEquals(LocalDate.of(2027, 3, 22), c.wake.next()!!.second.atZone(ZoneId.of("Europe/London")).toLocalDate())
    }

    @Test fun anEarlyAlarmMakesTheOfferNeedless() {
        c.wake.save(WakeAlarm(0, LocalTime.of(5, 0)))
        open(Notifications.ROUTE_WAKE)
        until { there("wake_list") }
        rule.waitForIdle()
        assertEquals(false, there("wake_ideas"))
    }

    @Test fun focusFromTheHomeScreenStartsTheOnlyGoalOnce() {
        runBlocking { c.settings.update { it.copy(things = listOf(Thing("g", "Study", focus = FocusPlan(false, 60)), Thing("l", "Phone", focus = FocusPlan(true, 60)))) } }
        open(Notifications.ROUTE_FOCUS_START)
        until { c.focus.state.value.run?.thing == "g" }
        until { there("focus_run") }
        runBlocking { c.focus.done() }
        // The pages are built anew, as after a change of language: the same request does nothing more.
        assertEquals(true, request!!.done)
        assertNull(c.focus.state.value.run)
    }

    @Test fun aRunThatIsNotForTodayDoesNotStart() {
        ready()
        open(Notifications.ROUTE_RUN_START)
        until { there("run_start") }
        rule.waitForIdle()
        assertNull(c.live.state.value)
    }

    private fun ready() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    /** Saturday, 13:00, a run day. */
    @Config(application = TodayTestApp::class)
    @Test fun todaysRunStartsFromTheHomeScreen() {
        ready()
        open(Notifications.ROUTE_RUN_START)
        until { c.live.state.value != null }
        assertNotNull(c.live.state.value)
    }

    @Config(application = TodayTestApp::class)
    @Test fun withoutTheLocationTheRunWaits() {
        open(Notifications.ROUTE_RUN_START)
        until { there("run_problem") }
        rule.waitForIdle()
        assertNull(c.live.state.value)
    }

    @Config(application = TodayTestApp::class)
    @Test fun aRunAtItsUsualTimeSaysWhatItClashesWith() {
        runBlocking { c.runs.change { it.choices.copy(time = "18:15") } }
        open()
        until { there("run_row_text") }
        until { runCatching { rule.onNodeWithTag("run_row_text", useUnmergedTree = true).assertTextContains("At 18:15 · Clashes, look at Training", substring = true) }.isSuccess }
        rule.onNodeWithTag("run_row").performScrollTo().performClick()
        until { there("run_clash") }
        rule.onNodeWithTag("run_clash").assertTextContains("Dhuhr", substring = true)
        rule.onNodeWithTag("run_clash").assertTextContains("Nothing is in the way from", substring = true)
        runBlocking { c.runs.change { it.choices.copy(time = "15:00") } }
        until { !there("run_clash") }
    }

    @Test fun theStillLightOfBeforeBecomesTheOneThatFollowsTheDay() {
        assertEquals(Backdrop.TIME, app.savedDesign().backdrop)
        app.lookPrefs.edit().putString("backdrop", "GLOW").commit()
        assertEquals(Backdrop.TIME, app.savedDesign().backdrop)
        app.lookPrefs.edit().putString("backdrop", "PLAIN").commit()
        assertEquals("a choice stays", Backdrop.PLAIN, app.savedDesign().backdrop)
        app.saveDesign(Design(backdrop = Backdrop.GLOW))
        assertEquals("chosen now, it is meant", Backdrop.GLOW, app.savedDesign().backdrop)
    }

    @Test fun framesAreCountedForTheirPage() {
        val ms = 1_000_000L
        val log = SmoothLog()
        log.frame(0, 10 * ms, true)
        log.page("today", 100 * ms)
        log.frame(90 * ms, 99 * ms, true)
        log.frame(110 * ms, 40 * ms, true)
        log.frame(200 * ms, 8 * ms, false)
        log.frame(700 * ms, 8 * ms, false)
        val want = listOf(PageSpeed("today", true, 2, 1, 40), PageSpeed("today", false, 1, 0, 8))
        assertEquals(want, log.all())
        val again = SmoothLog().apply { add(log.text()); add("nonsense\na|b|c|d|e\n") }
        assertEquals(want, again.all())
        again.add(log.text())
        assertEquals(4, again.all().first().frames)
    }
}
