package app.dailylife.wake

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.dailylife.alarm.SystemEventsReceiver
import app.dailylife.core.wake.QuietHours
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeOutcome
import app.dailylife.core.wake.WakeProfile
import app.dailylife.core.wake.WakeSkip
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.limit.AlarmPlayer
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** Profiles, quiet hours, the timer and history: an alarm is never skipped in silence, and rings when in doubt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class WakeRulesAppTest {
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    @Test fun undoNeverTakesThePlaceOfANewerAlarm() {
        wake.save(WakeAlarm(0, LocalTime.of(6, 0), "old"))
        val old = wake.alarms.value.single()
        wake.delete(old.id)
        wake.save(WakeAlarm(0, LocalTime.of(9, 0), "new"))
        wake.restore(old)
        assertEquals(listOf("new", "old"), wake.alarms.value.map { it.name }.sorted())
        assertEquals(2, wake.rings().size)
    }

    private val wake get() = app.container.wake
    private val manager get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val zoneBefore = TimeZone.getDefault()
    private val daily = DayOfWeek.entries.toSet()
    private val six = WakeAlarm(0, LocalTime.of(6, 0), "Six", daily)
    private val nine = WakeAlarm(0, LocalTime.of(9, 0), "Nine", daily)
    private val night = QuietHours(on = true)

    private fun at(s: String) = Instant.parse("${s}Z")

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        WakeService.playerFactory = { _, _ -> object : AlarmPlayer { override fun start() = Unit; override fun stop() = Unit } }
        WakeService.running = false
    }

    @After fun tearDown() {
        TimeZone.setDefault(zoneBefore)
        WakeService.playerFactory = WakeService::player
    }

    /** What the phone shows as its next alarm: only alarm clock alarms. */
    private fun shown() = manager.scheduledAlarms.filter { it.alarmClockInfo != null }.map { Instant.ofEpochMilli(it.triggerAtMs) }.sorted()

    private fun deliverNext() {
        val a = manager.scheduledAlarms.minBy { it.triggerAtMs }
        app.time = maxOf(app.time, Instant.ofEpochMilli(a.triggerAtMs))
        val intent = shadowOf(a.operation).savedIntent
        app.getSystemService(AlarmManager::class.java).cancel(a.operation!!)
        WakeReceiver().onReceive(app, intent)
    }

    @Test fun nothingIsSkippedUntilItIsTurnedOn() {
        wake.save(six)
        assertFalse(wake.settings.rules.value.quiet.on)
        assertNull(wake.settings.rules.value.activeProfile)
        assertNull(wake.skipped(wake.alarms.value.single()))
        deliverNext()
        assertTrue(wake.isRinging)
    }

    @Test fun quietHoursSkipItAndSaySoAndTheNextIsTheOneThatRings() {
        wake.save(six); wake.save(nine)
        wake.setRules { it.copy(quiet = night) }
        val a = wake.alarms.value.first { it.name == "Six" }
        val skipped = wake.skipped(a)!!
        assertEquals(WakeSkip.QUIET, skipped.why)
        assertEquals(at("2027-03-21T06:00:00"), skipped.at)
        assertNull("it never gets through", skipped.next)
        assertEquals("Nine", wake.next()!!.first.name)
        assertEquals("the phone shows only what rings", listOf(at("2027-03-21T09:00:00")), shown())
        deliverNext()
        assertFalse(wake.isRinging)
        val entry = wake.settings.history.value.single()
        assertEquals(WakeOutcome.SKIPPED_QUIET, entry.outcome)
        assertEquals(at("2027-03-21T06:00:00"), entry.at)
        assertEquals("Six", entry.name)
        deliverNext()
        assertTrue(wake.isRinging)
        // Off again: the next morning it rings.
        wake.stop()
        wake.setRules { it.copy(quiet = QuietHours()) }
        assertEquals(at("2027-03-22T06:00:00"), shown().first())
    }

    @Test fun importantRingsThrough() {
        wake.save(six.copy(important = true))
        wake.setRules { it.copy(quiet = night) }
        assertNull(wake.skipped(wake.alarms.value.single()))
        deliverNext()
        assertTrue(wake.isRinging)
    }

    @Test fun aFailingCheckRings() {
        wake.save(six)
        wake.setRules { it.copy(quiet = night) }
        wake.check = { _, _ -> error("broken") }
        assertEquals(at("2027-03-21T06:00:00"), wake.due(wake.alarms.value.single()))
        wake.sync()
        assertEquals(listOf(at("2027-03-21T06:00:00")), shown())
        deliverNext()
        assertTrue(wake.isRinging)
    }

    @Test fun aCheckThatFailsOnlyAtTheLastMomentRingsToo() {
        wake.save(six)
        wake.setRules { it.copy(quiet = night) }
        assertEquals(emptyList<Instant>(), shown())
        wake.check = { _, _ -> error("broken") }
        deliverNext()
        assertTrue(wake.isRinging)
    }

    @Test fun damagedRulesSkipNothing() {
        wake.save(six)
        val safe = app.createDeviceProtectedStorageContext().getSharedPreferences("wake_settings", Context.MODE_PRIVATE)
        for (bad in listOf("{", "[]", """{"quiet":true,"from":99999}""", """{"active":"x","profiles":[{"id":1}]}""")) {
            safe.edit().putString("rules", bad).commit()
            app.restart()
            wake.sync()
            assertNull(bad, wake.skipped(wake.alarms.value.single()))
            assertEquals(bad, 1, shown().size)
        }
    }

    @Test fun aProfileKeepsNewAlarmsAndForgetsDeletedOnes() {
        wake.save(six); wake.save(nine)
        val (a, b) = wake.alarms.value
        wake.setRules { it.copy(profiles = listOf(WakeProfile("p", "Exams", setOf(a.id))), activeProfile = "p") }
        assertEquals(WakeSkip.PROFILE, wake.skipped(b)!!.why)
        wake.save(nine.copy(time = LocalTime.of(10, 0)))
        assertNull("a new alarm rings", wake.skipped(wake.alarms.value.last()))
        wake.delete(a.id)
        assertFalse(a.id in wake.settings.rules.value.profile!!.alarms)
        wake.restore(a)
        assertNull("and one brought back does too", wake.skipped(a))
    }

    @Test fun aSkipWithThePhoneOffIsWrittenDownAsASkipNotAsMissed() {
        wake.save(six)
        wake.setRules { it.copy(quiet = night) }
        app.restart(Duration.ofHours(12))
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(listOf(WakeOutcome.SKIPPED_QUIET), wake.settings.history.value.map { it.outcome })
    }

    @Test fun aLostSkipDoesNotLoseTheNextRing() {
        // Sunday six is in quiet hours that end at 5 on no day: only the profile skips. Two alarms, one lost event.
        wake.save(six.copy(time = LocalTime.of(6, 0)))
        wake.setRules { it.copy(quiet = night) }
        app.time = at("2027-03-21T12:00:00") // the phone never told us about six o'clock
        wake.setRules { it.copy(quiet = QuietHours()) }
        assertEquals(1, shown().size)
    }

    @Test fun snoozedIntoQuietHoursItRingsAgain() {
        wake.save(nine.copy(time = LocalTime.of(22, 30)))
        wake.setRules { it.copy(quiet = night.copy(from = LocalTime.of(22, 31))) }
        deliverNext()
        assertTrue(wake.isRinging)
        wake.snooze()
        deliverNext()
        assertTrue(wake.isRinging)
        wake.stop()
        val e = wake.settings.history.value.single()
        assertEquals(WakeOutcome.STOPPED, e.outcome)
        assertEquals(1, e.snoozes)
    }

    @Test fun theTimerRingsWhateverTheRulesAndIsGoneAfterwards() {
        wake.save(six)
        wake.setRules { it.copy(quiet = night.copy(importantRings = false), profiles = listOf(WakeProfile("p", "P")), activeProfile = "p") }
        wake.startTimer(Duration.ofMinutes(10), "Tea")
        assertEquals(listOf(at("2027-03-20T22:10:00")), shown())
        assertNull("not an alarm of the list", wake.next())
        deliverNext()
        assertTrue(wake.isRinging)
        wake.stop()
        assertNull(wake.timer)
        assertTrue(wake.settings.history.value.single().timer)
        wake.startTimer(Duration.ofMinutes(10), "Tea")
        wake.cancelTimer()
        assertEquals(emptyList<Instant>(), shown())
        // It does not take the number of the next alarm.
        wake.save(nine)
        assertEquals(2, wake.alarms.value.last().id)
    }

    @Test fun theTimerSurvivesARestart() {
        wake.startTimer(Duration.ofMinutes(10), "Tea")
        app.restart()
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertEquals(listOf(at("2027-03-20T22:10:00")), shown())
    }

    @Test fun historyTellsHowItEnded() {
        wake.save(six.copy(extras = WakeExtras(task = WakeTaskKind.CODE)))
        deliverNext()
        wake.wrongAnswer()
        wake.stop()
        deliverNext()
        wake.giveUp()
        val (last, first) = wake.settings.history.value
        assertEquals(WakeOutcome.SOLVED, first.outcome)
        assertEquals(1, first.wrong)
        assertEquals(WakeOutcome.GAVE_UP, last.outcome)
        assertEquals(0, last.wrong)
    }

    @Test fun historyThatCannotBeWrittenDoesNotStopAnAlarm() {
        app.createDeviceProtectedStorageContext().getSharedPreferences("wake_history", Context.MODE_PRIVATE).edit().putString("entries", "{broken").commit()
        app.restart()
        wake.save(six)
        deliverNext()
        assertTrue(wake.isRinging)
        wake.stop()
        assertEquals(1, wake.settings.history.value.size)
    }

    /** Word for word what the version on the phone (0.12.0-all1) saved. */
    @Test fun theAlarmsOfTheVersionBeforeAreKept() {
        val old = """{"id":3,"minute":405,"name":"Uni","days":[1,2,3,4,5],"snoozeMinutes":10,"doneUntil":1805493600000,"extras":{"sound":"0123456789abcdef","volume":70,"fadeSeconds":30,"vibration":"STRONG","preMinutes":10,"after":"built-in","task":"MATHS","level":"HARD","rounds":3}}"""
        app.createDeviceProtectedStorageContext().getSharedPreferences("wake_alarms", Context.MODE_PRIVATE).edit().putString("alarm_3", old).commit()
        app.restart()
        val a = wake.alarms.value.single()
        assertEquals(LocalTime.of(6, 45), a.time)
        assertEquals("Uni", a.name)
        assertEquals(5, a.days.size)
        assertEquals(WakeExtras("0123456789abcdef", 70, 30, a.extras.vibration, 10, "built-in", WakeTaskKind.MATHS, a.extras.level, 3), a.extras)
        assertEquals("STRONG HARD", "${a.extras.vibration} ${a.extras.level}")
        assertTrue(a.on)
        assertFalse(a.important)
        assertEquals(WakeCategory.PERSONAL, a.category)
        assertNotNull(wake.due(a))
        assertNull(wake.skipped(a))
    }

    @Test fun theSettingsWorkBeforeTheFirstUnlock() {
        wake.setRules { it.copy(quiet = night) }
        wake.settings.setLook(WakeLook(clock = WakeClock.ROUND.name))
        assertTrue(File(app.createDeviceProtectedStorageContext().dataDir, "shared_prefs/wake_settings.xml").exists())
        app.restart()
        assertTrue(wake.settings.rules.value.quiet.on)
        assertEquals(WakeClock.ROUND, wake.settings.look.value.face)
        assertNull("no photo, no harm", wake.settings.loadPhoto())
        assertFalse(wake.settings.savePhoto { "not a picture".byteInputStream() })
    }
}
