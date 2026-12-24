package app.dailylife.wake

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.setup.appNotificationSettingsIntent
import app.dailylife.setup.batteryAllowed
import app.dailylife.setup.notificationsGranted

/** Something on the phone that would keep an alarm quiet, late or hidden. Most serious first. */
enum class WakeProblem(@StringRes val title: Int, @StringRes val sub: Int) {
    NOTIFICATIONS(R.string.wake_p_notifications, R.string.wake_p_notifications_sub),
    RESTRICTED(R.string.wake_p_restricted, R.string.wake_p_restricted_sub),
    RESTART(R.string.wake_p_restart, R.string.wake_p_restart_sub),
    EXACT(R.string.wake_p_exact, R.string.wake_p_exact_sub),
    FULL_SCREEN(R.string.wake_p_screen, R.string.wake_p_screen_sub),
    DND(R.string.wake_p_dnd, R.string.wake_p_dnd_sub),
    BATTERY(R.string.wake_p_battery, R.string.wake_p_battery_sub),
}

object WakeChecks {
    fun problems(context: Context): List<WakeProblem> = WakeProblem.entries.filter { problem ->
        try {
            has(context, problem)
        } catch (e: Exception) {
            Log.w("WakeChecks", "$problem cannot be checked on this phone", e)
            false
        }
    }

    private fun has(c: Context, problem: WakeProblem): Boolean {
        val nm = c.getSystemService(NotificationManager::class.java)
        return when (problem) {
            WakeProblem.NOTIFICATIONS -> !notificationsGranted(c) ||
                (nm.getNotificationChannel(Notifications.CHANNEL_WAKE)?.importance ?: NotificationManager.IMPORTANCE_HIGH) < NotificationManager.IMPORTANCE_HIGH
            WakeProblem.RESTRICTED -> Build.VERSION.SDK_INT >= 28 && c.getSystemService(ActivityManager::class.java).isBackgroundRestricted
            WakeProblem.RESTART -> WakeBoot.passedBy(c)
            WakeProblem.EXACT -> Build.VERSION.SDK_INT >= 31 && !c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            WakeProblem.FULL_SCREEN -> Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()
            WakeProblem.DND -> silencesAlarms(nm)
            WakeProblem.BATTERY -> !batteryAllowed(c)
        }
    }

    /** Do Not Disturb is on now, in a mode that mutes alarms as well. */
    private fun silencesAlarms(nm: NotificationManager): Boolean = when (nm.currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_NONE -> true
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> Build.VERSION.SDK_INT >= 30 &&
            nm.consolidatedNotificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS == 0
        else -> false
    }

    /** Opens the phone's page where [problem] is put right, or the app's own page if this phone has no such page. */
    fun fix(context: Context, problem: WakeProblem) {
        val own = Uri.parse("package:${context.packageName}")
        val intent = when (problem) {
            WakeProblem.NOTIFICATIONS -> appNotificationSettingsIntent(context)
            // The app's own page: Battery is on it.
            WakeProblem.RESTRICTED, WakeProblem.RESTART -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own)
            WakeProblem.EXACT -> Intent(if (Build.VERSION.SDK_INT >= 31) Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM else Settings.ACTION_SETTINGS, own)
            WakeProblem.FULL_SCREEN ->
                Intent(if (Build.VERSION.SDK_INT >= 34) Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT else Settings.ACTION_SETTINGS, own)
            WakeProblem.DND -> Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
            WakeProblem.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own)
        }
        for (page in listOf(intent, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own), Intent(Settings.ACTION_SETTINGS))) {
            if (runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}
