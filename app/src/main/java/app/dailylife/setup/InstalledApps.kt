package app.dailylife.setup

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build

data class AppEntry(val pkg: String, val label: String)

private const val OWN_PACKAGE = "app.dailylife"
private const val SETTINGS_PACKAGE = "com.android.settings"

/**
 * Apps with a launcher icon, minus web browsers, this app and system Settings: the apps worth locking at night.
 * Sorted by name.
 */
fun lockableApps(pm: PackageManager, ownPackage: String = OWN_PACKAGE): List<AppEntry> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val browsers = pm.query(Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")), PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName }
        .toSet()
    return pm.query(launcher, 0)
        .filter { it.activityInfo != null }
        .filter { it.activityInfo.packageName !in browsers }
        .filter { it.activityInfo.packageName != ownPackage && it.activityInfo.packageName != SETTINGS_PACKAGE }
        .distinctBy { it.activityInfo.packageName }
        .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .sortedBy { it.label.lowercase() }
}

private fun PackageManager.query(intent: Intent, flags: Int): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= 33) {
        queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
    } else {
        @Suppress("DEPRECATION")
        queryIntentActivities(intent, flags)
    }
