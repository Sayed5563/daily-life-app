package app.dailylife.adhan

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.dailylife.alarm.AlarmReceiver
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.alarm.TestApp
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.AppSettings
import app.dailylife.data.AppSettingsDto
import app.dailylife.data.json
import app.dailylife.data.toDto
import app.dailylife.data.toSettings
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApp::class)
class AdhanTest {
    private val context = ApplicationProvider.getApplicationContext<TestApp>()
    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val file get() = AdhanFile(context).file
    private val now get() = context.container.clock.millis()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifications.createChannels(context)
        file.writeText("sound")
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        runBlocking { context.container.settings.update { it.copy(adhanName = "a", adhanSlots = setOf(PrayerSlot.FAJR)) } }
    }

    /** The service that was asked for, or null. */
    private fun fire(slot: PrayerSlot = PrayerSlot.FAJR, at: Long = now): Intent? {
        runBlocking {
            AlarmReceiver().handle(
                context,
                Intent(AlarmScheduler.ACTION_ALARM).putExtra(AlarmScheduler.EXTRA_CODE, CODE)
                    .putExtra(AlarmScheduler.EXTRA_KIND, AlarmScheduler.KIND_START)
                    .putExtra(AlarmScheduler.EXTRA_SLOT, slot.name).putExtra(AlarmScheduler.EXTRA_AT, at),
            )
        }
        return shadowOf(context).nextStartedService
    }

    private fun onlyNotified(started: Intent?) {
        assertNull(started)
        assertEquals(Notifications.CHANNEL_PRAYER, notifications.getNotification(CODE).channelId)
    }

    @Test
    fun aChosenPrayerPlaysTheAdhanInsteadOfThePlainSound() {
        assertEquals(AdhanService::class.java.name, fire()?.component?.className)
        assertNull(notifications.getNotification(CODE))
    }

    @Test fun anotherPrayerOnlyNotifies() = onlyNotified(fire(PrayerSlot.DHUHR_ASR))

    @Test
    fun silentAndVibrateOnlyNotify() {
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        onlyNotified(fire())
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        onlyNotified(fire())
    }

    @Test
    fun aCallOnlyNotifies() {
        audio.mode = AudioManager.MODE_IN_CALL
        onlyNotified(fire())
    }

    @Test fun aLateAlarmOnlyNotifies() = onlyNotified(fire(at = now - 6 * 60_000))

    @Test
    fun aMissingRecordingOnlyNotifies() {
        file.delete()
        onlyNotified(fire())
    }

    private fun playing(): org.robolectric.android.controller.ServiceController<AdhanService> {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(180_000, 0) }
        return Robolectric.buildService(AdhanService::class.java, fire()).create().startCommand(0, 1)
    }

    @Test
    fun itPlaysWithAStopButtonThatStopsIt() {
        val service = playing()
        assertTrue(AdhanService.playing.value)
        val n: Notification = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Fajr", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Stop", n.actions.single().title)
        assertNull(context.getSystemService(NotificationManager::class.java).getNotificationChannel(Notifications.CHANNEL_ADHAN).sound)

        service.get().onStartCommand(shadowOf(n.actions.single().actionIntent).savedIntent, 0, 2)
        assertFalse(AdhanService.playing.value)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun turningThePhoneToSilentStopsIt() {
        playing()
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        context.sendBroadcast(Intent(AudioManager.RINGER_MODE_CHANGED_ACTION))
        ShadowLooper.idleMainLooper()
        assertFalse(AdhanService.playing.value)
    }

    @Test
    fun aRecordingThatCannotPlayStillNotifies() {
        ShadowMediaPlayer.setMediaInfoProvider { error("broken") }
        Robolectric.buildService(AdhanService::class.java, fire()).create().startCommand(0, 1)
        assertFalse(AdhanService.playing.value)
        assertEquals("It is time for prayer", notifications.getNotification(CODE).extras.getString(Notification.EXTRA_TEXT))
    }

    @Test
    fun takingARecordingKeepsACopyAndABadOneChangesNothing() = runBlocking {
        val uri = Uri.parse("content://files/My%20adhan.mp3")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream("new".toByteArray()))
        assertNull(AdhanFile(context) { false }.import(uri))
        assertEquals("sound", file.readText())

        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream("new".toByteArray()))
        assertEquals("My adhan", AdhanFile(context) { true }.import(uri))
        assertEquals("new", file.readText())
    }

    @Test
    fun theChoiceIsStoredAndOldSettingsHaveNone() {
        val s = AppSettings(adhanName = "x", adhanSlots = setOf(PrayerSlot.MAGHRIB_ISHA))
        val text = json.encodeToString(AppSettingsDto.serializer(), s.toDto())
        assertEquals(s, json.decodeFromString(AppSettingsDto.serializer(), text).toSettings())
        val old = text.replace(Regex(",\"adhanName\".*\\]"), "")
        assertNotNull(old)
        assertFalse(old.contains("adhan"))
        assertEquals(emptySet<PrayerSlot>(), json.decodeFromString(AppSettingsDto.serializer(), old).toSettings().adhanSlots)
    }

    private companion object { const val CODE = 7 }
}
