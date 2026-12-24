package app.dailylife.limit

import app.dailylife.ui.motion.MotionWatcher
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import app.dailylife.DailyLifeApp
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import app.dailylife.core.prayer.NextPrayer
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.settings.Lang
import app.dailylife.today.blockName
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shown over the lock screen when a time limit ends. Rings until Stop or the extension, even if backgrounded. */
class TimeUpActivity : AppCompatActivity() {
    private val container get() = (application as DailyLifeApp).container
    private lateinit var controller: TimeLimitController
    private var sound: AlarmPlayer? = null
    private var session by mutableStateOf<TimeLimitSession?>(null)
    private var thing by mutableStateOf<String?>(null)
    private var watch: Job? = null
    /** Stop or the extension was tapped: the screen closes once that is saved. */
    private var closing = false
    private var block by mutableStateOf<Block?>(null)
    private var next by mutableStateOf<NextPrayer?>(null)
    private var now by mutableStateOf<ZonedDateTime?>(null)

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
        // Back does nothing: the way out is Stop or the one extension.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        MotionWatcher.attach(this)
        setContent {
            val language = LocalConfiguration.current.locales[0].language
            DailyLifeTheme(if (language == "ar") Lang.AR else Lang.EN) {
                val s = session
                val at = now
                if (s != null && at != null) {
                    val played = Duration.between(s.startedAt, at.toInstant()).toMinutes().toInt().coerceAtLeast(0)
                    TimeUpScreen(
                        blockName = thing ?: block?.let { blockName(it) } ?: stringResource(R.string.limit_fallback_name),
                        minutesPlayed = played,
                        session = s,
                        isThing = thing != null,
                        nextPrayer = next,
                        now = at,
                        onStop = ::stopTapped,
                        onExtend = ::extendTapped,
                    )
                }
            }
        }
        load()
    }

    /** A second Time's up while this screen is still open: show the current session, not the old one. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            val s = container.settings.activeLimit.first()
            if (s == null) {
                stopSound()
                finish()
                return@launch
            }
            // The announcement may still be in the shade; the screen and sound take over from it.
            Notifications.cancelLimitUp(this@TimeUpActivity)
            thing = controller.thingOf(s)?.name
            block = controller.blockFor(s.blockId)
            val settings = container.settings.settings.first()
            val at = ZonedDateTime.now(container.clock.withZone(settings.place?.zone ?: container.clock.zone))
            now = at
            next = settings.place?.let { place ->
                fun day(d: java.time.LocalDate) =
                    PrayerSchedule.day(d, place.coordinates, place.zone, settings.nudges, settings.highLat)
                PrayerSchedule.next(at, day(at.toLocalDate()), day(at.toLocalDate().plusDays(1)))
            }
            session = s
            if (sound == null) sound = playerFactory(this@TimeUpActivity).also { it.start() }
            // Ended elsewhere (Play was pressed, or it was stopped on Today): nothing is left to ring for.
            watch?.cancel()
            watch = lifecycleScope.launch {
                container.settings.activeLimit.first { it?.startedAt != s.startedAt }
                if (!closing) {
                    stopSound()
                    finish()
                }
            }
        }
    }

    internal fun stopTapped() = finishWith { controller.stop(only = session) }

    internal fun extendTapped() = finishWith { controller.extend() }

    private fun stopSound() {
        sound?.stop()
        sound = null
    }

    private fun finishWith(action: suspend () -> Unit) {
        closing = true
        stopSound()
        // Finish only once the change is saved.
        lifecycleScope.launch {
            action()
            finish()
        }
    }

    override fun onDestroy() {
        stopSound()
        super.onDestroy()
    }

    companion object {
        /** Tests replace this with a fake player. */
        internal var playerFactory: (android.content.Context) -> AlarmPlayer = { AlarmSound(it) }
    }
}
