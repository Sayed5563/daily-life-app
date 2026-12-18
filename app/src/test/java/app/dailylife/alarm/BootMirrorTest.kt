package app.dailylife.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.UserManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Place
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * R26: a device-protected copy of the next 36 hours of alarms lets reminders survive a restart that is not
 * followed by an unlock (Samsung's night-time auto restart). The clock is fixed at 13:00 on 20 March 2027.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class)
class BootMirrorTest {
    private val context = ApplicationProvider.getApplicationContext<TestApp>()
    private val container get() = context.container
    private val leeds = Place("Leeds", Coordinates(53.8008, -1.5491), ZoneId.of("Europe/London"))
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(context)
        runBlocking { container.settings.update { it.copy(place = leeds) } }
    }

    private fun scheduled() = shadowOf(alarmManager).scheduledAlarms
        .map { shadowOf(it.operation).requestCode to it.triggerAtMs }.sortedBy { it.first }

    private fun ms(s: String) = Instant.parse(s).toEpochMilli()

    /** What a restart does to alarms: all of them are gone. */
    private fun reboot() {
        shadowOf(alarmManager).scheduledAlarms.toList().forEach { alarmManager.cancel(it.operation!!) }
        assertEquals(0, shadowOf(alarmManager).scheduledAlarms.size)
    }

    private fun lockUser() = shadowOf(context.getSystemService(UserManager::class.java)).setUserUnlocked(false)

    @Test
    fun mirrorIsWrittenOnRescheduleAll() {
        runBlocking { AlarmScheduler(context, container).rescheduleAll() }
        val mirror = BootMirror(context).read()
        val now = ms("2027-03-20T13:00:00Z")
        // Every alarm that is set now is in the copy, and everything in it is within 36 hours.
        val armed = scheduled()
        armed.forEach { (code, at) -> assertTrue("$code at $at", mirror.any { it.code == code && it.at == at }) }
        assertTrue(mirror.all { it.at > now && it.at <= now + 36 * 3_600_000L })
        // It reaches past the next occurrence: Maghrib starts tonight (18:39) and tomorrow, and bedtime twice.
        assertEquals(2, mirror.count { it.code == 113 })
        assertEquals(listOf(ms("2027-03-20T23:00:00Z"), ms("2027-03-21T23:00:00Z")), mirror.filter { it.code == 120 }.map { it.at })
        // Fully rendered text, as the notification would show it.
        val fajrReminder = mirror.first { it.code == 101 }
        assertEquals(ms("2027-03-21T04:35:00Z"), fajrReminder.at) // Fajr 04:50 on the 21st
        assertEquals(AlarmScheduler.KIND_REMINDER, fajrReminder.kind)
        assertEquals("Fajr", fajrReminder.title)
        assertEquals("Fajr in 15 minutes", fajrReminder.text)
    }

    @Test
    fun lockedBootRearmsFromTheMirrorWithoutReadingSettings() {
        runBlocking { AlarmScheduler(context, container).rescheduleAll() }
        val before = scheduled()
        assertEquals(7, before.size)
        // Changed but not re-planned: a re-arm that read settings would move the reminders to 30 minutes.
        runBlocking { container.settings.update { it.copy(reminderMinutes = 30) } }
        reboot()
        lockUser()
        SystemEventsReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(before, scheduled())
    }

    @Test
    fun firingBeforeUnlockPostsTheMirroredTextAndArmsTheNextOne() {
        runBlocking { AlarmScheduler(context, container).rescheduleAll() }
        runBlocking { container.settings.update { it.copy(reminderMinutes = 30) } }
        reboot()
        lockUser()
        SystemEventsReceiver().onReceive(context, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))

        fun fire(code: Int) {
            val alarm = shadowOf(alarmManager).scheduledAlarms.first { shadowOf(it.operation).requestCode == code }
            AlarmReceiver().onReceive(context, shadowOf(alarm.operation).savedIntent)
        }
        fire(101)
        val n = notifications.getNotification(101)
        assertEquals("Fajr", n.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("Fajr in 15 minutes", n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(Notifications.CHANNEL_PRAYER, n.channelId)

        // Tonight's Maghrib start fires; tomorrow's is armed from the copy.
        fire(113)
        assertEquals(Notifications.CHANNEL_PRAYER, notifications.getNotification(113).channelId)
        val maghribs = BootMirror(context).read().filter { it.code == 113 }.map { it.at }.sorted()
        assertEquals(maghribs[1], scheduled().first { it.first == 113 }.second)
    }
}
