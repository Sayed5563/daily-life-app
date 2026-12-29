package app.dailylife.me

import app.dailylife.ui.theme.Paint
import app.dailylife.ui.theme.Edges
import app.dailylife.ui.theme.Design
import app.dailylife.ui.theme.BigCard
import app.dailylife.ui.theme.Backdrop
import app.dailylife.ui.theme.Accent
import app.dailylife.save.savedDesign
import app.dailylife.me.settings.LookScreen
import android.Manifest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.HANG_GUARD_MS
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Place
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.Thing
import app.dailylife.core.wake.QuietHours
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeProfile
import app.dailylife.limit.TimeLimitController
import app.dailylife.me.settings.CannotHide
import app.dailylife.me.settings.FeatureSwitch
import app.dailylife.me.settings.FeaturesScreen
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.theme.DailyLifeTheme
import app.dailylife.wake.WakeTestApp
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** Show or hide features: hiding turns off what acts by itself, keeps the data, and never touches the alarm. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class, qualifiers = "w412dp-h2400dp")
class FeaturesTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private val c get() = app.container
    private val switch by lazy { FeatureSwitch(app, c) }
    private fun settings() = runBlocking { c.settings.settings.first() }
    private val daily = DayOfWeek.entries.toSet()

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    // The database, in memory, stays open: the pages are taken down after this and may still be reading it.
    @After fun tearDown() { c.live.clear(); c.live.flush() }

    private fun until(ok: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { ok() }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), true).fetchSemanticsNodes().isNotEmpty()

    @Test fun hidingProfilesAndQuietHoursLetsEveryAlarmRing() = runBlocking {
        val a = WakeAlarm(1, LocalTime.of(6, 0), "Six", daily)
        c.wake.save(a.copy(id = 0))
        c.wake.setRules { it.copy(profiles = listOf(WakeProfile("h", "Holiday", emptySet())), activeProfile = "h", quiet = QuietHours(on = true)) }
        assertNull(c.wake.next())
        switch.hide(Feature.PROFILES)
        switch.hide(Feature.QUIET_HOURS)
        assertNotNull(c.wake.next())
        // The profile itself is kept.
        assertEquals("Holiday", c.wake.settings.rules.value.profiles.single().name)
        switch.show(Feature.PROFILES)
        assertNull("it stays off", c.wake.settings.rules.value.activeProfile)
    }

    @Test fun whatRingsOrBlocksIsTurnedOff() = runBlocking {
        c.settings.update {
            it.copy(gamingClosed = true, gamingApps = setOf("g"), lock = it.lock.copy(enabled = true, bedtime = LocalTime.of(1, 0), wake = LocalTime.of(5, 0)), things = listOf(Thing("t", "Water", LocalTime.of(23, 0), daily)))
        }
        AlarmScheduler(app, c).rescheduleAll()
        val manager = shadowOf(app.getSystemService(android.app.AlarmManager::class.java))
        fun reminder() = manager.scheduledAlarms.any { shadowOf(it.operation).requestCode == 160 }
        assertTrue(reminder())
        assertTrue(switch.hide(Feature.THINGS))
        assertFalse(reminder())
        assertEquals("kept", "Water", settings().things.single().name)
        TimeLimitController(app, c).startGaming()
        assertEquals(GamingBudget.ID, c.settings.activeLimit.first()!!.blockId)
        assertTrue(switch.hide(Feature.GAMING))
        assertNull(c.settings.activeLimit.first())
        assertFalse(settings().gamingClosed)
        assertEquals(setOf("g"), settings().gamingApps)
        assertTrue(switch.hide(Feature.NIGHT_LOCK))
        assertFalse(settings().lock.enabled)
        c.wake.startTimer(Duration.ofMinutes(5), "Tea")
        assertTrue(switch.hide(Feature.TIMER))
        assertTrue(c.wake.alarms.value.none { it.timer })
        assertTrue(switch.hide(Feature.QR_TASK))
        assertFalse(c.wake.settings.look.value.qr)
        switch.show(Feature.THINGS)
        assertTrue(reminder())
    }

    @Test fun notInTheMiddleOfARunNorAtNightWhileTheLockIsOn() = runBlocking {
        c.live.start(StarterPlan.free(15), listOf(null, null, null))
        assertEquals(CannotHide.RUN_GOING_ON, switch.cannot(Feature.RUNNING))
        assertFalse(switch.hide(Feature.RUNNING))
        assertTrue(settings().shows(Feature.RUNNING))
        c.settings.update { it.copy(lock = it.lock.copy(enabled = true, bedtime = LocalTime.of(21, 0), wake = LocalTime.of(6, 0))) }
        assertFalse(switch.hide(Feature.NIGHT_LOCK))
        assertTrue(settings().lock.enabled)
    }

    @Test fun thePageAsksFirstAndSaysWhatStops() {
        rule.setContent { DailyLifeTheme(Lang.EN) { FeaturesScreen(c) {} } }
        until { there("feature_MEALS") }
        Feature.entries.forEach { rule.onNodeWithTag("feature_${it.name}").assertExists() }
        rule.onNodeWithTag("feature_GAMING").performScrollTo().performClick()
        until { there("feature_what") }
        rule.onNodeWithTag("feature_no").performClick()
        assertTrue(settings().shows(Feature.GAMING))
        rule.onNodeWithTag("feature_GAMING").performClick()
        until { there("feature_yes") }
        rule.onNodeWithTag("feature_yes").performClick()
        until { !settings().shows(Feature.GAMING) }
        // Nothing acts by itself here, so there is nothing to ask.
        rule.onNodeWithTag("feature_MEALS").performScrollTo().performClick()
        until { !settings().shows(Feature.MEALS) }
    }

    @Test fun todaySaysWhichAlarmWillNotRingAndShowsTheOneThatWill() {
        runBlocking { c.settings.update { it.copy(setupDone = true, place = Place("Leeds", Coordinates(53.8, -1.55), ZoneId.of("Europe/London"))) } }
        c.wake.save(WakeAlarm(0, LocalTime.of(6, 0), "Six", daily))
        c.wake.save(WakeAlarm(0, LocalTime.of(9, 0), "Nine", daily))
        rule.setContent { DailyLifeTheme(Lang.EN) { AppNav(null) } }
        val six = c.wake.alarms.value.single { it.name == "Six" }.id
        until { there("next_alarm") }
        assertFalse(there("today_skip_$six"))
        c.wake.setRules { it.copy(quiet = QuietHours(on = true, from = LocalTime.of(22, 0), to = LocalTime.of(7, 0))) }
        until { there("today_skip_$six") }
        until { rule.onAllNodes(androidx.compose.ui.test.hasText("Nine", substring = true), true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("Nine", c.wake.next()!!.first.name)
    }

    @Test fun theLinesOnTodayCanBeHiddenButNeverThatAnAlarmIsSkipped() {
        runBlocking { c.settings.update { it.copy(setupDone = true, place = Place("Leeds", Coordinates(53.8, -1.55), ZoneId.of("Europe/London"))) } }
        c.wake.save(WakeAlarm(0, LocalTime.of(6, 0), "Six", daily))
        rule.setContent { DailyLifeTheme(Lang.EN) { AppNav(null) } }
        listOf("tab_run", "morning", "next_alarm", "meals_card", "run_row").forEach { tag -> try { until { there(tag) } } catch (e: Throwable) { throw AssertionError("$tag never came", e) } }
        runBlocking { switch.hide(Feature.TODAY_ALARM) }
        until { !there("next_alarm") && there("meals_card") && there("run_row") }
        runBlocking { switch.hide(Feature.TODAY_MEALS); switch.hide(Feature.TODAY_RUN) }
        until { !there("morning") }
        listOf("tab_meals", "tab_run").forEach { rule.onNodeWithTag(it).assertExists() }
        assertNotNull("it still rings", c.wake.next())
        c.wake.setRules { it.copy(quiet = QuietHours(on = true)) }
        until { there("today_skip_${c.wake.alarms.value.single().id}") }
        runBlocking { switch.show(Feature.TODAY_ALARM) }
        until { there("next_alarm") }
    }

    @Test fun aColourIsUsedAtOnceAndKept() {
        rule.setContent { DailyLifeTheme(Lang.EN) { LookScreen {} } }
        until { there("paint_BLUE") }
        listOf("paint_BLUE", "backdrop_PURE", "big_TWO", "edges_SOFT").forEach { rule.onNodeWithTag(it).performScrollTo().performClick(); rule.waitForIdle() }
        val want = Design(Paint.BLUE, Backdrop.PURE, BigCard.TWO, Edges.SOFT)
        assertEquals(want, app.savedDesign())
        assertEquals(Paint.BLUE.light, Accent)
        rule.onNodeWithTag("look_reset").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(Design(), app.savedDesign())
        assertFalse(there("look_reset"))
    }

    @Test fun theBarAndTodayFollow() {
        runBlocking { c.settings.update { it.copy(setupDone = true, place = Place("Leeds", Coordinates(53.8, -1.55), ZoneId.of("Europe/London"))) } }
        rule.setContent { DailyLifeTheme(Lang.EN) { AppNav(null) } }
        until { there("morning") && there("meals_card") && there("run_row") }
        runBlocking { switch.hide(Feature.MEALS); switch.hide(Feature.RUNNING); switch.hide(Feature.THINGS); switch.hide(Feature.GAMING) }
        until { !there("meals_card") && !there("run_row") && !there("my_things") && !there("gaming") }
        listOf("tab_meals", "tab_run").forEach { rule.onNodeWithTag(it).assertDoesNotExist() }
        rule.onNodeWithTag("next_alarm").assertExists()
    }
}
