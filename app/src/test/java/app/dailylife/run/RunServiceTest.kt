package app.dailylife.run

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.core.run.GpsState
import app.dailylife.core.run.RunCue
import app.dailylife.core.run.RunStep
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.run.StepKind
import app.dailylife.core.run.PaceRange
import app.dailylife.core.settings.Lang
import app.dailylife.today.ArabicTodayTestApp
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.inLanguage
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TodayTestApp::class)
class RunServiceTest {
    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val live get() = app.container.live
    private var service: ServiceController<RunService>? = null

    @After fun tearDown() {
        service?.destroy()
        live.flush()
        app.container.db.close()
    }

    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun allow() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(LocationManager::class.java)).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
    }

    private fun serve(): RunService {
        val c = Robolectric.buildService(RunService::class.java, Intent(app, RunService::class.java)).create().startCommand(0, 1)
        service = c
        // The settings and the choices are read on another thread first.
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (live.onCues == null && live.state.value?.ended == false) {
            check(System.currentTimeMillis() < end)
            idle(10)
            Thread.sleep(5)
        }
        return c.get()
    }

    private fun spoken(): List<String> = ShadowTextToSpeech.getLastTextToSpeechInstance()?.let { shadowOf(it).spokenTextList }.orEmpty()

    private fun start() = live.start(StarterPlan.free(15), List(3) { null })

    @Test fun itRunsOnAndMeasures() {
        allow()
        start()
        val s = serve()
        assertEquals(Notifications.ID_RUN, shadowOf(s).lastForegroundNotificationId)
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
        idle(10_000)
        assertTrue(live.state.value!!.run.elapsed in 9_000..12_000)
        assertEquals(GpsState.SEARCHING, live.state.value!!.run.gps)
        val manager = shadowOf(app.getSystemService(LocationManager::class.java))
        repeat(40) { i ->
            idle(1_000)
            manager.simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 53.0 + i * 3 / 111_195.0; longitude = -1.0; accuracy = 5f; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(); time = 1
            })
            idle()
        }
        assertEquals(117.0, live.state.value!!.run.metres, 6.0)
        assertEquals(GpsState.GOOD, live.state.value!!.run.gps)
    }

    @Test fun theNotificationPausesAndGoesOn() {
        allow()
        start()
        val s = serve()
        s.onStartCommand(Intent(app, RunService::class.java).setAction(RunService.ACTION_PAUSE), 0, 2)
        assertTrue(live.state.value!!.run.paused)
        val before = live.state.value!!.run.elapsed
        idle(5_000)
        assertEquals(before, live.state.value!!.run.elapsed)
        s.onStartCommand(Intent(app, RunService::class.java).setAction(RunService.ACTION_RESUME), 0, 3)
        idle(5_000)
        assertTrue(live.state.value!!.run.elapsed > before)
    }

    @Test fun withoutLocationTimeAndVoiceStillWork() {
        start()
        serve()
        idle(3_000)
        assertEquals(GpsState.OFF, live.state.value!!.run.gps)
        assertTrue(live.state.value!!.run.elapsed >= 2_000)
    }

    @Test fun afterItsEndTheServiceStops() {
        allow()
        start()
        val s = serve()
        live.end()
        idle(2_000)
        assertTrue(shadowOf(s).isStoppedBySelf)
        assertNull(app.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.id == Notifications.ID_RUN_OVER })
    }

    @Test fun aRunThatEndsByItselfTells() {
        allow()
        start()
        val s = serve()
        idle(26 * 60_000L)
        assertTrue(live.state.value!!.ended)
        assertTrue(shadowOf(s).isStoppedBySelf)
        assertNotNull(app.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.id == Notifications.ID_RUN_OVER })
    }

    @Test fun aNewRunRightAfterOneThatEndedByItselfGoesOn() {
        allow()
        start()
        val s = serve()
        var steps = 0
        while (!live.state.value!!.ended && steps++ < 30 * 60) idle(1_000)
        // Saved and started again while the last words of the old one are still spoken.
        live.clear()
        start()
        s.onStartCommand(Intent(app, RunService::class.java), 0, 2)
        idle(20_000)
        assertFalse(shadowOf(s).isStoppedBySelf)
        assertTrue("it is ${live.state.value!!.run.elapsed}", live.state.value!!.run.elapsed >= 15_000)
    }

    @Test fun androidStartsItAgainWithoutAnIntent() {
        allow()
        start()
        val c = Robolectric.buildService(RunService::class.java).create()
        assertEquals(Service.START_STICKY, c.get().onStartCommand(null, 0, 1))
        c.destroy()
    }

    @Test fun withoutARunItStopsAtOnce() {
        allow()
        val c = Robolectric.buildService(RunService::class.java).create()
        assertEquals(Service.START_NOT_STICKY, c.get().onStartCommand(Intent(), 0, 1))
        assertTrue(shadowOf(c.get()).isStoppedBySelf)
        c.destroy()
    }

    // The coach.

    private fun coach(lang: Lang = Lang.EN, ringing: () -> Boolean = { false }) = RunCoach(app, lang, ringing).also { c ->
        val voice = ShadowTextToSpeech.getLastTextToSpeechInstance()
        listOf(Lang.EN, Lang.AR).forEach { l -> ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.forLanguageTag(if (l == Lang.AR) "ar" else "en")) }
        shadowOf(voice).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        c.choices = RunChoices(sound = false)
    }

    @Test fun itSpeaksButNotWhileAnAlarmRings() {
        var ringing = false
        val c = coach { ringing }
        c.tell(listOf(RunCue.Kilometre(1, 425)))
        assertEquals(listOf("1 kilometre. Pace 7 minutes and 5 seconds"), spoken())
        ringing = true
        c.tell(listOf(RunCue.OneMinute))
        assertEquals(1, spoken().size)
        ringing = false
        c.choices = RunChoices(voice = false, sound = false)
        c.tell(listOf(RunCue.OneMinute))
        assertEquals(1, spoken().size)
        c.close()
    }

    /** The phone's own speed can be much faster: the voice always gets one from the app. */
    @Test fun itSpeaksAtItsOwnSpeed() {
        fun rate() = org.robolectric.util.ReflectionHelpers.getField<android.os.Bundle>(ShadowTextToSpeech.getLastTextToSpeechInstance(), "mParams").getInt("rate")
        val c = coach()
        assertEquals(85, rate())
        c.choices = c.choices.copy(rate = 70)
        assertEquals(70, rate())
        c.close()
    }

    @Test fun whatIsSaid() {
        val en = RunWords(app.inLanguage(Lang.EN).resources)
        assertEquals(
            "Number 2 of 6. Fast, 400 metres. Pace between 5 minutes and 5 minutes and 10 seconds",
            en.spoken(RunCue.Part(RunStep(StepKind.FAST, metres = 400, rep = 2, reps = 6), PaceRange(300, 310))),
        )
        assertEquals("Walk, 1 minute and 30 seconds", en.spoken(RunCue.Part(RunStep(StepKind.REST, 90, rep = 1, reps = 6), PaceRange(1, 2))))
        assertEquals("Easy run, 2.5 kilometres", en.spoken(RunCue.Part(RunStep(StepKind.EASY, metres = 2500), null)))
        assertEquals("3 min Warm-up, easy run · 2 × (111 m Fast + 1:30 Walk) · 4 min Cool-down, easy run", en.parts(readPlan(RunJson.parseToJsonElement(MadeUpRuns.plan) as kotlinx.serialization.json.JsonObject)!!.plan.sessions[2]))
        val ar = RunWords(app.inLanguage(Lang.AR).resources)
        assertEquals("5 كيلومترات. الوتيرة 7 دقائق و5 ثوانٍ", ar.spoken(RunCue.Kilometre(5, 425)))
        assertEquals("مشي، دقيقتان", ar.spoken(RunCue.Part(RunStep(StepKind.REST, 120), null)))
    }

    // The file of the run.

    private var now = 1_000_000L
    private var wall = 5_000_000_000L
    private val file by lazy { File(app.cacheDir, "live-test.json") }
    private fun open() = RunLive(file, { now }, { wall })
    private fun pass(ms: Long) { now += ms; wall += ms }

    @Test fun aRunSurvivesTheAppBeingClosed() {
        val a = open()
        a.start(StarterPlan.free(20), List(3) { PaceRange(400, 440) })
        repeat(400) { i -> pass(1_000); a.fix(53.0 + i * 3 / 111_195.0, -1.0, 5f, now); a.tick() }
        a.flush()
        val before = a.state.value!!.run
        // Back after a minute, even with a clock that began again.
        wall += 60_000
        now = 5_000
        val b = open()
        assertFalse(b.state.value!!.run.paused)
        b.tick()
        val after = b.state.value!!.run
        assertEquals(before.elapsed + 60_000, after.elapsed)
        assertEquals(before.metres, after.metres, 20.0)
        assertEquals(before.session, after.session)
        assertEquals(before.paces, after.paces)
        // It goes on measuring from the place it knew.
        pass(1_000)
        b.fix(53.0 + 480 * 3 / 111_195.0, -1.0, 5f, now)
        assertEquals(before.metres + 243, b.state.value!!.run.metres, 25.0)
        b.flush()
        file.delete()
    }

    @Test fun afterALongTimeItWaits() {
        val a = open()
        a.start(StarterPlan.free(20), List(3) { null })
        repeat(100) { pass(1_000); a.tick() }
        a.flush()
        pass(3 * 3_600_000)
        val b = open()
        assertTrue(b.state.value!!.run.paused)
        assertFalse(b.state.value!!.ended)
        val known = b.state.value!!.run.elapsed
        assertTrue("at most 5 seconds are lost", known in 95_000..100_000)
        b.resume()
        pass(1_000)
        b.tick()
        assertEquals(known + 1_000, b.state.value!!.run.elapsed)
        b.end()
        b.flush()
        assertTrue(open().state.value!!.ended)
        b.goOn()
        assertFalse(b.state.value!!.ended)
        b.clear()
        b.flush()
        assertNull(open().state.value)
    }

    @Test fun aDamagedFileIsNoRun() {
        file.writeText("{\"id\":")
        assertNull(open().state.value)
        file.delete()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = ArabicTodayTestApp::class)
class RunWordsArabicTest {
    @Test fun kilometresInTheListAreInWesternFigures() {
        val app = ApplicationProvider.getApplicationContext<DailyLifeApp>()
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar"))
            assertEquals("5.2 كم", app.inLanguage(Lang.AR).getString(R.string.run_km, kmText(5.2)))
            assertEquals(5.25, typedKm("٥٫٢٥")!!, 0.0)
            assertEquals(5.25, typedKm("5,25")!!, 0.0)
            assertNull(typedKm("5.2.1"))
            assertNull(typedKm("0"))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }
}
