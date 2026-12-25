package app.dailylife.wake

import app.dailylife.TestBase
import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.UserManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.adhan.AdhanFile
import app.dailylife.alarm.AlarmReceiver
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.alarm.SystemEventsReceiver
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.limit.AlarmPlayer
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowMediaPlayer

/** 20 March 2027 is a Saturday; the clock starts at 22:00 in London. */
class WakeTestApp : TestBase() {
    var time: Instant = START
    val clock = object : Clock() {
        override fun instant() = time
        override fun getZone(): ZoneId = ZoneId.of("Europe/London")
        override fun withZone(zone: ZoneId): Clock = fixed(time, zone)
    }
    override fun createContainer() = AppContainer(this, clock)
    override val rescheduleOnStart = false
    var refuseServices = false
    override fun startForegroundService(service: Intent?): ComponentName? = if (refuseServices) null else super.startForegroundService(service)

    /** What a restart leaves: the saved alarms, a new process, and nothing armed. */
    fun restart(offFor: Duration = Duration.ofMinutes(1)) {
        val alarms = getSystemService(AlarmManager::class.java)
        shadowOf(alarms).scheduledAlarms.toList().forEach { a -> a.operation?.let(alarms::cancel) }
        time += offFor
        container = createContainer()
    }

    companion object { val START: Instant = Instant.parse("2027-03-20T22:00:00Z") }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class)
class WakeTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private val wake get() = app.container.wake
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val alarmManager get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val sounds = mutableListOf<FakePlayer>()
    private val zoneBefore = TimeZone.getDefault()
    private var service: ServiceController<WakeService>? = null

    private class FakePlayer : AlarmPlayer {
        var on = false
        override fun start() { on = true }
        override fun stop() { on = false }
    }

    private fun at(s: String) = Instant.parse("${s}Z")
    private val seven = WakeAlarm(0, LocalTime.of(7, 0))

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        WakeService.playerFactory = { _, _ -> FakePlayer().also(sounds::add) }
        WakeService.running = false // left by a test that never ended its service
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(zoneBefore)
        WakeService.playerFactory = WakeService::player
    }

    /** The wake alarms only: after a restart the app also plans its other reminders, in the background and in its own time. */
    private fun armed(): List<Instant> = alarmManager.scheduledAlarms.filter { shadowOf(it.operation).savedIntent.component?.className == WakeReceiver::class.java.name }
        .map { Instant.ofEpochMilli(it.triggerAtMs) }.sorted()

    /** The phone's clock reaches the armed moment and it wakes the app, exactly as it was armed. */
    private fun ring(late: Duration = Duration.ZERO) {
        val alarm = alarmManager.scheduledAlarms.minBy { it.triggerAtMs }
        assertNotNull("armed as an alarm clock alarm", alarm.alarmClockInfo)
        app.time = maxOf(app.time, Instant.ofEpochMilli(alarm.triggerAtMs)) + late
        val intent = shadowOf(alarm.operation).savedIntent
        assertEquals(WakeReceiver::class.java.name, intent.component?.className)
        WakeReceiver().onReceive(app, intent)
        startAsked()
    }

    /** Runs the service the app asked for. */
    private fun startAsked() {
        val asked = shadowOf(app).nextStartedService ?: return
        assertEquals(WakeService::class.java.name, asked.component?.className)
        service = Robolectric.buildService(WakeService::class.java, asked).create().startCommand(0, 1)
    }

    private fun press(action: Int) {
        val notification = shadowOf(service!!.get()).lastForegroundNotification
        WakeReceiver().onReceive(app, shadowOf(notification.actions[action].actionIntent).savedIntent)
        if (shadowOf(app).nextStoppedService != null) service!!.destroy()
    }

    private val ringing get() = sounds.any { it.on }

    @Test
    fun setItRingsAndStops() {
        assertEquals(at("2027-03-21T07:00:00"), wake.save(seven.copy(name = "Up")))
        assertEquals(listOf(at("2027-03-21T07:00:00")), armed())
        ring()
        assertTrue(ringing)
        val shown = shadowOf(service!!.get()).lastForegroundNotification
        assertEquals("07:00 Up", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(Notifications.CHANNEL_WAKE, shown.channelId)
        assertEquals(WakeActivity::class.java.name, shadowOf(shown.fullScreenIntent).savedIntent.component?.className)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, service!!.get().foregroundServiceType)
        press(1)
        assertFalse(ringing)
        assertFalse(wake.isRinging)
        assertFalse("rang once: switched off", wake.alarms.value.single().on)
        assertEquals(emptyList<Instant>(), armed())
    }

    @Test
    fun snoozeRingsAgainAndTheRepeatGoesOn() {
        wake.save(seven.copy(days = DayOfWeek.entries.toSet(), snoozeMinutes = 10))
        ring()
        app.time += Duration.ofMinutes(1)
        press(0)
        assertFalse(ringing)
        assertEquals(listOf(at("2027-03-21T07:11:00")), armed())
        ring()
        assertTrue(ringing)
        press(1)
        assertEquals(listOf(at("2027-03-22T07:00:00")), armed())
        assertTrue(wake.alarms.value.single().on)
    }

    @Test
    fun repeatDaysOnly() {
        wake.save(seven.copy(days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        assertEquals(listOf(at("2027-03-22T07:00:00")), armed())
        ring(); press(1)
        assertEquals(listOf(at("2027-03-26T07:00:00")), armed())
        // The clocks go forward on 28 March: still seven in the morning.
        ring(); press(1)
        assertEquals(listOf(at("2027-03-29T06:00:00")), armed())
    }

    @Test
    fun afterARestartItIsArmedAndRingsBeforeTheFirstUnlock() {
        wake.lang = Lang.AR
        wake.save(seven)
        app.restart()
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        assertEquals(emptyList<Instant>(), armed())
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(listOf(at("2027-03-21T07:00:00")), armed())
        ring()
        assertTrue(ringing)
        ActivityScenario.launch(WakeActivity::class.java).use {
            rule.onNodeWithText("إيقاف").assertIsDisplayed()
            rule.onNodeWithTag("wake_stop").performClick()
            rule.waitForIdle()
            assertFalse(wake.isRinging)
        }
    }

    @Test
    fun everythingItNeedsIsAllowedBeforeTheFirstUnlock() {
        val pm = app.packageManager
        val flags = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        assertTrue(pm.getActivityInfo(ComponentName(app, WakeActivity::class.java), flags).directBootAware)
        assertTrue(pm.getServiceInfo(ComponentName(app, WakeService::class.java), flags).directBootAware)
        assertTrue(pm.getReceiverInfo(ComponentName(app, WakeReceiver::class.java), flags).directBootAware)
        assertTrue(pm.getReceiverInfo(ComponentName(app, SystemEventsReceiver::class.java), flags).directBootAware)
        wake.save(seven)
        val file = { c: Context -> c.getSharedPreferences("wake_alarms", Context.MODE_PRIVATE).all.size }
        assertEquals(1, file(app.createDeviceProtectedStorageContext()))
    }

    @Test
    fun aRestartWhileItRingsRingsAgain() {
        wake.save(seven)
        ring()
        app.restart(Duration.ofMinutes(2))
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(listOf(at("2027-03-21T07:00:00")), armed()) // in the past: the phone delivers it at once
        ring()
        assertTrue(wake.isRinging)
    }

    @Test
    fun offOverItsTimeForHoursIsReportedNotRung() {
        wake.save(seven.copy(days = DayOfWeek.entries.toSet()))
        app.restart(Duration.ofHours(12))
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(listOf(at("2027-03-22T07:00:00")), armed())
        assertEquals("Missed alarm: 07:00", shadowOf(nm).getNotification(Notifications.ID_WAKE_MISSED).extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun startingTheAppWhileItRingsDoesNotDisturbIt() {
        wake.save(seven)
        ring()
        wake.sync()
        assertTrue(wake.isRinging)
        assertEquals(emptyList<Instant>(), armed())
    }

    @Test
    fun unansweredItStopsAfterFifteenMinutesAndSaysSo() {
        wake.save(seven)
        ring()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(WakeService.MAX_MS + 1))
        assertFalse(wake.isRinging)
        assertNotNull(shadowOf(nm).getNotification(Notifications.ID_WAKE_MISSED))
    }

    @Test
    fun offAndDeletedNeverRing() {
        wake.save(seven)
        wake.save(seven.copy(time = LocalTime.of(8, 0)))
        val (a, b) = wake.alarms.value
        wake.setOn(a.id, false)
        assertEquals(listOf(at("2027-03-21T08:00:00")), armed())
        wake.delete(b.id)
        assertEquals(emptyList<Instant>(), armed())
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_RING).putExtra(WakeReceiver.EXTRA_ID, a.id))
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_RING).putExtra(WakeReceiver.EXTRA_ID, b.id))
        assertNull(shadowOf(app).nextStartedService)
        wake.restore(b)
        assertEquals(listOf(at("2027-03-21T08:00:00")), armed())
    }

    @Test
    fun twoAtTheSameTimeRingOnceAndStopTogether() {
        wake.save(seven.copy(name = "A"))
        wake.save(seven.copy(name = "B"))
        ring()
        ring()
        assertEquals(2, wake.alarms.value.count { it.ringing != null })
        press(1)
        assertFalse(wake.isRinging)
        assertTrue(wake.alarms.value.none { it.on })
    }

    @Test
    fun aPhoneSetToAnotherZoneRingsAtItsOwnSeven() {
        wake.save(seven)
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
        wake.sync()
        assertEquals(listOf(at("2027-03-21T05:00:00")), armed())
    }

    @Test
    fun withoutTheServiceTheNotificationRings() {
        Notifications.createChannels(app)
        Notifications.wakeAlone(app, listOf(seven))
        val n = shadowOf(nm).getNotification(Notifications.ID_WAKE_ALONE)
        assertTrue(n.flags and Notification.FLAG_INSISTENT != 0)
        assertNotNull(nm.getNotificationChannel(n.channelId).sound)
    }

    @Test
    fun theAdhanGivesWayToARingingAlarm() {
        AdhanFile(app).file.writeText("sound")
        runBlocking { app.container.settings.update { it.copy(adhanName = "a", adhanSlots = setOf(PrayerSlot.FAJR)) } }
        wake.save(seven)
        ring()
        runBlocking {
            AlarmReceiver().handle(
                app,
                Intent(AlarmScheduler.ACTION_ALARM).putExtra(AlarmScheduler.EXTRA_CODE, 101).putExtra(AlarmScheduler.EXTRA_KIND, AlarmScheduler.KIND_START)
                    .putExtra(AlarmScheduler.EXTRA_SLOT, PrayerSlot.FAJR.name).putExtra(AlarmScheduler.EXTRA_AT, app.time.toEpochMilli()),
            )
        }
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun theSoundIsLoudOnTheAlarmStreamAndTheVolumeComesBack() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(4_480, 0) }
        val audio = app.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val sound = WakeSound(app)
        sound.start()
        assertTrue(audio.getStreamVolume(AudioManager.STREAM_ALARM) >= audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.7)
        sound.stop()
        assertEquals(1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun warnings() {
        Notifications.createChannels(app)
        val battery = shadowOf(app.getSystemService(android.os.PowerManager::class.java))
        battery.setIgnoringBatteryOptimizations(app.packageName, true)
        val fullScreen = setOf(WakeProblem.FULL_SCREEN) // Robolectric cannot switch this one
        assertEquals(emptyList<WakeProblem>(), WakeChecks.problems(app) - fullScreen)
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        battery.setIgnoringBatteryOptimizations(app.packageName, false)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        shadowOf(app.getSystemService(android.app.ActivityManager::class.java)).setBackgroundRestricted(true)
        restartNobodyMentioned()
        assertEquals(WakeProblem.entries - fullScreen, WakeChecks.problems(app) - fullScreen)
    }

    private fun restartNobodyMentioned() {
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 7)
        WakeBoot.appStarted(app)
        android.provider.Settings.Global.putInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 8)
        android.os.SystemClock.setCurrentTimeMillis(android.os.SystemClock.uptimeMillis() + 10 * 60_000)
        WakeBoot.appStarted(app)
    }

    @Test
    fun aRestartTheAppWasNotToldOfIsNoticedAndLogged() {
        restartNobodyMentioned()
        assertTrue(WakeBoot.passedBy(app))
        assertTrue(WakeLog.read(app).toString(), WakeLog.read(app).any { "PHONE RESTARTED" in it })
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertFalse(WakeBoot.passedBy(app))
    }

    /** What Android does to a restricted app: no error, no service. */
    @Test
    fun aServiceRefusedWithoutAWordStillRingsAndIsReportedAsMissed() {
        app.refuseServices = true
        wake.save(seven)
        ring()
        assertNull(shadowOf(app).nextStartedService)
        assertNotNull("rings by itself", shadowOf(nm).getNotification(Notifications.ID_WAKE_ALONE))
        assertTrue(WakeLog.read(app).any { "silently refused" in it })
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMinutes(17))
        assertFalse(wake.isRinging)
        assertNotNull(shadowOf(nm).getNotification(Notifications.ID_WAKE_MISSED))
    }

    @Test
    fun aServiceThatNeverComesIsReplacedByTheNotification() {
        wake.save(seven)
        val alarm = alarmManager.scheduledAlarms.single()
        app.time = Instant.ofEpochMilli(alarm.triggerAtMs)
        WakeReceiver().onReceive(app, shadowOf(alarm.operation).savedIntent)
        assertNull(shadowOf(nm).getNotification(Notifications.ID_WAKE_ALONE))
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        assertNotNull(shadowOf(nm).getNotification(Notifications.ID_WAKE_ALONE))
    }

    /** No word of the restart at all: the phone's own regular check still sets the alarms again and reports what was missed. */
    @Test
    fun theRegularCheckWorksWithoutTheRestartMessage() {
        val jobs = app.getSystemService(android.app.job.JobScheduler::class.java)
        wake.save(seven.copy(days = DayOfWeek.entries.toSet()))
        val job = jobs.getPendingJob(WakeCheckJob.ID)!!
        assertTrue(job.isPersisted)
        val flags = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        assertTrue(app.packageManager.getServiceInfo(job.service, flags).directBootAware)
        app.restart(Duration.ofHours(12))
        Robolectric.buildService(WakeCheckJob::class.java).create().get().onStartJob(null)
        assertEquals(listOf(at("2027-03-22T07:00:00")), armed())
        assertNotNull(shadowOf(nm).getNotification(Notifications.ID_WAKE_MISSED))
        wake.setOn(1, false)
        assertNull("nothing to check while no alarm is on", jobs.getPendingJob(WakeCheckJob.ID))
    }

    /** The two screens, set by hand from an empty list. */
    @Test
    fun addedChangedAndSwitchedOffInTheApp() {
        ActivityScenario.launch(androidx.activity.ComponentActivity::class.java).use { scenario ->
            var page by mutableStateOf<Int?>(-1) // -1 the list, null a new alarm
            scenario.onActivity { a ->
                a.setContentView(androidx.compose.ui.platform.ComposeView(a).apply {
                    setContent {
                        DailyLifeTheme(Lang.EN) {
                            if (page == -1) WakePage(wake, onAdd = { page = null }, onEdit = { page = it }, onSettings = {})
                            else WakeEditScreen(wake, app.container.wakeSounds, page) { page = -1 }
                        }
                    }
                })
            }
            fun tap(tag: String) { runCatching { rule.onNodeWithTag(tag).performScrollTo() }; rule.onNodeWithTag(tag).performClick() }
            rule.onNodeWithTag("wake_none").assertExists()
            tap("wake_add")
            tap("wake_day_MONDAY"); tap("wake_more_options"); tap("wake_snooze_for_10")
            rule.onNodeWithTag("wake_name").performScrollTo().performTextInput("Exam")
            tap("wake_save")
            rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("Exam · Mon", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(10, wake.alarms.value.single().snoozeMinutes)
            rule.onNodeWithTag("wake_on_1").performScrollTo().assertIsOn().performClick()
            rule.onNodeWithTag("wake_on_1").assertIsOff()
            assertEquals(emptyList<Instant>(), armed())
            // Saving a change switches it on again.
            tap("wake_alarm_1"); tap("wake_save")
            assertEquals(listOf(at("2027-03-22T07:00:00")), armed())
            tap("wake_alarm_1"); tap("wake_delete")
            rule.onNodeWithTag("wake_none").assertExists()
        }
    }
}
