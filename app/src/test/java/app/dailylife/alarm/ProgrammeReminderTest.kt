package app.dailylife.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.LevelDef
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeDay
import app.dailylife.core.programme.Text
import app.dailylife.core.programme.Topic
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class)
class ProgrammeReminderTest {
    private val context = ApplicationProvider.getApplicationContext<TestApp>()
    private val container get() = context.container
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms

    private fun t(s: String) = Text(s, "ع$s")

    private val programme = Programme(
        id = "p1", version = 1, topic = Topic.SLEEP, area = null, icon = null, days = 7,
        nightly = false, reminder = null, title = t("Sleep"), why = t("why"), badgeName = t("badge"),
        levels = Level.values().associateWith { LevelDef(t("target")) },
        dayList = (1..7).map { ProgrammeDay(t("task$it"), t("why$it"), t("tip$it")) },
    )

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(context)
    }

    private fun startRun(): String = runBlocking {
        container.programmes.start(programme, Level.EASY, true, LocalTime.of(20, 0)).getOrThrow().id
    }

    private fun fire(runId: String) = runBlocking {
        val intent = Intent(AlarmScheduler.ACTION_ALARM)
            .putExtra(AlarmScheduler.EXTRA_CODE, 201)
            .putExtra(AlarmScheduler.EXTRA_KIND, AlarmScheduler.KIND_PROGRAMME)
            .putExtra(AlarmScheduler.EXTRA_RUN, runId)
        AlarmReceiver().handle(context, intent)
    }

    private fun posted() = notifications.allNotifications

    @Test
    fun startingARunSchedulesItsReminder() {
        startRun()
        assertEquals(listOf(201), alarms.map { shadowOf(it.operation).requestCode }.filter { it in 201..203 })
    }

    @Test
    fun notifiesWhenNotDone() {
        val id = startRun()
        fire(id)
        val n = notifications.getNotification(150)
        assertEquals("Sleep", n.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Day 1 of 7: task1", n.extras.getString(android.app.Notification.EXTRA_TEXT))
        assertEquals(1, posted().size)
    }

    @Test
    fun silentWhenDone() {
        val id = startRun()
        runBlocking { container.programmes.setDone(id, true) }
        fire(id)
        assertTrue(posted().isEmpty())
        // Today is done, so the next reminder is tomorrow evening.
        val next = alarms.single { shadowOf(it.operation).requestCode == 201 }.triggerAtMs
        assertEquals(java.time.Instant.parse("2027-03-21T20:00:00Z").toEpochMilli(), next)
    }

    @Test
    fun postedReminderGoesWhenTheDayIsDone() {
        val id = startRun()
        fire(id)
        assertEquals(1, posted().size)
        runBlocking { container.programmes.setDone(id, true) }
        assertTrue(posted().isEmpty())
    }

    @Test
    fun postedReminderGoesWhenTheRunStops() {
        val id = startRun()
        fire(id)
        assertEquals(1, posted().size)
        runBlocking { container.programmes.stop(id) }
        assertTrue(posted().isEmpty())
    }

    @Test
    fun silentWhenStopped() {
        val id = startRun()
        runBlocking { container.programmes.stop(id) }
        fire(id)
        assertTrue(posted().isEmpty())
        assertTrue(alarms.none { shadowOf(it.operation).requestCode in 201..203 })
    }

    @Test
    fun silentBeforeTheRunBegins() {
        val id = runBlocking { container.programmes.start(programme, Level.EASY, false, LocalTime.of(20, 0)).getOrThrow().id }
        fire(id)
        assertTrue(posted().isEmpty())
    }
}
