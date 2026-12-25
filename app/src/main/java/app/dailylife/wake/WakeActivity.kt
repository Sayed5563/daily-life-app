package app.dailylife.wake

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.dailylife.DailyLifeApp
import app.dailylife.ui.AppLanguage
import app.dailylife.ui.LanguageHost
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The ringing alarm, over the lock screen. It also has to open before the first unlock after a restart, so it reads
 * nothing but [WakeAlarms]; it is a plain activity because AppCompat may look up its language in locked storage.
 */
class WakeActivity : ComponentActivity() {
    private var toTask by mutableStateOf(false)
    private val wake get() = (application as DailyLifeApp).container.wake

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WakeLog.add(this, "Alarm screen opened")
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Back does nothing: the way out is Stop or Snooze.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        toTask = intent.action == ACTION_TASK
        val language = AppLanguage(wake.lang)
        setContent {
            LanguageHost(language) {
                DailyLifeTheme(language.shown) {
                    val alarms by wake.alarms.collectAsState()
                    val ringing = alarms.filter { it.ringing != null }
                    // Kept for the moment the screen needs to close, so it does not go blank first.
                    var shown by remember { mutableStateOf(ringing) }
                    if (ringing.isNotEmpty()) shown = ringing
                    // Stopped here: it says so for a moment, or while the sound after Stop plays. Otherwise it closes at once.
                    var stopped by rememberSaveable { mutableStateOf(false) }
                    var soundAfter by rememberSaveable { mutableStateOf(false) }
                    val sound by WakeSoftService.now.collectAsState()
                    LaunchedEffect(ringing.isEmpty(), stopped) {
                        when {
                            ringing.isNotEmpty() -> {
                                stopped = false
                                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            }
                            !stopped -> finish()
                            else -> {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                // Followed here and not on the screen, which may be dark by now: it closes by itself all the same.
                                if (soundAfter) {
                                    withTimeoutOrNull(START_MS) { WakeSoftService.now.first { it == WakeSoftService.Kind.AFTER } }
                                    WakeSoftService.now.first { it != WakeSoftService.Kind.AFTER }
                                }
                                delay(DONE_MS)
                                finish()
                            }
                        }
                    }
                    var time by remember { mutableStateOf(clockTime()) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            delay(1_000)
                            time = clockTime()
                        }
                    }
                    val look by wake.settings.look.collectAsState()
                    val photo = rememberWakePhoto(wake.settings, look)
                    if (ringing.isEmpty() && stopped) {
                        WakeDoneScreen(
                            time, sound == WakeSoftService.Kind.AFTER, { WakeSoftService.hush(this); finish() },
                            look, photo, must = WakeSoftService.must,
                        )
                    } else {
                        WakeRingScreen(
                            time, shown, onSnooze = wake::snooze, onStop = { soundAfter = shown.any { it.extras.after != null }; stopped = true; wake.stop() }, toTask = toTask,
                            look = look, photo = photo, qr = QrTask(look.qr, wake::scannedFor), onWrong = wake::wrongAnswer,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        toTask = intent.action == ACTION_TASK
    }

    private fun clockTime(): LocalTime = wake.now().atZone(ZoneId.systemDefault()).toLocalTime()

    companion object {
        /** Stop was pressed on the notification of an alarm with a wake-up task. */
        const val ACTION_TASK = "app.dailylife.WAKE_TASK"
        private const val DONE_MS = 2_000L
        /** The sound after Stop begins well within this, or not at all. */
        private const val START_MS = 8_000L
    }
}
