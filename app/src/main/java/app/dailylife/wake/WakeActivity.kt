package app.dailylife.wake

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
import androidx.compose.runtime.setValue
import app.dailylife.DailyLifeApp
import app.dailylife.ui.AppLanguage
import app.dailylife.ui.LanguageHost
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * The ringing alarm, over the lock screen. It also has to open before the first unlock after a restart, so it reads
 * nothing but [WakeAlarms]; it is a plain activity because AppCompat may look up its language in locked storage.
 */
class WakeActivity : ComponentActivity() {
    private val wake get() = (application as DailyLifeApp).container.wake

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val language = AppLanguage(wake.lang)
        setContent {
            LanguageHost(language) {
                DailyLifeTheme(language.shown) {
                    val alarms by wake.alarms.collectAsState()
                    val ringing = alarms.filter { it.ringing != null }
                    // Kept for the moment the screen needs to close, so it does not go blank first.
                    var shown by remember { mutableStateOf(ringing) }
                    if (ringing.isNotEmpty()) shown = ringing
                    // Answered here, from the notification, or it gave up.
                    LaunchedEffect(ringing.isEmpty()) { if (ringing.isEmpty()) finish() }
                    var time by remember { mutableStateOf(clockTime()) }
                    LaunchedEffect(Unit) {
                        while (true) {
                            delay(1_000)
                            time = clockTime()
                        }
                    }
                    WakeRingScreen(time, shown, onSnooze = wake::snooze, onStop = wake::stop)
                }
            }
        }
    }

    private fun clockTime(): LocalTime = wake.now().atZone(ZoneId.systemDefault()).toLocalTime()
}
