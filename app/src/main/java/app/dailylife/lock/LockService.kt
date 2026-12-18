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
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.lock.LockDecision
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.NightLock
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.settings.AppSettings
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Now on the wall clock of the user's place (falls back to the device zone). */
internal fun lockNow(container: AppContainer, settings: AppSettings): ZonedDateTime =
    ZonedDateTime.now(container.clock.withZone(settings.place?.zone ?: container.clock.zone))

/**
 * Watches which app comes to the front and, at night, covers a locked app with [BlockActivity].
 * It reads only the package name of window-change events, never anything on screen.
 */
class LockService : AccessibilityService() {
    private val container: AppContainer get() = (application as DailyLifeApp).container
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var settings: NightLockSettings? = null
    private var appSettings = AppSettings()
    private var state: LockState? = null
    private var lastForeground: String? = null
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

    /** The bedtime delay does not run while the phone sleeps, so look again when the screen comes on. */
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            recheckForeground()
            scheduleBedtime()
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            container.settings.settings.collect {
                val old = settings
                appSettings = it
                settings = it.lock
                scheduleRelock()
                scheduleBedtime()
                // First load, or a change that can lock the app in front (added app, new times, switched on).
                if (old == null || old != it.lock) recheckForeground()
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
        // System broadcasts still reach a not-exported receiver.
        ContextCompat.registerReceiver(this, screenOn, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** True once settings and lock state have been read; events before that are ignored. */
    internal val ready: Boolean get() = settings != null && state != null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val className = event.className?.toString()
        // A locked app always counts, whatever its window class (fail closed). For other packages only real
        // app windows count: the volume panel, shade and keyboard are not "the app in front".
        val locked = settings?.lockedPackages?.contains(pkg) == true
        if (!locked && (className == null || !isActivity(pkg, className))) return
        lastForeground = pkg
        lastWasBlockScreen = pkg == packageName && className == BlockActivity::class.java.name
        // Our own screens never trigger a block.
        if (pkg == packageName) return
        blockIfNeeded(pkg)
    }

    /** Runs the block decision again for the app last seen in front (never for our own screens). */
    private fun recheckForeground() {
        lastForeground?.takeIf { it != packageName }?.let { blockIfNeeded(it) }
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
        if (NightLock.decide(pkg, lockNow(container, appSettings), s, st) is LockDecision.Block) {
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
        runCatching { unregisterReceiver(screenOn) }
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        val RELAUNCH_GUARD: Duration = Duration.ofMillis(1500)
        const val SKIP_RECHECK_MS = 1600L
    }
}
