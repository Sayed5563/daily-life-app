package app.dailylife.alarm

import app.dailylife.TestBase
import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.PrayerMark
import app.dailylife.grow.markChallengeDone
import app.dailylife.grow.resolveChallenge
import app.dailylife.lock.MutableClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")

class LiveTestApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T13:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock)
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = LiveTestApp::class)
class LiveUpdatesTest {
    private val app = ApplicationProvider.getApplicationContext<LiveTestApp>()
    private val c get() = app.container
    private val today = LocalDate.of(2027, 3, 20)
    private val leeds = Place("Leeds", Coordinates(53.8008, -1.5491), London, mapOf(Lang.EN to "Leeds", Lang.AR to "ليدز"))
    private val maghrib get() = PrayerSchedule.day(today, leeds.coordinates, London)[PrayerSlot.MAGHRIB_ISHA].start
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .associate { shadowOf(it.operation).requestCode to it }

    private val live: Notification? get() = notifications.getNotification(LiveUpdates.ID_LIVE)
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notifications.createChannels(app)
        runBlocking { c.settings.update { it.copy(place = leeds) } }
    }

    @After
    fun tearDown() = ChallengeService.stop()

    private fun goTo(at: ZonedDateTime) = app.clock.advance(Duration.between(app.clock.instant(), at.toInstant()))
    private fun plan() = runBlocking { AlarmScheduler(app, c).rescheduleAll() }

    /** What the phone does when alarm [code] is due. */
    private fun fire(code: Int) {
        val intent = shadowOf(alarms.getValue(code).operation).savedIntent
        runBlocking { AlarmReceiver().handle(app, intent) }
        plan()
    }

    @Test
    fun theReminderSettingDecidesWhenThePrayerCountdownAppears() {
        for (minutes in listOf(5, 30, 15)) {
            runBlocking { c.settings.update { it.copy(reminderMinutes = minutes) } }
            plan()
            assertNull(live)
            assertEquals(maghrib.minusMinutes(minutes.toLong()).toInstant().toEpochMilli(), alarms.getValue(103).triggerAtMs)
        }
        goTo(maghrib.minusMinutes(15))
        fire(103)
        val n = live!!
        assertEquals("Maghrib & Isha", n.title())
        assertTrue(n.text(), n.text().endsWith("· Leeds"))
        // The phone counts down to the prayer itself; the app does not run each second.
        assertEquals(maghrib.toInstant().toEpochMilli(), n.`when`)
        assertTrue(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals("rings like the reminder it replaces", Notifications.CHANNEL_PRAYER, n.channelId)
        assertNull("one notification, not two", notifications.getNotification(103))
        // Android 16's conditions for a Live Update.
        assertTrue(NotificationCompat.isRequestPromotedOngoing(n))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun thenItIsTimeForFiveMinutesAndThenNothing() {
        goTo(maghrib.minusMinutes(15)); plan()
        goTo(maghrib); fire(113)
        assertEquals("It is time for prayer", live!!.title())
        assertNull(notifications.getNotification(113))
        assertEquals(maghrib.plusMinutes(5).toInstant().toEpochMilli(), alarms.getValue(AlarmScheduler.CODE_LIVE).triggerAtMs)
        goTo(maghrib.plusMinutes(5)); plan()
        assertNull(live)
    }

    @Test
    fun tickingThePrayerRemovesItAndUntickingBringsNothingOldBack() {
        goTo(maghrib.plusMinutes(1)); plan()
        assertNotNull(live)
        runBlocking { c.logs.markPrayer(PrayerMark(today, PrayerSlot.MAGHRIB_ISHA, true)) }
        plan()
        assertNull(live)
    }

    @Test
    fun reminderOffMeansNoCountdownButTheStartIsStillAnnouncedAsBefore() {
        runBlocking { c.settings.update { it.copy(reminderMinutes = 0) } }
        plan()
        goTo(maghrib); fire(113)
        assertNull(live)
        assertNotNull(notifications.getNotification(113))
    }

    @Test
    fun doneOrASwipeKeepsItAway() {
        goTo(maghrib.minusMinutes(10)); plan()
        val done = live!!.actions.single()
        assertEquals("Done", done.title.toString())
        val key = shadowOf(done.actionIntent).savedIntent.getStringExtra(LiveUpdates.EXTRA_KEY)!!
        assertEquals(key, shadowOf(live!!.deleteIntent).savedIntent.getStringExtra(LiveUpdates.EXTRA_KEY))
        LiveUpdates(app, c).dismiss(key)
        plan()
        assertNull(live)
        goTo(maghrib.minusMinutes(2)); plan()
        assertNull(live)
    }

    @Test
    fun theProgressLineMovesOnceAMinuteWithoutWakingThePhone() {
        goTo(maghrib.minusMinutes(15)); plan()
        assertEquals(0, live!!.extras.getInt(Notification.EXTRA_PROGRESS))
        val tick = alarms.getValue(AlarmScheduler.CODE_LIVE_TICK)
        assertEquals(AlarmManager.RTC, tick.type)
        goTo(maghrib.minusMinutes(3)); runBlocking { AlarmScheduler(app, c).refreshLive() }
        assertEquals(80, live!!.extras.getInt(Notification.EXTRA_PROGRESS))
        goTo(maghrib.plusMinutes(6)); plan()
        assertNull(alarms[AlarmScheduler.CODE_LIVE_TICK])
    }

    @Test
    fun followsTheAppsLanguageNotThePhones() {
        runBlocking { c.settings.update { it.copy(lang = Lang.AR) } }
        goTo(maghrib.minusMinutes(10)); plan()
        assertEquals("المغرب والعشاء", live!!.title())
        assertTrue(live!!.text().endsWith("· ليدز"))
        assertEquals("تم", live!!.actions.single().title.toString())
    }

    @Test
    fun nightLockShowsItsRealEndAndOnlyWhenItWorks() {
        val night = today.atTime(23, 0).atZone(London)
        goTo(night.minusMinutes(15)); plan()
        assertNull("the lock service is off", live)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "app.dailylife/.lock.LockService")
        plan()
        assertEquals("Starts at 23:00", live!!.text())
        goTo(night); plan()
        assertEquals("On until 06:00", live!!.text())
        assertEquals(Notifications.CHANNEL_LIVE, live!!.channelId)
        goTo(today.plusDays(1).atTime(6, 0).atZone(London)); plan()
        assertNull(live)
    }

    @Test
    fun theChallengeRunsInItsServiceAndHidesEverythingElse() {
        goTo(maghrib.minusMinutes(15)); plan()
        assertNotNull(live)
        c.challengeSession.start(today)
        plan()
        assertNull("never two countdowns", live)
        assertEquals(ChallengeService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        // While it runs the prayer reminder is the plain one, so it is never missed.
        goTo(maghrib.minusMinutes(1))
        runBlocking { AlarmReceiver().handle(app, Intent().putExtra(AlarmScheduler.EXTRA_CODE, 103).putExtra(AlarmScheduler.EXTRA_KIND, "reminder").putExtra(AlarmScheduler.EXTRA_SLOT, "MAGHRIB_ISHA")) }
        assertNotNull(notifications.getNotification(103))
    }

    @Test
    fun theEndOfTheChallengeIsAnnouncedAndGoesAway() {
        val start = app.clock.instant()
        c.challengeSession.start(today)
        plan()
        assertEquals(start.plusSeconds(900).toEpochMilli(), alarms.getValue(AlarmScheduler.CODE_LIVE).triggerAtMs)
        app.clock.advance(Duration.ofMinutes(15)); fire(AlarmScheduler.CODE_LIVE)
        assertEquals("Challenge time is up", live!!.title())
        assertEquals(Notifications.CHANNEL_CHALLENGE, live!!.channelId)
        app.clock.advance(Duration.ofMinutes(3)); plan()
        assertNull(live)
    }

    @Test
    fun finishingTheChallengeEarlyEndsItsCountdown() {
        c.challengeSession.start(today)
        plan()
        runBlocking { markChallengeDone(c.logs, today, Lang.EN, resolveChallenge(today, emptyList(), 0), null) }
        plan()
        app.clock.advance(Duration.ofMinutes(15)); plan()
        assertNull(live)
        assertNull(notifications.getNotification(LiveUpdates.ID_CHALLENGE))
    }

    @Test
    fun theServiceShowsTheCountdownAndStops() {
        c.challengeSession.start(today)
        plan()
        val service = org.robolectric.Robolectric.buildService(ChallengeService::class.java, shadowOf(app).nextStartedService).create().startCommand(0, 1)
        val shown = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Daily challenge", shown.title())
        assertEquals(app.clock.instant().plusSeconds(900).toEpochMilli(), shown.`when`)
        ChallengeService.stop()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun withoutPermissionNothingIsPostedAndNothingBreaks() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        goTo(maghrib.minusMinutes(10)); plan()
        assertEquals(0, notifications.allNotifications.size)
        assertNotNull(alarms[113])
    }
}
