package app.dailylife.focus

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.dailylife.HANG_GUARD_MS
import app.dailylife.alarm.AlarmReceiver
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.core.focus.FocusBlocks
import app.dailylife.core.focus.FocusPhase
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.things.Thing
import app.dailylife.me.settings.FeatureSwitch
import app.dailylife.ui.theme.DailyLifeTheme
import app.dailylife.wake.WakeTestApp
import java.io.File
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class, qualifiers = "w412dp-h2400dp")
class FocusAppTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private val c get() = app.container
    private val focus get() = c.focus
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @Before fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(app)
        runBlocking {
            c.settings.update {
                it.copy(things = listOf(Thing("study", "Study", focus = FocusPlan(false, 60, FocusBlocks(50, 10, 20, 4))), Thing("phone", "Phone", focus = FocusPlan(true, 30))))
            }
        }
    }

    @After fun tearDown() = c.db.close()

    private fun armed() = alarms.singleOrNull { shadowOf(it.operation).requestCode == AlarmScheduler.CODE_FOCUS }?.triggerAtMs?.let(Instant::ofEpochMilli)
    private fun posted(id: Int) = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(id)?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    private fun ring() = runBlocking {
        val a = alarms.single { shadowOf(it.operation).requestCode == AlarmScheduler.CODE_FOCUS }
        app.time = Instant.ofEpochMilli(a.triggerAtMs)
        AlarmReceiver().handle(app, shadowOf(a.operation).savedIntent)
    }
    private fun minutes(thing: String) = focus.state.value.run { spent(thing, day(app.time, app.clock.zone), app.time, app.clock.zone).toMinutes() }

    @Test fun aBlockEndsInABreakAndTheBreakIsTold() = runBlocking {
        val start = app.time
        focus.start("study")
        assertEquals(start + Duration.ofMinutes(50), armed())
        assertEquals("Focusing", posted(Notifications.ID_FOCUS_RUNNING))
        ring()
        assertEquals(FocusPhase.BREAK, focus.state.value.run!!.phase)
        assertEquals("Well done. Break for 10 min.", posted(Notifications.ID_FOCUS_SAYS))
        assertEquals(50L, minutes("study"))
        ring()
        assertEquals("The break is over. Ready for the next block?", posted(Notifications.ID_FOCUS_SAYS))
        assertNull(armed())
        focus.start("study")
        assertNull(posted(Notifications.ID_FOCUS_SAYS))
        app.time += Duration.ofMinutes(20)
        focus.done()
        assertEquals(70L, minutes("study"))
        // The goal is reached, so it is ticked on Today as well.
        assertTrue("study" in c.plan.doneBlockIds(focus.state.value.day(app.time, app.clock.zone)).first())
        assertNull(posted(Notifications.ID_FOCUS_RUNNING))
        assertNull(armed())
    }

    @Test fun aClockWithoutAnEndAsksAndThenStops() = runBlocking {
        focus.start("phone")
        ring()
        assertEquals("2 hours. Are you still doing this?", posted(Notifications.ID_FOCUS_SAYS))
        assertEquals(FocusPhase.FREE, focus.state.value.run!!.phase)
        ring()
        assertNull(focus.state.value.run)
        assertEquals("Nobody answered, so the clock stopped.", posted(Notifications.ID_FOCUS_SAYS))
        assertEquals(120L, minutes("phone"))
    }

    @Test fun itLivesThroughARestart() = runBlocking {
        focus.start("study")
        app.time += Duration.ofMinutes(10)
        focus.pause()
        app.time += Duration.ofMinutes(30)
        val again = FocusTracker(app, c, File(app.filesDir, FocusTracker.FILE))
        assertEquals(focus.state.value, again.state.value)
        assertEquals(FocusPhase.PAUSED, again.state.value.run!!.phase)
        focus.resume()
        assertEquals(app.time + Duration.ofMinutes(40), armed())
        app.time += Duration.ofHours(3)
        AlarmScheduler(app, c).rescheduleAll()
        // Its end passed while the phone was off: told at once.
        assertEquals(app.time, armed())
        ring()
        assertEquals(50L, minutes("study"))
        File(app.filesDir, FocusTracker.FILE).writeText("damaged")
        assertNull(FocusTracker(app, c, File(app.filesDir, FocusTracker.FILE)).state.value.run)
    }

    @Test fun hidingItEndsWhatRuns() = runBlocking {
        focus.start("study")
        app.time += Duration.ofMinutes(5)
        assertTrue(FeatureSwitch(app, c).hide(Feature.FOCUS))
        assertNull(focus.state.value.run)
        assertNull(armed())
        assertEquals(5L, minutes("study"))
        assertFalse(c.settings.settings.first().shows(Feature.FOCUS))
    }

    @Test fun thePageStartsPausesAndFinishes() {
        rule.setContent { DailyLifeTheme(Lang.EN) { Column { FocusPage(c, {}, {}) } } }
        fun until(ok: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { ok() }
        fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), true).fetchSemanticsNodes().isNotEmpty()
        fun press(tag: String) { until { there(tag) }; rule.onNodeWithTag(tag).performClick() }
        press("focus_start_study")
        until { there("focus_pause") }
        val clock = rule.onNodeWithTag("focus_clock").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)!!.joinToString()
        assertEquals("50:00", clock)
        press("focus_pause")
        press("focus_resume")
        press("focus_to_break")
        press("focus_longer")
        press("focus_finish")
        until { !there("focus_run") }
        assertNull(focus.state.value.run)
    }
}
