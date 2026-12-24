package app.dailylife.run

import android.Manifest
import android.content.Intent
import android.location.LocationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.run.RunCue
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.limit.AlarmPlayer
import app.dailylife.ui.locale
import app.dailylife.wake.WakeReceiver
import app.dailylife.wake.WakeService
import app.dailylife.wake.WakeTestApp
import java.time.Duration
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/** An alarm in the middle of a run: it rings, the run goes on, and the running voice is quiet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class)
class RunAndAlarmTest {
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private var sounding = false

    @After fun tearDown() {
        WakeService.playerFactory = WakeService::player
        WakeService.running = false
        app.container.live.flush()
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun bothAtOnce() {
        WakeService.playerFactory = { _, _ ->
            object : AlarmPlayer {
                override fun start() { sounding = true }
                override fun stop() { sounding = false }
            }
        }
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val live = app.container.live
        val wake = app.container.wake
        live.start(StarterPlan.free(30), List(3) { null })
        val run = Robolectric.buildService(RunService::class.java, Intent(app, RunService::class.java)).create().startCommand(0, 1)
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (live.onCues == null) { check(System.currentTimeMillis() < end); idle(10); Thread.sleep(5) }

        val due = wake.save(WakeAlarm(0, LocalTime.of(23, 0)))!!
        app.time = due
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_RING).putExtra(WakeReceiver.EXTRA_ID, wake.alarms.value.single().id))
        val alarm = Robolectric.buildService(WakeService::class.java, Intent(app, WakeService::class.java)).create().startCommand(0, 1)
        idle(2_000)
        assertTrue(wake.isRinging)
        assertTrue(sounding)

        ShadowTextToSpeech.addLanguageAvailability(Lang.EN.locale)
        val voice = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        voice.onInitListener.onInit(0)
        idle(0)
        val said = voice.spokenTextList.size
        val before = live.state.value!!.run.elapsed
        live.onCues!!(listOf(RunCue.OneMinute))
        idle(60_000)
        assertEquals("quiet while it rings", said, voice.spokenTextList.size)
        assertTrue(live.state.value!!.run.elapsed >= before + 55_000)
        assertTrue("the run does not stop the alarm", wake.isRinging && sounding)

        wake.stop()
        idle(1_000)
        assertFalse(wake.isRinging)
        assertFalse(live.state.value!!.ended)
        live.onCues!!(listOf(RunCue.OneMinute))
        idle(1_000)
        assertTrue("speaks again", voice.spokenTextList.size > said)
        alarm.destroy()
        run.destroy()
    }
}
