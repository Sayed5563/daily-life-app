package app.dailylife.limit

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.lifecycleScope
import app.dailylife.DailyLifeApp
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import app.dailylife.core.settings.Lang
import app.dailylife.today.blockName
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shown over the lock screen when a time limit ends. Rings and vibrates until Stop or the extension. */
class TimeUpActivity : AppCompatActivity() {
    private val container get() = (application as DailyLifeApp).container
    private lateinit var controller: TimeLimitController
    internal var sound: AlarmSound? = null
    private var session by mutableStateOf<TimeLimitSession?>(null)
    private var block by mutableStateOf<Block?>(null)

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
        controller = TimeLimitController(this, container)

        setContent {
            val language = LocalConfiguration.current.locales[0].language
            DailyLifeTheme(if (language == "ar") Lang.AR else Lang.EN) {
                val s = session
                if (s != null) {
                    val played = Duration.between(s.startedAt, container.clock.instant()).toMinutes().toInt().coerceAtLeast(0)
                    TimeUpScreen(
                        blockName = block?.let { blockName(it) } ?: androidx.compose.ui.res.stringResource(app.dailylife.R.string.add_limit),
                        minutesPlayed = played,
                        session = s,
                        onStop = { finishWith { controller.stop() } },
                        onExtend = { finishWith { controller.extend() } },
                    )
                }
            }
        }

        lifecycleScope.launch {
            val s = container.settings.activeLimit.first()
            if (s == null) {
                finish()
                return@launch
            }
            block = controller.blockFor(s.blockId)
            session = s
            sound = AlarmSound(this@TimeUpActivity).also { it.start() }
        }
    }

    private fun finishWith(action: suspend () -> Unit) {
        sound?.stop()
        // Run on the application scope-free lifecycle: finish only after the work is saved.
        lifecycleScope.launch {
            action()
            finish()
        }
    }

    override fun onDestroy() {
        sound?.stop()
        sound = null
        super.onDestroy()
    }
}
