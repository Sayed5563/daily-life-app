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
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.Instant
import app.dailylife.core.things.Thing
import kotlinx.coroutines.flow.first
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
class ThingReminderTest {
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

    private val everyDay = DayOfWeek.entries.toSet()
    private fun things(vararg t: Thing) = runBlocking {
        container.settings.update { it.copy(things = t.toList()) }
        AlarmScheduler(context, container).rescheduleAll()
    }

    private fun armed() = alarms.singleOrNull { shadowOf(it.operation).requestCode == 160 }?.triggerAtMs?.let(Instant::ofEpochMilli)

    private fun fire(at: String) = runBlocking {
        val intent = Intent(AlarmScheduler.ACTION_ALARM).putExtra(AlarmScheduler.EXTRA_CODE, 160)
            .putExtra(AlarmScheduler.EXTRA_KIND, AlarmScheduler.KIND_THING).putExtra(AlarmScheduler.EXTRA_AT, Instant.parse(at).toEpochMilli())
        AlarmReceiver().handle(context, intent)
    }

    private fun posted() = notifications.allNotifications.map { it.extras.getString(android.app.Notification.EXTRA_TITLE) to it.extras.getString(android.app.Notification.EXTRA_TEXT) }

    @Test
    fun aProgrammeStillRunningNoLongerReminds() {
        runBlocking { container.programmes.start(programme, Level.EASY, true, LocalTime.of(20, 0)).getOrThrow() }
        assertTrue(alarms.none { shadowOf(it.operation).requestCode in 201..203 })
        assertEquals(null, armed())
        // Its progress is kept.
        assertEquals(1, runBlocking { container.programmes.active().first() }.size)
    }

    @Test
    fun theNextSetTimeIsArmedAndAnyTimeNever() {
        things(Thing("any", "Read"))
        assertEquals(null, armed())
        things(Thing("any", "Read"), Thing("late", "Call home", LocalTime.of(20, 0), everyDay), Thing("gym", "Gym", LocalTime.of(17, 0), everyDay))
        assertEquals(Instant.parse("2027-03-20T17:00:00Z"), armed())
        assertEquals(listOf("Gym", "Call home"), BootMirror(context).read().filter { it.kind == "thing" }.take(2).map { it.title })
        things()
        assertEquals("deleted: no reminder left behind", null, armed())
        assertTrue(BootMirror(context).read().none { it.kind == "thing" })
    }

    @Test
    fun oneReminderForEverythingAtThatTime() {
        things(Thing("a", "Gym", LocalTime.of(17, 0)), Thing("b", "Read", LocalTime.of(17, 0)), Thing("c", "Shop", LocalTime.of(18, 0)))
        fire("2027-03-20T17:00:00Z")
        assertEquals(listOf("Gym, Read" to "It's time"), posted())
    }

    @Test
    fun whatIsDoneStaysQuiet() {
        things(Thing("a", "Gym", LocalTime.of(17, 0)))
        runBlocking { container.plan.setBlockDone(LocalDate.of(2027, 3, 20), "a", true) }
        fire("2027-03-20T17:00:00Z")
        assertTrue(posted().isEmpty())
        // The next day it is due again.
        fire("2027-03-21T17:00:00Z")
        assertEquals(1, posted().size)
    }

    @Test
    fun beforeTheFirstUnlockTheCopySpeaks() {
        Notifications.mirrored(context, MirroredAlarm(0, AlarmScheduler.KIND_THING, 160, null, "Gym", "It's time"))
        assertEquals(Notifications.CHANNEL_THING, notifications.allNotifications.single().channelId)
    }
}
