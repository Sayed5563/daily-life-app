package app.dailylife.wake

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.ApplicationStartInfo
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.os.UserManagerCompat
import app.dailylife.setup.batteryAllowed
import app.dailylife.setup.notificationsGranted
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What the alarm clock did and when, in storage that can be written before the first unlock. It is only for finding out
 * why an alarm did not ring: it stays on the phone, holds no alarm names, and never gets in the way of an alarm.
 */
object WakeLog {
    private const val MAX_BYTES = 96 * 1024
    private val stamp = DateTimeFormatter.ofPattern("d MMM HH:mm:ss", Locale.UK)

    fun add(context: Context, text: String, error: Throwable? = null) {
        val line = if (error == null) text else "ERROR $text: ${error.javaClass.simpleName} ${error.message.orEmpty()}"
        Log.i("WakeLog", line, error)
        write(context, "${time(System.currentTimeMillis())}  ${line.replace('\n', ' ').take(400)}\n")
    }

    @Synchronized
    private fun write(context: Context, line: String) {
        try {
            val file = file(context)
            if (file.length() > MAX_BYTES) file.writeText(file.readText().takeLast(MAX_BYTES / 2).substringAfter('\n'))
            file.appendText(line)
        } catch (e: Exception) {
            Log.w("WakeLog", "The log cannot be written", e)
        }
    }

    /** Oldest first. */
    @Synchronized
    fun read(context: Context): List<String> = runCatching { file(context).readLines() }.getOrDefault(emptyList())

    fun time(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(stamp)

    private fun file(context: Context) = File(context.createDeviceProtectedStorageContext().filesDir, "wake_log.txt")
}

/**
 * Keeps track of the phone's restarts, without counting on being told: Android numbers them. So the app can notice
 * later that a restart passed it by.
 */
object WakeBoot {
    private const val FIRST = "first"
    private const val SEEN = "seen"
    private const val TOLD = "told"
    private const val EXITS = "exits"
    /** The message comes within this time of a restart, or it does not come. */
    private const val LATE_MS = 5 * 60_000L

    private fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences("wake_boot", Context.MODE_PRIVATE)
    private fun number(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1)

    /** The app's process has just started, for whatever reason. */
    fun appStarted(c: Context) {
        try {
            val prefs = prefs(c)
            val boot = number(c)
            val seen = prefs.getInt(SEEN, -1)
            if (seen != boot) {
                if (seen != -1) WakeLog.add(c, "PHONE RESTARTED at ${WakeLog.time(System.currentTimeMillis() - SystemClock.elapsedRealtime())}")
                prefs.edit().putInt(SEEN, boot).putInt(FIRST, prefs.getInt(FIRST, boot)).commit()
            }
            if (Build.VERSION.SDK_INT >= 30) logExits(c)
            WakeLog.add(c, "App woke up${if (Build.VERSION.SDK_INT >= 35) startReason(c) else ""}, phone ${if (UserManagerCompat.isUserUnlocked(c)) "unlocked" else "LOCKED since restart"}")
            WakeLog.add(c, state(c))
        } catch (e: Exception) {
            WakeLog.add(c, "Looking at the restart failed", e)
        }
    }

    /** The phone has told the app about the restart. */
    fun told(c: Context, what: String) {
        try {
            WakeLog.add(c, "Phone told the app: $what")
            prefs(c).edit().putInt(TOLD, number(c)).commit()
        } catch (e: Exception) {
            WakeLog.add(c, "Noting the restart failed", e)
        }
    }

    /** The last restart was never announced to the app: alarms could not ring until something else started it. */
    fun passedBy(c: Context): Boolean {
        val boot = number(c)
        val prefs = prefs(c)
        return boot != -1 && SystemClock.elapsedRealtime() > LATE_MS && prefs.getInt(FIRST, boot) != boot && prefs.getInt(TOLD, -1) != boot
    }

    /** Everything the phone may hold against the app, in one line. */
    private fun state(c: Context): String {
        val manager = c.getSystemService(ActivityManager::class.java)
        val parts = mutableListOf("Android ${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT >= 28) {
            parts += "battery use ${if (manager.isBackgroundRestricted) "RESTRICTED" else "not restricted"}"
            parts += "group ${c.getSystemService(UsageStatsManager::class.java).appStandbyBucket}"
        }
        parts += if (batteryAllowed(c)) "unlimited battery yes" else "unlimited battery NO"
        parts += if (notificationsGranted(c)) "notifications on" else "notifications OFF"
        return "Phone's rules: " + parts.joinToString(", ")
    }

    /** How the app's earlier processes ended, a crash or a forced stop included. */
    @RequiresApi(30)
    private fun logExits(c: Context) {
        val last = prefs(c).getLong(EXITS, 0)
        val exits = c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10).filter { it.timestamp > last }
        exits.sortedBy { it.timestamp }.forEach { e ->
            val why = when (e.reason) {
                ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH"
                ApplicationExitInfo.REASON_ANR -> "did not answer"
                ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by you or by the phone's settings"
                ApplicationExitInfo.REASON_USER_STOPPED -> "user stopped"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "could not start"
                else -> "reason ${e.reason}"
            }
            WakeLog.add(c, "Earlier the app was ended at ${WakeLog.time(e.timestamp)}: $why. ${e.description.orEmpty()}")
        }
        exits.maxOfOrNull { it.timestamp }?.let { prefs(c).edit().putLong(EXITS, it).commit() }
    }

    @RequiresApi(35)
    private fun startReason(c: Context): String {
        val info = runCatching { c.getSystemService(ActivityManager::class.java).getHistoricalProcessStartReasons(1).firstOrNull() }.getOrNull() ?: return ""
        val why = when (info.reason) {
            ApplicationStartInfo.START_REASON_ALARM -> "an alarm"
            ApplicationStartInfo.START_REASON_BOOT_COMPLETE -> "a restart"
            ApplicationStartInfo.START_REASON_BROADCAST -> "a message from the phone"
            ApplicationStartInfo.START_REASON_JOB -> "a regular check"
            ApplicationStartInfo.START_REASON_LAUNCHER, ApplicationStartInfo.START_REASON_LAUNCHER_RECENTS,
            ApplicationStartInfo.START_REASON_START_ACTIVITY -> "you opened it"
            ApplicationStartInfo.START_REASON_SERVICE -> "a service"
            else -> "reason ${info.reason}"
        }
        return " because of $why${if (info.wasForceStopped()) " (it had been FORCE STOPPED)" else ""}"
    }
}
