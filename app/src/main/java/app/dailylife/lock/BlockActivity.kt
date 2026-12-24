package app.dailylife.lock

import app.dailylife.ui.motion.MotionWatcher
import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.lifecycleScope
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.alarm.Notifications
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.GameLock
import app.dailylife.core.lock.LockDecision
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.NightLock
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Lang
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.Things
import app.dailylife.data.Book
import app.dailylife.limit.TimeLimitController
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Minutes left today, and whether one thing has to be done first. */
private data class GamingToday(val left: Int, val locked: Boolean)

/**
 * The calm screen that covers a locked app: a gaming app while no time is running ([GameScreen]), or any locked app at night.
 * At night it offers the book first; the only way past is
 * the deliberate unlock (wait, then type the sentence). Leaving the screen always cancels the wait.
 */
class BlockActivity : AppCompatActivity() {
    private val container get() = (application as DailyLifeApp).container
    private var pkg by mutableStateOf("")
    private var label by mutableStateOf("")
    private var ready by mutableStateOf(false)
    private var settings by mutableStateOf(AppSettings())
    private var state by mutableStateOf(LockState())
    private var limit by mutableStateOf<TimeLimitSession?>(null)
    private var gaming by mutableStateOf<GamingToday?>(null)
    private var gamingWatch: Job? = null
    private var book by mutableStateOf<Book?>(null)
    private var now by mutableStateOf(ZonedDateTime.now())
    private var typed by mutableStateOf("")
    private var wrong by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readExtras(intent)
        // Back goes Home, never back to the blocked app.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = done()
        })
        MotionWatcher.attach(this)
        setContent {
            val language = LocalConfiguration.current.locales[0].language
            val lang = if (language == "ar") Lang.AR else Lang.EN
            DailyLifeTheme(lang) { BlockContent(lang) }
        }
        // A wait left over from an earlier visit must never count: clear it before showing anything.
        lifecycleScope.launch {
            container.settings.updateLock { NightLock.cancelWait(it) }
            settings = container.settings.settings.first()
            state = container.settings.lockState.first()
            limit = container.settings.activeLimit.first()
            now = lockNow(container, settings)
            ready = true
            launch { container.settings.settings.collect { settings = it } }
            launch { container.library.currentBook.collect { book = it } }
            launch { container.settings.lockState.collect { state = it } }
            launch { container.settings.activeLimit.collect { limit = it } }
        }
        tick()
        if (autoTick) lifecycleScope.launch {
            while (true) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    /** Moves the on-screen clock (countdown, breathing ring, submit gate) to the current time. */
    internal fun tick() {
        now = lockNow(container, settings)
    }

    /** The service asks again while we are open (another locked app, or relaunch): start clean. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
        if (showingFor != null) showingFor = pkg
        cancelWait()
    }

    private fun readExtras(intent: Intent) {
        pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        label = intent.getStringExtra(EXTRA_LABEL) ?: pkg
        typed = ""
        wrong = false
    }

    @androidx.compose.runtime.Composable
    private fun BlockContent(lang: Lang) {
        if (!ready) return
        val decision = NightLock.decide(pkg, now, settings.lock, state)
        if (decision !is LockDecision.Block && GameLock.closes(pkg, now, settings, limit)) {
            val today = gaming ?: return
            GameScreen(
                label, GameLock.door(limit, now.toInstant(), today.left, today.locked), today.left,
                onPlay = ::play, onList = ::openList, onDone = ::done,
            )
            return
        }
        if (decision !is LockDecision.Block) {
            // Unlocked (or no longer night): nothing to block, hand the screen back.
            androidx.compose.runtime.LaunchedEffect(Unit) { finish() }
            return
        }
        val wait = state.wait
        if (wait == null) {
            BlockScreen(
                appLabel = label,
                book = book,
                unlocksLeft = decision.unlocksLeft,
                wakeText = wakeText(),
                onReadInstead = ::readInstead,
                onUnlock = ::startWait,
            )
        } else {
            val endsAt = wait.since.plusSeconds(NightLock.WAIT_SECONDS)
            val left = Duration.between(now.toInstant(), endsAt)
            UnlockScreen(
                appLabel = label,
                unlocksLeft = decision.unlocksLeft,
                secondsLeft = ((left.toMillis() + 999) / 1000).coerceIn(0, NightLock.WAIT_SECONDS).toInt(),
                breath = (now.toInstant().toEpochMilli() % BREATH_MS).toFloat() / BREATH_MS,
                sentence = NightLock.sentence(label, lang),
                typed = typed,
                wrong = wrong,
                canSubmit = NightLock.canSubmit(now.toInstant(), state),
                onTyped = { typed = it; wrong = false },
                onSubmit = { submit(lang) },
                onClose = ::cancelWait,
                onReadInstead = ::readInstead,
            )
        }
    }

    /** Read again on every visit: this screen can outlive the day it was opened on. */
    private fun watchGaming() {
        gamingWatch?.cancel()
        gamingWatch = lifecycleScope.launch {
            val s = container.settings.settings.first()
            val today = lockNow(container, s).toLocalDate()
            // Time that ran out on an earlier day and was never answered is not today's "Time's up".
            container.settings.activeLimit.first()?.let {
                val zone = lockNow(container, s).zone
                if (it.blockId == GamingBudget.ID && it.startedAt.atZone(zone).toLocalDate() != today && !GameLock.playing(it, container.clock.instant())) {
                    controller.stop(only = it)
                }
            }
            combine(container.settings.settings, container.logs.logs(today, today), container.plan.doneBlockIds(today)) { set, logs, done ->
                GamingToday(
                    GamingBudget.left(set.gamingMinutes, GamingBudget.used(logs.limits.filter { it.first == today }.map { it.second })),
                    GamingBudget.locked(set.gamingWaits, Things.on(today, set.things), done),
                )
            }.collect { gaming = it }
        }
    }

    private val controller by lazy { TimeLimitController(applicationContext, container) }

    /** The session makes this screen hand the app back by itself. */
    private fun play() {
        lifecycleScope.launch { controller.startGaming() }
    }

    private fun done() {
        val over = limit?.takeIf { !GameLock.playing(it, container.clock.instant()) }
        // Not tied to the screen, which closes now: the alarm has to stop ringing.
        if (over != null) lifecycleScope.launch(NonCancellable) { controller.stop(only = over) }
        goHome()
    }

    private fun openList() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun wakeText() = settings.lock.wake.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))

    private fun startWait() {
        lifecycleScope.launch {
            val at = lockNow(container, settings)
            container.settings.updateLock { NightLock.startWait(pkg, at, settings.lock, it) ?: it }
        }
    }

    private fun submit(lang: Lang) {
        lifecycleScope.launch {
            val at = lockNow(container, settings)
            var accepted = false
            container.settings.updateLock { st ->
                NightLock.submit(typed, label, lang, at, settings.lock, st)?.also { accepted = true } ?: st
            }
            if (!accepted) wrong = true
        }
    }

    private fun cancelWait() {
        // Not tied to the screen's life: the wait must be gone even if we are being destroyed.
        lifecycleScope.launch(NonCancellable) { container.settings.updateLock { NightLock.cancelWait(it) } }
        typed = ""
        wrong = false
    }

    override fun onResume() {
        super.onResume()
        showingFor = pkg
        watchGaming()
    }

    override fun onPause() {
        showingFor = null
        super.onPause()
    }

    override fun onStop() {
        cancelWait()
        super.onStop()
    }

    private fun readInstead() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(Notifications.EXTRA_ROUTE, Notifications.ROUTE_READING)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        finish()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }

    companion object {
        /** The package the block screen is resumed for, or null; the service does not stack another on it. */
        @Volatile internal var showingFor: String? = null
        const val EXTRA_PKG = "pkg"
        const val EXTRA_LABEL = "label"
        /** Tests turn the timer off and call [tick] themselves; a free-running timer never lets Compose go idle. */
        internal var autoTick = true
        private const val TICK_MS = 250L
        private const val BREATH_MS = 8000L
    }
}
