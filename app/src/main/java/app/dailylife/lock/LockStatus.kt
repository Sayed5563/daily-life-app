package app.dailylife.lock

import android.content.Context
import android.provider.Settings

private val LOCK_SERVICE_NAMES = setOf(
    "app.dailylife/.lock.LockService",
    "app.dailylife/app.dailylife.lock.LockService",
)

/** True when the night-lock accessibility service is switched on in system settings. */
fun isLockServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    return enabled.split(':').any { entry -> LOCK_SERVICE_NAMES.any { it.equals(entry.trim(), ignoreCase = true) } }
}
