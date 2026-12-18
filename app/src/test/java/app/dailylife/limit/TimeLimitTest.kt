package app.dailylife.limit

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.media.AudioAttributes
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.Notifications
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import app.dailylife.core.settings.Lang
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = TodayTestApp::class)
class TimeLimitTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val container get() = context.container
    private val controller by lazy { TimeLimitController(context, container) }
    private val gaming = Templates.blocks(DayTemplate.STUDENT).first { it.kind == BlockKind.GAMING }

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(context)
    }

    private fun session() = runBlocking { container.settings.activeLimit.first() }
    private fun alarmAt(code: Int) = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .firstOrNull { shadowOf(it.operation).requestCode == code }?.triggerAtMs

    @Test
    fun startStoresSessionAndSchedulesEnd() {
        assertEquals(120, gaming.timeLimitMinutes)
        runBlocking { controller.start(gaming) }
        val s = session()!!
        assertEquals(container.clock.instant(), s.startedAt)
        assertEquals(s.startedAt.plusSeconds(120 * 60).toEpochMilli(), alarmAt(130))
        val running = shadowOf(context.getSystemService(NotificationManager::class.java)).getNotification(Notifications.ID_LIMIT_RUNNING)
        assertNotNull(running)
        assertTrue(running.extras.getBoolean("android.showChronometer"))
        assertTrue(running.extras.getBoolean("android.chronometerCountDown"))
    }

    @Test
    fun timeUpOffersOneExtension() {
        runBlocking { controller.start(gaming) }
        val first = session()!!
        fun show() = rule.setContent {
            DailyLifeTheme(Lang.EN) { TimeUpScreen("Gaming", 45, session()!!, onStop = {}, onExtend = { runBlocking { controller.extend() } }) }
        }
        show()
        rule.onNodeWithText("15 more minutes (once only)").assertIsDisplayed()
        rule.onNodeWithTag("limit_extend").performClick()
        rule.waitForIdle()
        assertTrue(session()!!.extended)
        assertEquals(first.startedAt.plusSeconds(135 * 60).toEpochMilli(), alarmAt(130))
        assertFalse(runBlocking { controller.extend() })
    }

    @Test
    fun extendedSessionNoLongerOffersExtension() {
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                TimeUpScreen("Gaming", 45, TimeLimitSession("b", container.clock.instant(), 120, extended = true), onStop = {}, onExtend = {})
            }
        }
        rule.onNodeWithTag("limit_extend").assertDoesNotExist()
        rule.onNodeWithTag("limit_stop").assertIsDisplayed()
    }

    @Test
    fun stopLogsRecordAndClearsSession() {
        runBlocking {
            container.settings.setActiveLimit(TimeLimitSession("g", container.clock.instant().minusSeconds(130 * 60), 120))
            container.settings.setLimitNotifiedEndsAt(container.clock.instant())
            controller.stop()
        }
        assertNull(session())
        assertNull(runBlocking { container.settings.limitNotifiedEndsAt.first() })
        val rec = runBlocking { container.logs.logs(LocalDate.of(2027, 3, 20), LocalDate.of(2027, 3, 20)).first().limits }.single().second
        assertEquals(130, rec.usedMinutes)
        assertEquals(10, rec.overtimeMinutes)
        assertEquals(null, alarmAt(130))
    }

    @Test
    fun startingWhileRunningLogsTheOldOne() {
        runBlocking {
            container.settings.setActiveLimit(TimeLimitSession("old", container.clock.instant().minusSeconds(600), 30))
            controller.start(gaming)
        }
        assertEquals(gaming.id, session()!!.blockId)
        assertEquals(1, runBlocking { container.logs.logs(LocalDate.of(2027, 3, 20), LocalDate.of(2027, 3, 20)).first().limits }.size)
    }

    @Test
    fun alarmSoundUsesAlarmStream() {
        assertEquals(AudioAttributes.USAGE_ALARM, AlarmSound.ATTRIBUTES.usage)
    }

    @Test
    fun timeUpNotificationHasFullScreenIntent() {
        Notifications.timeLimitUp(context, 130)
        val n = shadowOf(context.getSystemService(NotificationManager::class.java)).getNotification(130)
        assertNotNull(n.fullScreenIntent)
    }

    @Test
    fun timeUpActivityFinishesWithoutSession() {
        val activity = org.robolectric.Robolectric.buildActivity(TimeUpActivity::class.java).setup().get()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        rule.waitForIdle()
        Thread.sleep(300)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun todayShowsRemainingMinutesAndStopNow() {
        val c = container
        val vm = app.dailylife.today.TodayViewModel(c.settings, c.plan, c.logs, c.clock, app.dailylife.today.SystemChecks({ true }, { true }, { true }))
        val running = TimeLimitSession(gaming.id, c.clock.instant().minusSeconds(60 * 100), 120)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { app.dailylife.today.TodayScreen(vm, onSetCity = {}, activeLimit = running) }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("countdown")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("limit_left_${gaming.id}", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("20 min left", useUnmergedTree = true).assertExists()
    }
}
