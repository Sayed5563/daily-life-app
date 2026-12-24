package app.dailylife.alarm

import app.dailylife.HANG_GUARD_MS
import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.alarm.AlarmPlanner
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.LockOffEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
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
class AlarmSchedulerTest {
    private val context = ApplicationProvider.getApplicationContext<TestApp>()
    private val container get() = context.container
    private val leeds = Place("Leeds", Coordinates(53.8008, -1.5491), ZoneId.of("Europe/London"))
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(context)
        runBlocking { container.settings.update { it.copy(place = leeds) } }
    }

    private fun scheduled() = shadowOf(alarmManager).scheduledAlarms.map { shadowOf(it.operation).requestCode to it.triggerAtMs }

    private fun expectedPlan(): List<Pair<Int, Long>> = runBlocking {
        val s = container.settings.settings.first()
        val now = ZonedDateTime.now(container.clock)
        fun day(d: LocalDate) = PrayerSchedule.day(d, leeds.coordinates, leeds.zone, s.nudges, s.highLat)
        AlarmPlanner.plan(now, day(now.toLocalDate()), day(now.toLocalDate().plusDays(1)), s.reminderMinutes, s.lock, null)
            .map { it.requestCode to it.at.toInstant().toEpochMilli() }
    }

    @Test
    fun schedulesPlannerAlarmsExactly() {
        runBlocking { AlarmScheduler(context, container).rescheduleAll() }
        val expected = expectedPlan()
        assertEquals(7, expected.size)
        assertEquals(expected.sortedBy { it.first }, scheduled().sortedBy { it.first })
        assertTrue(shadowOf(alarmManager).scheduledAlarms.all { it.allowWhileIdle && it.type == AlarmManager.RTC_WAKEUP && it.windowLengthMs == 0L })
    }

    @Test
    fun failingProgrammeSourceStillArmsPrayerAlarms() {
        runBlocking { AlarmScheduler(context, container) { error("database is gone") }.rescheduleAll() }
        assertEquals(expectedPlan().sortedBy { it.first }, scheduled().sortedBy { it.first })
    }

    @Test
    fun reschedulingTwiceKeepsOneAlarmPerCode() {
        runBlocking {
            AlarmScheduler(context, container).rescheduleAll()
            AlarmScheduler(context, container).rescheduleAll()
        }
        assertEquals(7, scheduled().size)
    }

    @Test
    fun noPlaceMeansNoPrayerAlarmsButBedtimeStays() {
        runBlocking {
            container.settings.update { it.copy(place = null) }
            AlarmScheduler(context, container).rescheduleAll()
        }
        assertEquals(listOf(120), scheduled().map { it.first })
    }

    @Test
    fun activeTimeLimitUsesAlarmClock() {
        runBlocking {
            container.settings.setActiveLimit(
                app.dailylife.core.limit.TimeLimitSession("b1", container.clock.instant(), 30),
            )
            AlarmScheduler(context, container).rescheduleAll()
        }
        val limit = shadowOf(alarmManager).scheduledAlarms.single { shadowOf(it.operation).requestCode == 130 }
        assertEquals(container.clock.instant().plusSeconds(30 * 60).toEpochMilli(), limit.triggerAtMs)
        assertTrue(limit.showIntent != null)
    }

    @Test
    @Config(sdk = [31])
    fun fallsBackToInexactWindowWhenExactAlarmsNotAllowed() {
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        runBlocking { AlarmScheduler(context, container).rescheduleAll() }
        val alarms = shadowOf(alarmManager).scheduledAlarms
        assertEquals(7, alarms.size)
        assertTrue(alarms.all { it.allowWhileIdle && it.windowLengthMs == -1L })
    }

    private fun expiredSession() = app.dailylife.core.limit.TimeLimitSession(
        "b1", container.clock.instant().minusSeconds(2 * 3600), 30,
    )

    private fun has130() = scheduled().any { it.first == 130 }

    @Test
    fun announcedTimeLimitEndDoesNotRefire() {
        runBlocking {
            container.settings.setActiveLimit(expiredSession())
            AlarmScheduler(context, container).rescheduleAll()
        }
        assertTrue("overdue never-announced end still fires once", has130())
        runBlocking {
            AlarmReceiver().handle(context, alarmIntent(130, "limit"))
            AlarmScheduler(context, container).rescheduleAll()
        }
        assertEquals("limit", notifications.getNotification(130).channelId)
        assertTrue(!has130())
    }

    @Test
    fun extensionReArmsTimeLimitEnd() {
        runBlocking {
            container.settings.setActiveLimit(expiredSession())
            AlarmReceiver().handle(context, alarmIntent(130, "limit"))
            container.settings.setActiveLimit(expiredSession().extend())
            AlarmScheduler(context, container).rescheduleAll()
        }
        assertTrue(has130())
    }

    private fun alarmIntent(code: Int, kind: String, slot: String? = null) =
        Intent(context, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_ALARM)
            .putExtra(AlarmScheduler.EXTRA_CODE, code).putExtra(AlarmScheduler.EXTRA_KIND, kind)
            .apply { if (slot != null) putExtra(AlarmScheduler.EXTRA_SLOT, slot) }

    @Test
    fun prayerStartPostsNotification() {
        runBlocking { AlarmReceiver().handle(context, alarmIntent(113, "start", "MAGHRIB_ISHA")) }
        val n = notifications.getNotification(113)
        assertEquals("prayer", n.channelId)
        assertEquals("Maghrib & Isha", shadowOf(n).contentTitle.toString())
    }

    @Test
    fun prayerReminderTextNamesSlotAndMinutes() {
        runBlocking { AlarmReceiver().handle(context, alarmIntent(103, "reminder", "MAGHRIB_ISHA")) }
        assertEquals("Maghrib & Isha in 15 minutes", shadowOf(notifications.getNotification(103)).contentText.toString())
    }

    @Test
    fun noNotificationWithoutPermission() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { AlarmReceiver().handle(context, alarmIntent(113, "start", "MAGHRIB_ISHA")) }
        assertEquals(0, notifications.allNotifications.size)
    }

    @Test
    fun receiverReschedulesAfterHandling() {
        val receiver = AlarmReceiver()
        receiver.onReceive(context, alarmIntent(113, "start", "MAGHRIB_ISHA"))
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (scheduled().size != 7 && System.currentTimeMillis() < deadline) Thread.sleep(50)
        assertEquals(7, scheduled().size)
    }

    private fun setLockService(value: String?) =
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, value)

    @Test
    fun bedtimeWarnsWhenLockServiceOff() {
        setLockService(null)
        runBlocking { AlarmReceiver().handle(context, alarmIntent(120, "bedtime")) }
        assertEquals("bedtime", notifications.getNotification(120).channelId)
        assertEquals("warning", notifications.getNotification(Notifications.ID_LOCK_OFF_WARNING).channelId)
        val logs = runBlocking { container.logs.logs(LocalDate.of(2027, 3, 20), LocalDate.of(2027, 3, 20)).first() }
        assertEquals(listOf(LockOffEvent(container.clock.instant())), logs.lockOff)
    }

    @Test
    fun bedtimeDoesNotWarnWhenLockServiceOn() {
        setLockService("app.dailylife/.lock.LockService")
        runBlocking { AlarmReceiver().handle(context, alarmIntent(120, "bedtime")) }
        assertEquals(null, notifications.getNotification(Notifications.ID_LOCK_OFF_WARNING))
    }

    @Test
    fun timeLimitEndPostsOnLimitChannel() {
        runBlocking { container.settings.setActiveLimit(app.dailylife.core.limit.TimeLimitSession("g", container.clock.instant().minusSeconds(3600), 60)) }
        runBlocking { AlarmReceiver().handle(context, alarmIntent(130, "limit")) }
        assertEquals("limit", notifications.getNotification(130).channelId)
    }

    private fun systemEvent(action: String) {
        SystemEventsReceiver().onReceive(context, Intent(action))
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (scheduled().size != 7 && System.currentTimeMillis() < deadline) Thread.sleep(50)
    }

    @Test
    fun bootCompletedReschedulesAllAlarms() {
        systemEvent(Intent.ACTION_BOOT_COMPLETED)
        assertEquals(7, scheduled().size)
    }

    @Test
    fun timeZoneChangeReschedules() {
        systemEvent(Intent.ACTION_TIMEZONE_CHANGED)
        assertEquals(7, scheduled().size)
    }

    @Test
    fun timeChangeReschedules() {
        systemEvent(Intent.ACTION_TIME_CHANGED)
        assertEquals(7, scheduled().size)
    }

    @Test
    fun packageReplacedReschedules() {
        systemEvent(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertEquals(7, scheduled().size)
    }

    // R24: a zone change that no longer matches the city raises a notice; no city is changed.

    private fun zoneNotice() = runBlocking { container.settings.zoneChangedNotice.first() }

    private fun withDefaultZone(id: String, block: () -> Unit) {
        val old = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(id))
        try { block() } finally { java.util.TimeZone.setDefault(old) }
    }

    private fun awaitNotice(expected: Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (zoneNotice() != expected && System.currentTimeMillis() < deadline) Thread.sleep(50)
    }

    @Test
    fun zoneChangeAwayFromTheCityRaisesTheNotice() = withDefaultZone("Asia/Baghdad") {
        assertEquals(false, zoneNotice())
        systemEvent(Intent.ACTION_TIMEZONE_CHANGED)
        awaitNotice(true)
        assertEquals(true, zoneNotice())
        assertEquals(leeds, runBlocking { container.settings.settings.first().place })
    }

    @Test
    fun zoneChangeToTheSameRulesRaisesNoNotice() = withDefaultZone("GB") {
        systemEvent(Intent.ACTION_TIMEZONE_CHANGED)
        Thread.sleep(300)
        assertEquals(false, zoneNotice())
    }
}
