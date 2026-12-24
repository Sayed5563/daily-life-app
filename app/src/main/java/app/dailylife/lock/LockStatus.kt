package app.dailylife.lock

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** True when the night-lock accessibility service is switched on in system settings. */
fun isLockServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    // The context's own package: the test app is a different app from the real one.
    val own = ComponentName(context.packageName, LockService::class.java.name).flattenToString()
    return enabled.split(':').any { ComponentName.unflattenFromString(it.trim())?.flattenToString().equals(own, ignoreCase = true) }
}
