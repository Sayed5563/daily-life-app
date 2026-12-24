package app.dailylife.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.os.UserManagerCompat
import app.dailylife.DailyLifeApp
import app.dailylife.wake.WakeBoot
import app.dailylife.wake.WakeLog
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/**
 * Re-plans every alarm after a reboot, an app update or a clock/time-zone change. Runs before the first unlock too
 * (direct boot), when it only re-arms alarms from the device-protected copy.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> WakeBoot.told(context, "restarted, not unlocked yet")
            Intent.ACTION_BOOT_COMPLETED -> WakeBoot.told(context, "restarted and unlocked")
            else -> WakeLog.add(context, "Phone told the app: ${intent.action?.substringAfterLast('.')}")
        }
        // The alarm clock first, and on its own: it needs no unlock and must not depend on the rest going well.
        try {
            (context.applicationContext as DailyLifeApp).container.wake.sync()
        } catch (e: Exception) {
            WakeLog.add(context, "Setting the alarms failed", e)
        }
        if (!UserManagerCompat.isUserUnlocked(context)) {
            // Restarted and not yet unlocked (LOCKED_BOOT_COMPLETED): only the device-protected copy can be read.
            // BOOT_COMPLETED after the unlock re-plans everything.
            val app = context.applicationContext as DailyLifeApp
            try {
                AlarmScheduler(app, app.container).armFromMirror(app.container.clock.millis())
            } catch (e: Exception) {
                Log.e("SystemEventsReceiver", "Re-arming from the boot copy failed", e)
            }
            return
        }
        runAsync(context) { app ->
            // Rescheduling happens in runAsync; a zone change may also mean the city is out of date.
            if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) checkZone(app)
        }
    }

    /**
     * Raises the "check your city" notice when the phone's zone no longer keeps the city's clock, and drops it when
     * the phone is back on the city's clock. The city itself is never changed here.
     */
    private suspend fun checkZone(app: DailyLifeApp) {
        val place = app.container.settings.settings.first().place ?: return
        app.container.settings.setZoneChangedNotice(ZoneId.systemDefault().rules != place.zone.rules)
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
