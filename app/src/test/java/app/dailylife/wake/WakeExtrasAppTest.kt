package app.dailylife.wake

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Looper
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.MainActivity
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.alarm.SystemEventsReceiver
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeRules
import app.dailylife.core.wake.WakeProfile
import app.dailylife.core.wake.QuietHours
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeLevel
import app.dailylife.core.wake.WakeTask
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.core.wake.WakeVibration
import app.dailylife.limit.AlarmPlayer
import app.dailylife.ui.theme.DailyLifeTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone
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
import org.robolectric.shadows.util.DataSource

/** What phase 1b adds to the alarm clock. [WakeTest] holds the ringing itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class)
class WakeExtrasAppTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private val wake get() = app.container.wake
    private val sounds get() = WakeSounds(app) { it.readText().startsWith("sound") }
    private val alarmManager get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val rang = mutableListOf<Pair<WakeExtras, FakePlayer>>()
    private val soft = mutableListOf<Pair<WakePart, FakePlayer>>()
    private val zoneBefore = TimeZone.getDefault()
    private var service: ServiceController<WakeService>? = null
    private var softService: ServiceController<WakeSoftService>? = null

    private class FakePlayer : AlarmPlayer {
        var on = false
        override fun start() { on = true }
        override fun stop() { on = false }
    }

    private val seven = WakeAlarm(0, LocalTime.of(7, 0))
    private fun with(e: WakeExtras) = seven.copy(extras = e)
    private fun at(s: String) = Instant.parse("${s}Z")

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        WakeService.playerFactory = { _, e -> FakePlayer().also { rang += e to it } }
        WakeSoftService.playerFactory = { _, p -> FakePlayer().also { soft += p to it } }
    }

    @After
    fun tearDown() {
        if (WakeSoftService.now.value != null) softService?.destroy()
        TimeZone.setDefault(zoneBefore)
        WakeService.playerFactory = WakeService::player
        WakeSoftService.playerFactory = ::WakeSound
    }

    private fun armed() = alarmManager.scheduledAlarms.map { shadowOf(it.operation).savedIntent.action to Instant.ofEpochMilli(it.triggerAtMs) }.sortedBy { it.second }

    /** The next armed moment arrives. */
    private fun next() {
        val alarm = alarmManager.scheduledAlarms.minBy { it.triggerAtMs }
        app.time = maxOf(app.time, Instant.ofEpochMilli(alarm.triggerAtMs))
        val intent = shadowOf(alarm.operation).savedIntent
        app.getSystemService(AlarmManager::class.java).cancel(alarm.operation!!)
        WakeReceiver().onReceive(app, intent)
        services()
    }

    private fun services() {
        while (true) {
            val asked = shadowOf(app).nextStartedService ?: break
            if (asked.component?.className == WakeService::class.java.name) {
                service = Robolectric.buildService(WakeService::class.java, asked).create().startCommand(0, 1)
            } else {
                softService = Robolectric.buildService(WakeSoftService::class.java, asked).create().startCommand(0, 1)
            }
        }
    }

    private fun stop() {
        wake.stop()
        service!!.destroy()
        services()
    }

    private fun kept(content: String, name: String = "Song") = sounds.add(content.byteInputStream(), name)!!

    @Test
    fun aPlainAlarmFromBeforeIsReadWithTheDefaults() {
        val old = """{"id":4,"minute":420,"days":[1],"on":true}"""
        app.createDeviceProtectedStorageContext().getSharedPreferences("wake_alarms", 0).edit().putString("alarm_4", old).commit()
        app.restart()
        val a = wake.alarms.value.single()
        assertEquals(WakeExtras(), a.extras)
        assertEquals(LocalTime.of(7, 0), a.time)
        assertEquals(setOf(DayOfWeek.MONDAY), a.days)
    }

    @Test
    fun everyChoiceIsKeptOverARestart() {
        val e = WakeExtras(kept("sound 1"), 60, 30, WakeVibration.STRONG, 10, WakeExtras.BUILT_IN, WakeTaskKind.ORDER, WakeLevel.HARD, 3)
        wake.save(with(e))
        app.restart()
        assertEquals(e, wake.alarms.value.single().extras)
    }

    @Test
    fun theUsersSoundIsReachableBeforeTheFirstUnlockAndRings() {
        val id = kept("sound mine")
        wake.save(with(WakeExtras(sound = id)))
        app.restart()
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        next()
        assertEquals(id, rang.single().first.sound)
        val file = app.container.wakeSounds.file(id)!!
        assertEquals("sound mine", file.readText())
        assertTrue(file.path.startsWith(app.createDeviceProtectedStorageContext().dataDir.path))
    }

    @Test
    fun aFileThatIsNoSoundIsRefusedAndTheSameSoundIsKeptOnce() {
        assertNull(sounds.add("text".byteInputStream(), "x"))
        assertEquals(kept("sound a"), kept("sound a"))
        assertEquals(1, sounds.all().size)
        assertNull(sounds.file("../../secret"))
        assertNull(sounds.file(null))
    }

    @Test
    fun soundsNobodyUsesGoAfterADay() {
        val a = kept("sound a"); val b = kept("sound b"); val new = kept("sound new")
        listOf(a, b).forEach { sounds.file(it)!!.setLastModified(System.currentTimeMillis() - 48 * 3_600_000L) }
        sounds.prune(setOf(a))
        assertEquals(setOf(a, new), sounds.all().keys)
    }

    /** The real player: the user's file will not play, then nothing will. */
    @Test
    fun aSoundThatWillNotPlayGivesWayToTheBuiltInOne() {
        val file = File(app.filesDir, "broken").apply { writeText("x") }
        ShadowMediaPlayer.setMediaInfoProvider { null }
        ShadowMediaPlayer.addException(DataSource.toDataSource(file.path), java.io.IOException("broken"))
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(4_480, 0) }
        val sound = WakeSound(app, WakePart(file))
        sound.start()
        assertEquals(1, sound.fallbacks)
        sound.stop()
    }

    @Test
    fun itGetsLouderAndReachesFullVolume() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(4_480, 0) }
        val sound = WakeSound(app, WakePart(volume = 80, fadeSeconds = 60))
        sound.start()
        assertTrue(sound.level() in 0.01f..0.1f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertEquals(0.4f, sound.level(), 0.05f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
        assertEquals(0.8f, sound.level(), 0.001f)
        sound.stop()
    }

    @Test
    fun aGentleSoundThatEndsLateDoesNotTurnTheAlarmDown() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(4_480, 0) }
        val audio = app.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        val gentle = WakeSound(app, WakePart(alarm = false)); val alarm = WakeSound(app)
        gentle.start(); alarm.start(); gentle.stop()
        assertTrue(audio.getStreamVolume(AudioManager.STREAM_ALARM) >= audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.7)
        alarm.stop()
        assertEquals(1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun theGentleSoundComesFirstAndTheAlarmRingsOnTime() {
        wake.save(with(WakeExtras(preMinutes = 10)))
        assertEquals(listOf(WakeReceiver.ACTION_BEFORE to at("2027-03-21T06:50:00"), WakeReceiver.ACTION_RING to at("2027-03-21T07:00:00")), armed())
        assertNotNull(alarmManager.scheduledAlarms.single { it.triggerAtMs == at("2027-03-21T07:00:00").toEpochMilli() }.alarmClockInfo)
        next()
        assertEquals(R.raw.wake_gentle, soft.single().first.builtIn)
        assertTrue(soft.single().second.on)
        assertEquals(emptyList<Any>(), rang)
        // Still to come, whatever is pressed on the gentle one.
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_HUSH))
        softService!!.destroy()
        assertFalse(soft.single().second.on)
        next()
        assertTrue(rang.single().second.on)
    }

    @Test
    fun noGentleSoundWhenItsMomentHasPassedOrTheAlarmIsOff() {
        app.time = at("2027-03-21T06:55:00")
        wake.save(with(WakeExtras(preMinutes = 10)))
        assertEquals(listOf(WakeReceiver.ACTION_RING to at("2027-03-21T07:00:00")), armed())
        val id = wake.alarms.value.single().id
        wake.save(wake.alarms.value.single().copy(time = LocalTime.of(8, 0)))
        assertEquals(2, armed().size)
        wake.setOn(id, false)
        assertEquals(0, armed().size)
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_BEFORE).putExtra(WakeReceiver.EXTRA_ID, id))
        assertNull(shadowOf(app).nextStartedService)
        wake.setOn(id, true)
        wake.delete(id)
        assertEquals(0, armed().size)
    }

    @Test
    fun noSecondGentleSoundBeforeASnooze() {
        wake.save(with(WakeExtras(preMinutes = 5)).copy(snoozeMinutes = 10))
        next(); softService!!.destroy(); next()
        wake.snooze()
        assertEquals(listOf(WakeReceiver.ACTION_RING), armed().map { it.first })
    }

    @Test
    fun theSoundAfterStopPlaysOnlyAfterStop() {
        val id = kept("sound after")
        wake.save(with(WakeExtras(after = id)).copy(days = DayOfWeek.entries.toSet()))
        next()
        wake.snooze(); service!!.destroy(); services()
        assertEquals(0, soft.size)
        next(); stop()
        assertEquals("sound after", soft.single().first.own!!.readText())
        assertEquals(WakeSoftService.Kind.AFTER, WakeSoftService.now.value)
        soft.single().first.onEnd!!()
        assertTrue(shadowOf(softService!!.get()).isStoppedBySelf)
        softService!!.destroy()
        // Nobody there to hear it: not after giving up.
        next(); wake.giveUp(); service!!.destroy(); services()
        assertEquals(1, soft.size)
    }

    @Test
    fun theGentleServiceIsAllowedBeforeTheFirstUnlock() {
        val flags = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE
        assertTrue(app.packageManager.getServiceInfo(ComponentName(app, WakeSoftService::class.java), flags).directBootAware)
    }

    private fun press(tag: String) {
        // Not every screen scrolls.
        runCatching { rule.onNodeWithTag(tag).performScrollTo() }
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun question(): String = rule.onNodeWithTag("wake_question").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)!!.single().text

    @Test
    fun aTaskStandsBeforeStopEverywhere() {
        wake.save(with(WakeExtras(task = WakeTaskKind.CODE, rounds = 2)))
        next()
        val shown: Notification = shadowOf(service!!.get()).lastForegroundNotification
        val button = shadowOf(shown.actions[1].actionIntent)
        assertTrue("Stop on the notification opens the task", button.isActivityIntent)
        assertEquals(WakeActivity.ACTION_TASK, button.savedIntent.action)
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_STOP))
        assertTrue(wake.isRinging)
        ActivityScenario.launch(WakeActivity::class.java).use {
            press("wake_stop")
            assertTrue(wake.isRinging)
            press("wake_key_1"); press("wake_key_ok")
            rule.onNodeWithTag("wake_wrong").assertTextContains("Not right. Try again.")
            repeat(2) {
                assertTrue(wake.isRinging)
                question().filter(Char::isDigit).forEach { press("wake_key_$it") }
                press("wake_key_ok")
            }
            assertFalse(wake.isRinging)
            rule.onNodeWithTag("wake_done").assertIsDisplayed()
        }
    }

    @Test
    fun withATaskThereAreTwoSnoozesAndThenOnlyTheTask() {
        wake.save(with(WakeExtras(task = WakeTaskKind.MATHS)))
        repeat(2) {
            next()
            assertTrue(wake.canSnooze)
            assertEquals(2, shadowOf(service!!.get()).lastForegroundNotification.actions.size)
            wake.snooze()
            service!!.destroy()
            // A restart in between does not give them back.
            app.restart(Duration.ofSeconds(1))
            wake.sync()
        }
        next()
        assertFalse(wake.canSnooze)
        val shown = shadowOf(service!!.get()).lastForegroundNotification
        assertEquals("only Stop, which opens the task", 1, shown.actions.size)
        WakeReceiver().onReceive(app, Intent(WakeReceiver.ACTION_SNOOZE))
        assertTrue("an old snooze button does nothing", wake.isRinging)
        WakeReceiver().onReceive(app, shadowOf(shown.deleteIntent).savedIntent)
        assertTrue("swiped away it rings on and comes back", wake.isRinging)
        assertNotNull(shadowOf(app).nextStartedService)
        ActivityScenario.launch(WakeActivity::class.java).use {
            rule.onNodeWithTag("wake_snooze").assertDoesNotExist()
            rule.onNodeWithTag("wake_stop").performClick()
            rule.onNodeWithTag("wake_question").assertExists()
        }
        stop()
        assertEquals(0, wake.alarms.value.single().snoozes)
    }

    @Test
    fun withoutATaskItCanBeSnoozedAsOftenAsBefore() {
        wake.save(seven)
        repeat(5) {
            next()
            assertTrue(wake.canSnooze)
            wake.snooze()
            service!!.destroy()
        }
    }

    @Test
    fun stopOnTheNotificationGoesStraightToTheTask() {
        wake.save(with(WakeExtras(task = WakeTaskKind.MATHS)))
        next()
        ActivityScenario.launch<WakeActivity>(Intent(app, WakeActivity::class.java).setAction(WakeActivity.ACTION_TASK)).use {
            val (a, _, b) = question().split(' ')
            "${a.toInt() + b.toInt()}".forEach { d -> press("wake_key_$d") }
            press("wake_key_ok")
            assertFalse(wake.isRinging)
        }
    }

    @Test
    fun buttonsInOrder() {
        var solved = false
        val order = WakeTask.Order(listOf(3, 1, 4, 2), listOf(1, 2, 3, 4))
        show { WakeTaskPanel(WakeExtras(task = WakeTaskKind.ORDER), { solved = true }, {}, newTask = { order }) }.use {
            press("wake_key_3"); press("wake_key_2")
            rule.onNodeWithTag("wake_wrong").assertTextContains("Not right. Try again.")
            listOf(3, 1, 4).forEach { press("wake_key_$it") }
            assertFalse(solved)
            press("wake_key_2")
            assertTrue(solved)
        }
    }

    @Test
    fun afterStopItClosesByItself() {
        wake.save(seven)
        next()
        ActivityScenario.launch(WakeActivity::class.java).use { scenario ->
            lateinit var screen: WakeActivity
            scenario.onActivity { screen = it }
            press("wake_stop")
            rule.onNodeWithTag("wake_done").assertIsDisplayed()
            rule.waitUntil(10_000) { screen.isFinishing }
        }
    }

    @Test
    fun itStaysWhileTheSoundAfterStopPlaysAndThenCloses() {
        wake.save(with(WakeExtras(after = WakeExtras.BUILT_IN, afterMust = true)))
        next()
        ActivityScenario.launch(WakeActivity::class.java).use { scenario ->
            lateinit var screen: WakeActivity
            scenario.onActivity { screen = it }
            press("wake_stop")
            services()
            rule.waitForIdle()
            rule.onNodeWithTag("wake_must").assertExists()
            rule.mainClock.advanceTimeBy(60_000)
            assertFalse("it still plays", screen.isFinishing)
            softService!!.destroy()
            rule.waitUntil(10_000) { screen.isFinishing }
        }
    }

    @Test
    fun closeEndsTheSoundAfterStopUnlessItMustPlay() {
        for (must in listOf(false, true)) {
            wake.save(with(WakeExtras(after = WakeExtras.BUILT_IN, afterMust = must)))
            next()
            ActivityScenario.launch(WakeActivity::class.java).use { scenario ->
                lateinit var screen: WakeActivity
                scenario.onActivity { screen = it }
                press("wake_stop")
                services()
                rule.waitForIdle()
                while (shadowOf(app).nextStoppedService != null) Unit
                press("wake_close")
                assertTrue(screen.isFinishing)
                assertEquals(!must, generateSequence { shadowOf(app).nextStoppedService }.any { it.component?.className == WakeSoftService::class.java.name })
            }
            softService!!.destroy()
            wake.alarms.value.forEach { wake.delete(it.id) }
        }
    }

    @Test
    fun snoozeClosesTheScreen() {
        wake.save(seven)
        next()
        ActivityScenario.launch(WakeActivity::class.java).use { scenario ->
            lateinit var screen: WakeActivity
            scenario.onActivity { screen = it }
            press("wake_snooze")
            rule.waitUntil(5_000) { screen.isFinishing }
        }
    }

    private fun file(): ByteArray = ByteArrayOutputStream().also { WakeBackup(wake, sounds, app.cacheDir).write(it) }.toByteArray()
    private fun read(bytes: ByteArray) = WakeBackup(wake, sounds, app.cacheDir).read(bytes.inputStream())

    @Test
    fun aFileBringsAlarmsAndSoundsBackAndReplacesNothing() {
        val id = kept("sound mine", "My song")
        wake.save(with(WakeExtras(sound = id, volume = 50)).copy(name = "Exam"))
        wake.save(seven.copy(time = LocalTime.of(9, 0)))
        wake.setOn(2, false)
        val saved = wake.alarms.value
        val bytes = file()
        assertEquals("the same file twice", WakeBackup.Added(0, 2, 0), read(bytes))
        assertEquals(saved, wake.alarms.value)

        // Another phone, with an alarm of its own under the same number.
        saved.forEach { wake.delete(it.id) }
        sounds.file(id)!!.delete()
        wake.save(seven.copy(name = "Here"))
        assertEquals(WakeBackup.Added(2, 0, 0), read(bytes))
        assertEquals(listOf("Here", "Exam", ""), wake.alarms.value.map { it.name })
        assertEquals(listOf(true, true, false), wake.alarms.value.map { it.on })
        assertEquals("sound mine", sounds.file(wake.alarms.value[1].extras.sound)!!.readText())
        assertEquals("My song", sounds.name(id))
        assertEquals("the two that are on", 2, armed().size)
    }

    /** Profiles, looks and history travel too, but nothing from a file may keep an alarm from ringing. */
    @Test
    fun aFileBringsProfilesAndHistoryBackSwitchedOff() {
        wake.save(seven.copy(name = "A"))
        wake.save(seven.copy(name = "B", time = LocalTime.of(8, 0)))
        val b = wake.alarms.value.single { it.name == "B" }.id
        wake.setRules { WakeRules(QuietHours(on = true, from = LocalTime.of(1, 0)), listOf(WakeProfile("p", "Exams", setOf(b))), "p") }
        wake.settings.setLook(WakeLook(clock = WakeClock.ROUND.name))
        val bytes = file()
        wake.alarms.value.forEach { wake.delete(it.id) }
        wake.setRules { WakeRules() }
        wake.settings.setLook(WakeLook())
        // Its numbers are other ones now.
        wake.save(seven.copy(name = "Here", time = LocalTime.of(5, 0)))
        assertEquals(WakeBackup.Added(2, 0, 0), read(bytes))
        val rules = wake.settings.rules.value
        assertEquals("Exams", rules.profiles.single().name)
        assertEquals(setOf(wake.alarms.value.single { it.name == "B" }.id), rules.profiles.single().alarms)
        assertEquals(null, rules.activeProfile)
        assertEquals(false, rules.quiet.on)
        assertEquals(LocalTime.of(1, 0), rules.quiet.from)
        assertEquals(WakeClock.ROUND, wake.settings.look.value.face)
        assertTrue(wake.alarms.value.all { wake.skipped(it) == null })
    }

    @Test
    fun theOldAppsExportCanBeAdded() {
        val old = """{"version":1,"alarms":[
            {"id":"a","label":"Work","enabled":true,"hour":6,"minute":30,"repeat":"custom","customDays":[0,1],"soundId":"custom:x","volume":0.7,
             "fadeInSeconds":30,"snoozeMinutes":7,"vibration":"strong","preAlarm":{"enabled":true,"minutesBefore":7},
             "afterStop":{"enabled":true,"soundId":"builtin:rising-tone"},"wakeUpTask":{"type":"math","difficulty":"hard","rounds":2}},
            {"id":"b","hour":99,"minute":0},
            {"id":"c","enabled":false,"hour":8,"minute":0,"repeat":"weekends","wakeUpTask":{"type":"qr"}}],"settings":{},"profiles":[],"history":[]}"""
        assertEquals(WakeBackup.Added(2, 0, 1), read(old.toByteArray()))
        val (a, c) = wake.alarms.value
        assertEquals(setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY), a.days)
        assertEquals(
            WakeExtras(null, 70, 30, WakeVibration.STRONG, 7, WakeTone.RISING.id, WakeTaskKind.MATHS, WakeLevel.HARD, 2), a.extras,
        )
        assertTrue(a.snoozeMinutes % 5 == 0)
        assertFalse(c.on)
        assertEquals(WakeTaskKind.QR, c.extras.task)
        // Added by the version before, which knew less: the same alarm is not added a second time.
        wake.delete(a.id); wake.delete(c.id)
        wake.save(a.copy(id = 0, extras = WakeExtras(null, 70, 30, WakeVibration.STRONG, 10, WakeExtras.BUILT_IN, WakeTaskKind.MATHS, WakeLevel.HARD, 2)))
        assertEquals(WakeBackup.Added(1, 1, 1), read(old.toByteArray()))
    }

    @Test
    fun otherFilesAddNothing() {
        wake.save(seven)
        listOf("", "hello", "{}", "PK", "[1,2]", """{"alarms":[]}""").forEach { assertNull(it, read(it.toByteArray())) }
        assertNull(read(file().copyOf(60)))
        assertEquals(1, wake.alarms.value.size)
    }

    @Test
    fun todayShowsTheNextAlarm() {
        var opened = false
        show { NextAlarmRow(wake, LocalDate.of(2027, 3, 20)) { opened = true } }.use {
            rule.onNodeWithTag("next_alarm").assertDoesNotExist()
            wake.save(seven.copy(name = "Up"))
            wake.save(seven.copy(time = LocalTime.of(9, 0)))
            rule.waitForIdle()
            rule.onNodeWithTag("next_alarm_time", useUnmergedTree = true).assertTextContains("Tomorrow 07:00 · Up")
            rule.onNodeWithTag("next_alarm").performClick()
            assertTrue(opened)
        }
    }

    @Test
    fun theOptionsAreChosenInTheApp() {
        var done = false
        show { WakeEditScreen(wake, sounds, null) { done = true } }.use {
            rule.onNodeWithTag("wake_task_ORDER").assertDoesNotExist()
            listOf(
                "wake_more_options", "wake_volume_less", "wake_fade_30", "wake_vibration_STRONG", "wake_before_more", "wake_after_true",
                "wake_task_ORDER", "wake_level_MEDIUM", "wake_rounds_more", "wake_save",
            ).forEach(::press)
            assertTrue(done)
            assertEquals(
                WakeExtras(null, 90, 30, WakeVibration.STRONG, 5, WakeExtras.BUILT_IN, WakeTaskKind.ORDER, WakeLevel.MEDIUM, 2),
                wake.alarms.value.single().extras,
            )
        }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) = ActivityScenario.launch(ComponentActivity::class.java).onActivity { a ->
        a.setContentView(ComposeView(a).apply { setContent { DailyLifeTheme(Lang.EN) { content() } } })
    }
}
