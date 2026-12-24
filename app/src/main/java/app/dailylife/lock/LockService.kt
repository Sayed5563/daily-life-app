package app.dailylife.lock

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.GameLock
import app.dailylife.core.lock.LockDecision
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.NightLock
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.settings.AppSettings
import app.dailylife.limit.TimeLimitController
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Now on the wall clock of the user's place (falls back to the device zone). */
internal fun lockNow(container: AppContainer, settings: AppSettings): ZonedDateTime =
    ZonedDateTime.now(container.clock.withZone(settings.place?.zone ?: container.clock.zone))

/**
 * Watches which app comes to the front and covers it with [BlockActivity] when it is locked for the night, or is one of the
 * gaming apps and no gaming time is running. It also ends gaming time that nobody is playing any more.
 * It reads only the package name of window-change events, never anything on screen.
 */
class LockService : AccessibilityService() {
    private val container: AppContainer get() = (application as DailyLifeApp).container
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var settings: NightLockSettings? = null
    private var appSettings = AppSettings()
    private var state: LockState? = null
    private var limit: TimeLimitSession? = null
    private var limitLoaded = false
    private var lastForeground: String? = null

    /** The gaming app the user is in; our own block and Time's up screens over it do not count as leaving. */
    private var gameInFront: String? = null
    private var leftGameAt: Instant? = null
    private var lastWasBlockScreen = false
    private var lastLaunchPkg: String? = null
    private var lastLaunchAt: Instant? = null

    private val relock = Runnable { recheck() }

    /** Looks again after a skipped event: the app is still in front and it is still night. */
    private val skipped = Runnable { recheckForeground() }

    /** Bedtime has come: an app that was already open (Shorts scroll inside one window) is blocked now. */
    private val bedtimeCheck = Runnable {
        recheckForeground()
        scheduleBedtime()
    }

    /** Gaming time ran out with the app open. */
    private val gameOver = Runnable { recheckGame() }

    /** Away from the gaming app for a while: the time stops, counted up to when it was left. */
    private val away = Runnable { leftGameAt?.let(::endPlaying) }

    /** The bedtime delay does not run while the phone sleeps, so look again when the screen comes on. */
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                // Delays may not run while the phone sleeps, so this does not wait.
                if (gameInFront != null || leftGameAt != null) endPlaying(leftGameAt ?: container.clock.instant())
                return
            }
            recheckGame()
            recheckForeground()
            scheduleBedtime()
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            container.settings.settings.collect {
                val old = settings
                val oldGames = appSettings.gamingClosed to appSettings.gamingApps
                appSettings = it
                settings = it.lock
                scheduleRelock()
                scheduleBedtime()
                // First load, or a change that can lock the app in front (added app, new times, switched on).
                if (old == null || old != it.lock || oldGames != it.gamingClosed to it.gamingApps) recheckForeground()
            }
        }
        scope.launch {
            container.settings.lockState.collect {
                val first = state == null
                state = it
                scheduleRelock()
                if (first) recheckForeground()
            }
        }
        scope.launch {
            container.settings.activeLimit.collect {
                val first = !limitLoaded
                limit = it
                limitLoaded = true
                scheduleGameOver()
                // Read for the first time with any app open, or stopped with the game open.
                if (first) recheckForeground() else recheckGame()
            }
        }
        // System broadcasts still reach a not-exported receiver.
        ContextCompat.registerReceiver(this, screenOn, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** True once settings and lock state have been read; events before that are ignored. */
    internal val ready: Boolean get() = settings != null && state != null && limitLoaded

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val className = event.className?.toString()
        // A locked app always counts, whatever its window class (fail closed). For other packages only real
        // app windows count: the volume panel, shade and keyboard are not "the app in front".
        val locked = settings?.lockedPackages?.contains(pkg) == true || GameLock.isGame(pkg, appSettings)
        if (!locked && (className == null || !isActivity(pkg, className))) return
        lastForeground = pkg
        lastWasBlockScreen = pkg == packageName && className == BlockActivity::class.java.name
        trackGame(pkg, className)
        // Our own screens never trigger a block.
        if (pkg == packageName) return
        blockIfNeeded(pkg)
    }

    /** Runs the block decision again for the app last seen in front (never for our own screens). */
    private fun recheckForeground() {
        val pkg = lastForeground?.takeIf { it != packageName } ?: return
        // Opened before the settings were read, or picked while open: only now known to be a game.
        if (GameLock.isGame(pkg, appSettings)) gameInFront = pkg
        blockIfNeeded(pkg)
    }

    private fun recheckGame() {
        gameInFront?.let { blockIfNeeded(it) }
    }

    /** Keeps [gameInFront] and starts or stops the countdown to ending the time of someone who has left. */
    private fun trackGame(pkg: String, className: String?) {
        if (GameLock.isGame(pkg, appSettings)) {
            gameInFront = pkg
            leftGameAt = null
            handler.removeCallbacks(away)
        } else if (pkg == packageName && className != MainActivity::class.java.name) {
            return
        } else if (gameInFront != null) {
            gameInFront = null
            // Time started for a console or a computer never had one of these apps in front, and runs on.
            if (GameLock.playing(limit, container.clock.instant())) {
                leftGameAt = container.clock.instant()
                handler.removeCallbacks(away)
                handler.postDelayed(away, AWAY_MS)
            }
        }
    }

    private fun endPlaying(at: Instant) {
        handler.removeCallbacks(away)
        leftGameAt = null
        val session = limit ?: return
        // Time that has already run out has its own ending (the alarm, then the block screen).
        if (!appSettings.gamingClosed || !GameLock.playing(session, container.clock.instant())) return
        scope.launch {
            try {
                TimeLimitController(this@LockService, container).stop(at, only = session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LockService", "Ending the gaming time failed", e)
            }
        }
    }

    private fun scheduleGameOver() {
        handler.removeCallbacks(gameOver)
        val session = limit ?: return
        handler.postDelayed(gameOver, Duration.between(container.clock.instant(), session.endsAt).toMillis().coerceAtLeast(0))
    }

    private fun isActivity(pkg: String, className: String): Boolean = try {
        packageManager.getActivityInfo(ComponentName(pkg, className), 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    override fun onInterrupt() = Unit

    private fun blockIfNeeded(pkg: String) {
        val s = settings ?: return
        val st = state ?: return
        if (!limitLoaded) return
        val at = lockNow(container, appSettings)
        val night = NightLock.decide(pkg, at, s, st) is LockDecision.Block
        // Bedtime closed the app in the middle of playing.
        if (night && gameInFront == pkg) endPlaying(container.clock.instant())
        if (night || GameLock.closes(pkg, at, appSettings, limit)) {
            // Do not pile screens up: not while the block screen is in front, nor twice for one app in a burst.
            val now = container.clock.instant()
            val inBurst = pkg == lastLaunchPkg && lastLaunchAt != null && Duration.between(lastLaunchAt, now) < RELAUNCH_GUARD
            if (BlockActivity.showingFor == pkg || inBurst) {
                // Skipped, but never forgotten: if the app is still in front a moment later, look again.
                handler.removeCallbacks(skipped)
                handler.postDelayed(skipped, SKIP_RECHECK_MS)
                return
            }
            lastLaunchPkg = pkg
            lastLaunchAt = now
            startActivity(
                Intent(this, BlockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(BlockActivity.EXTRA_PKG, pkg)
                    .putExtra(BlockActivity.EXTRA_LABEL, appLabel(pkg)),
            )
        }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** When an unlock is running, look again the moment it ends. */
    private fun scheduleRelock() {
        handler.removeCallbacks(relock)
        val active = state?.active ?: return
        val delay = Duration.between(container.clock.instant(), active.until).toMillis().coerceAtLeast(0)
        handler.postDelayed(relock, delay)
    }

    /** Looks again at the next bedtime instant; re-armed whenever settings change and after each check. */
    private fun scheduleBedtime() {
        handler.removeCallbacks(bedtimeCheck)
        val s = settings ?: return
        val now = lockNow(container, appSettings)
        val delay = Duration.between(now, NightLock.nextBedtime(now, s)).toMillis().coerceAtLeast(0)
        handler.postDelayed(bedtimeCheck, delay)
    }

    private fun recheck() {
        // The unlock has just expired: a locked app still in front gets the block screen again.
        // Finishing the block screen after an unlock may bring the app back without any event of its own,
        // so when the block screen was the last window we saw, the app underneath is the unlocked one.
        val pkg = if (lastWasBlockScreen) state?.active?.pkg else lastForeground?.takeIf { it != packageName }
        blockIfNeeded(pkg ?: return)
    }

    override fun onDestroy() {
        handler.removeCallbacks(relock)
        handler.removeCallbacks(skipped)
        handler.removeCallbacks(bedtimeCheck)
        handler.removeCallbacks(gameOver)
        handler.removeCallbacks(away)
        runCatching { unregisterReceiver(screenOn) }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        val RELAUNCH_GUARD: Duration = Duration.ofMillis(1500)
        const val SKIP_RECHECK_MS = 1600L
        /** Long enough for a message or a call that is not answered. */
        const val AWAY_MS = 60_000L
    }
}
