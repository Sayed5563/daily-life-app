package app.dailylife.wake

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.QuietHours
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeProfile
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.limit.AlarmPlayer
import app.dailylife.ui.theme.DailyLifeTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager

/** The alarm's pages, by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = WakeTestApp::class, qualifiers = "w384dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WakeUiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<WakeTestApp>()
    private val wake get() = app.container.wake
    private val sounds get() = app.container.wakeSounds
    private val zoneBefore = TimeZone.getDefault()
    private val camera = qrCamera
    private val daily = DayOfWeek.entries.toSet()
    private val six = WakeAlarm(0, LocalTime.of(6, 0), "Six", daily)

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
        qrCamera = camera
        hour24 = true
    }

    private fun show(content: @Composable () -> Unit) = ActivityScenario.launch(ComponentActivity::class.java).onActivity { a ->
        a.setContentView(ComposeView(a).apply { setContent { DailyLifeTheme(Lang.EN) { content() } } })
    }

    private fun press(tag: String) {
        runCatching { rule.onNodeWithTag(tag).performScrollTo() }
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }

    private fun text(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)!!.joinToString()

    private fun ring() {
        val manager = app.getSystemService(AlarmManager::class.java)
        val a = shadowOf(manager).scheduledAlarms.minBy { it.triggerAtMs }
        app.time = maxOf(app.time, Instant.ofEpochMilli(a.triggerAtMs))
        val intent = shadowOf(a.operation).savedIntent
        manager.cancel(a.operation!!)
        WakeReceiver().onReceive(app, intent)
    }

    @Test fun aSkippedAlarmSaysSoInTheListAndWhenItIsSaved() {
        wake.save(six)
        show { WakePage(wake, {}, {}, {}) }.use {
            rule.onNodeWithTag("wake_skip_1").assertDoesNotExist()
            wake.setRules { it.copy(quiet = QuietHours(on = true)) }
            rule.waitForIdle()
            rule.onNodeWithTag("wake_skip_1").assertExists()
            rule.onNodeWithTag("wake_rings_in").assertTextContains("No alarm is set")
        }
        show { WakeEditScreen(wake, sounds, 1) {} }.use {
            rule.onNodeWithTag("wake_draft_skip").assertExists()
            press("wake_more_options"); press("wake_important")
            rule.onNodeWithTag("wake_draft_skip").assertDoesNotExist()
        }
    }

    @Test fun theQuickButtonsAndSwipingAway() {
        wake.save(six)
        show { WakePage(wake, {}, {}, {}) }.use {
            press("wake_quick_10")
            val quick = wake.alarms.value.last()
            assertEquals(LocalTime.of(22, 10), quick.time)
            assertTrue(quick.on)
            assertTrue(quick.days.isEmpty())
            rule.onNodeWithTag("wake_swipe_1").performScrollTo().performTouchInput { swipeLeft() }
            rule.waitUntil(HANG_GUARD_MS) { wake.alarms.value.size == 1 }
            assertEquals(quick.id, wake.alarms.value.single().id)
        }
    }

    @Test fun theTimer() {
        show { WakePage(wake, {}, {}, {}) }.use {
            press("wake_tab_TIMER"); press("timer_preset_15"); press("timer_start")
            assertEquals(app.time + Duration.ofMinutes(15), wake.timer!!.at)
            assertEquals("15:00", text("timer_left"))
            press("wake_tab_ALARMS")
            rule.onNodeWithTag("wake_none").assertExists()
            press("wake_tab_TIMER"); press("timer_cancel")
            assertNull(wake.timer)
        }
    }

    @Test fun aNewProfileStartsWithEveryAlarmAndShowsWhatItSilences() {
        wake.save(six); wake.save(six.copy(time = LocalTime.of(9, 0), name = "Nine"))
        show { WakeProfilesScreen(wake) {} }.use {
            press("wake_profile_add")
            val p = wake.settings.rules.value.profiles.single()
            assertEquals(setOf(1, 2), p.alarms)
            assertNull("adding one turns nothing on", wake.settings.rules.value.activeProfile)
            press("wake_profile_alarm_2")
            it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            rule.onNodeWithTag("wake_silenced").assertDoesNotExist()
            press("wake_profile_${p.id}")
            rule.onNodeWithTag("wake_silenced").assertExists()
            press("wake_profile_none")
            rule.onNodeWithTag("wake_silenced").assertDoesNotExist()
        }
    }

    @Test fun thePreviewGoesOnWithTheSoundAfterStop() {
        val played = mutableListOf<WakePart>()
        WakeSoftService.playerFactory = { _, p -> played += p; object : AlarmPlayer { override fun start() = Unit; override fun stop() = Unit } }
        try {
            wake.save(six.copy(extras = WakeExtras(after = WakeExtras.BUILT_IN, afterMust = true)))
            show { WakeEditScreen(wake, sounds, 1) {} }.use {
                press("wake_preview"); press("wake_stop")
                rule.onNodeWithTag("wake_done").assertIsDisplayed()
                rule.onNodeWithTag("wake_must").assertExists()
                assertEquals(2, played.size)
                rule.runOnUiThread { played.last().onEnd!!() }
                rule.waitForIdle()
                rule.onNodeWithTag("wake_previewing").assertDoesNotExist()
                // The cross ends it at any time.
                press("wake_preview"); press("wake_stop"); press("wake_preview_close")
                rule.onNodeWithTag("wake_previewing").assertDoesNotExist()
            }
            wake.save(wake.alarms.value.single().copy(extras = WakeExtras()))
            show { WakeEditScreen(wake, sounds, 1) {} }.use {
                press("wake_preview"); press("wake_stop")
                rule.onNodeWithTag("wake_previewing").assertDoesNotExist()
            }
        } finally { WakeSoftService.playerFactory = ::WakeSound }
    }

    @Test fun whatIsBehindMoreOptionsIsSaidInOneLine() {
        wake.save(six.copy(name = "Up", snoozeMinutes = 15, extras = WakeExtras(task = WakeTaskKind.MATHS, preMinutes = 5)))
        show { WakeEditScreen(wake, sounds, 1) {} }.use {
            rule.onNodeWithTag("wake_name").assertDoesNotExist()
            rule.onNodeWithTag("wake_more_options_sub", useUnmergedTree = true).assertTextContains("Up · Snooze 15m · Wake-up task: Maths · Gentle sound before")
            press("wake_more_options")
            rule.onNodeWithTag("wake_name").assertExists()
            press("wake_more_options")
            rule.onNodeWithTag("wake_name").assertDoesNotExist()
            press("wake_save_below")
        }
        // Closed or open, saving keeps all of it.
        assertEquals(WakeExtras(task = WakeTaskKind.MATHS, preMinutes = 5), wake.alarms.value.single().extras)
        assertEquals(15, wake.alarms.value.single().snoozeMinutes)
    }

    @Test fun everySettingsPageOpens() {
        wake.setRules { it.copy(profiles = listOf(WakeProfile("p", "Work", setOf())), activeProfile = null) }
        val opened = mutableListOf<String>()
        show { WakeSettingsScreen(wake, sounds, { opened += it }) {} }.use {
            listOf("profiles", "quiet", "look", "defaults", "history").forEach { press("wake_open_$it") }
            assertEquals(listOf("profiles", "quiet", "look", "defaults", "history"), opened)
            press("wake_24")
            assertFalse(hour24)
        }
        show { WakeLookScreen(wake, sounds) {} }.use {
            press("wall_TIDE"); press("accent_GREEN"); press("clock_ROUND"); press("wake_look_preview")
            rule.onNodeWithTag("wake_previewing").assertIsDisplayed()
            press("wake_preview_close")
            rule.onNodeWithTag("wake_previewing").assertDoesNotExist()
            val look = wake.settings.look.value
            assertEquals(listOf(WakeWallpaper.TIDE, WakeAccent.GREEN, WakeClock.ROUND), listOf(look.wall, look.tint, look.face))
        }
        show { WakeDefaultsScreen(wake, sounds) {} }.use {
            press("wake_default_snooze_20")
            assertEquals(20, wake.settings.defaults.value.snoozeMinutes)
        }
        show { WakeHistoryScreen(wake, {}) {} }.use { rule.onNodeWithTag("wake_history_none").assertExists() }
    }

    @Test fun historyShowsWhatHappened() {
        wake.save(six); ring(); wake.stop()
        show { WakeHistoryScreen(wake, {}) {} }.use {
            rule.onNodeWithTag("wake_entry").assertExists()
            assertEquals("1", text("wake_streak"))
            press("wake_history_clear"); press("wake_history_clear_yes")
            rule.onNodeWithTag("wake_history_none").assertExists()
            assertEquals(1, wake.alarms.value.size)
        }
    }

    private fun ringQr(code: String?) {
        wake.save(six.copy(extras = WakeExtras(task = WakeTaskKind.QR, qr = code)))
        ring()
        assertTrue(wake.isRinging)
    }

    @Test fun theRightCodeStopsTheAlarmAndAnotherDoesNot() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        var scan: (String) -> Unit = {}
        qrCamera = { code, _ -> scan = code }
        ringQr("tube")
        ActivityScenario.launch(WakeActivity::class.java).use {
            press("wake_stop")
            rule.runOnIdle { scan("other") }
            rule.waitForIdle()
            assertTrue(wake.isRinging)
            rule.onNodeWithTag("wake_wrong").assertTextContains("different code", substring = true)
            rule.onNodeWithTag("wake_qr_other").assertDoesNotExist()
            rule.runOnIdle { scan(" tube ") }
            rule.waitForIdle()
            assertFalse(wake.isRinging)
        }
    }

    /** Camera not allowed: nothing to press, the sum comes by itself after a minute. */
    @Test fun withNoCameraTheSumComesAfterAMinute() {
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA)
        ringQr("tube")
        ActivityScenario.launch<WakeActivity>(Intent(app, WakeActivity::class.java).setAction(WakeActivity.ACTION_TASK)).use {
            rule.onNodeWithTag("wake_qr_wait").assertExists()
            rule.onNodeWithTag("wake_question").assertDoesNotExist()
            var gone = 0L
            while (gone < 61_000 && runCatching { rule.onNodeWithTag("wake_question").assertExists() }.isFailure) {
                shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(5)); rule.mainClock.advanceTimeBy(5_000); gone += 5_000
            }
            rule.onNodeWithTag("wake_question").assertExists()
            assertTrue(wake.isRinging)
            solve()
            assertFalse(wake.isRinging)
        }
    }

    private fun solve() {
        val (a, _, b) = text("wake_question").split(' ')
        "${a.toInt() + b.toInt()}".forEach { d -> press("wake_key_$d") }
        press("wake_key_ok")
    }

    @Test fun aCameraThatBreaksAndOneThatNeverReads() {
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
        var open = Duration.ZERO
        var other = 0
        var broken: () -> Unit = {}
        qrCamera = { _, fail -> broken = fail }
        show { QrPanel("tube", { open }, {}, { other++ }, {}, {}) }.use {
            rule.onNodeWithTag("wake_qr_other").assertDoesNotExist()
            open = Duration.ofSeconds(60)
            rule.waitUntil(HANG_GUARD_MS) { rule.mainClock.advanceTimeBy(300); runCatching { rule.onNodeWithTag("wake_qr_other").assertExists() }.isSuccess }
            assertEquals("a working camera stays until the user wants the sum", 0, other)
            rule.runOnIdle { broken() }
            rule.waitForIdle()
            assertEquals(1, other)
        }
        // A clock that cannot be read must not keep the user in either.
        show { QrPanel("tube", { error("no clock") }, {}, {}, {}, {}) }.use { rule.onNodeWithTag("wake_qr_other").assertExists() }
    }

    @Test fun codesAreReadFromACameraPicture() {
        fun picture(text: String, format: BarcodeFormat, sideways: Boolean): String? {
            val code = MultiFormatWriter().encode(text, format, 400, 300)
            val w = 640; val h = 480; val stride = 672
            val grey = ByteArray(stride * h) { 127.toByte() }
            for (y in 0 until h) for (x in 0 until w) {
                val (cx, cy) = if (sideways) (y - 40) to (x - 170) else (x - 120) to (y - 90)
                grey[y * stride + x] = if (cx in 0 until code.width && cy in 0 until code.height && code[cx, cy]) 0 else -1
            }
            val frames = QrFrames()
            return frames.read(grey, stride, w, h) ?: frames.read(grey, stride, w, h)
        }
        assertEquals("hello", picture("hello", BarcodeFormat.QR_CODE, false))
        assertEquals("5901234123457", picture("5901234123457", BarcodeFormat.EAN_13, false))
        assertEquals("held upright, a barcode lies sideways in the picture", "5901234123457", picture("5901234123457", BarcodeFormat.EAN_13, true))
        assertNull(QrFrames().read(ByteArray(640 * 480), 640, 640, 480))
    }

    @Test fun aCodeCanBeTypedAndAnAlarmCopied() {
        wake.save(six)
        show { WakeEditScreen(wake, sounds, 1) {} }.use {
            press("wake_more_options"); press("wake_task_QR"); press("wake_qr_type")
            rule.onNodeWithTag("wake_qr_text").performScrollTo().performTextInput("tube")
            press("wake_copy")
            val copy = wake.alarms.value.last()
            assertEquals(2, wake.alarms.value.size)
            assertEquals("tube", copy.extras.qr)
            assertNull("the first one is as it was", wake.alarms.value.first().extras.qr)
        }
    }
}
