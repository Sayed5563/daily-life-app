package app.dailylife.lock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.lock.LockDecision
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.NightLock
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.settings.AppSettings
import java.time.Duration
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

    private val relock = Runnable { recheck() }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            container.settings.settings.collect {
                appSettings = it
                settings = it.lock
                scheduleRelock()
            }
        }
        scope.launch {
            container.settings.lockState.collect {
                state = it
                scheduleRelock()
            }
        }
    }

    /** True once settings and lock state have been read; events before that are ignored. */
    internal val ready: Boolean get() = settings != null && state != null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val previous = lastForeground
        lastForeground = pkg
        // Our own screens never trigger a block, and the block screen already in front is not re-launched.
        if (pkg == packageName || previous == packageName) return
        blockIfNeeded(pkg)
    }

    override fun onInterrupt() = Unit

    private fun blockIfNeeded(pkg: String) {
        val s = settings ?: return
        val st = state ?: return
        if (NightLock.decide(pkg, lockNow(container, appSettings), s, st) is LockDecision.Block) {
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

    private fun recheck() {
        // The unlock has just expired: a locked app still in front gets the block screen again.
        // If our own screen was the last window we saw, the app just unlocked is the one underneath.
        val pkg = lastForeground?.takeIf { it != packageName } ?: state?.active?.pkg ?: return
        blockIfNeeded(pkg)
    }

    override fun onDestroy() {
        handler.removeCallbacks(relock)
        scope.cancel()
        super.onDestroy()
    }
}
