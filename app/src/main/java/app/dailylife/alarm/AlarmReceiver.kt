package app.dailylife.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.os.UserManagerCompat
import app.dailylife.DailyLifeApp
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.stats.LockOffEvent
import app.dailylife.lock.isLockServiceEnabled
import android.util.Log
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

private const val TAG = "AlarmReceiver"
private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Runs [block] off the main thread; always reschedules afterwards and finishes the broadcast, even on failure. */
internal fun BroadcastReceiver.runAsync(context: Context, block: suspend (DailyLifeApp) -> Unit) {
    val app = context.applicationContext as DailyLifeApp
    val pending = goAsync()
    receiverScope.launch {
        try {
            try {
                block(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Handling broadcast failed", e)
            }
        } finally {
            try {
                AlarmScheduler(app, app.container).rescheduleAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Rescheduling alarms failed", e)
            } finally {
                pending?.finish()
            }
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_ALARM) return
        if (!UserManagerCompat.isUserUnlocked(context)) {
            handleBeforeUnlock(context, intent)
            return
        }
        runAsync(context) { handle(it, intent) }
    }

    /**
     * Restarted and not yet unlocked: Room and DataStore cannot be read. Post the text written out in advance and
     * arm the next copy of this alarm; the full re-plan happens at BOOT_COMPLETED after the unlock.
     */
    private fun handleBeforeUnlock(context: Context, intent: Intent) {
        val app = context.applicationContext as DailyLifeApp
        val code = intent.getIntExtra(AlarmScheduler.EXTRA_CODE, -1)
        val at = intent.getLongExtra(AlarmScheduler.EXTRA_AT, -1L)
        try {
            BootMirror(app).find(code, at)?.let { Notifications.mirrored(app, it) }
            AlarmScheduler(app, app.container).armFromMirror(maxOf(at, app.container.clock.millis()), setOf(code))
        } catch (e: Exception) {
            Log.e(TAG, "Handling alarm $code before unlock failed", e)
        }
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val app = context.applicationContext as DailyLifeApp
        val code = intent.getIntExtra(AlarmScheduler.EXTRA_CODE, -1)
        val slot = intent.getStringExtra(AlarmScheduler.EXTRA_SLOT)?.let { runCatching { PrayerSlot.valueOf(it) }.getOrNull() }
        when (intent.getStringExtra(AlarmScheduler.EXTRA_KIND)) {
            AlarmScheduler.KIND_REMINDER -> if (slot != null) {
                val minutes = app.container.settings.settings.first().reminderMinutes
                Notifications.prayer(app, code, slot, isReminder = true, reminderMinutes = minutes)
            }
            AlarmScheduler.KIND_START -> if (slot != null) {
                Notifications.prayer(app, code, slot, isReminder = false, reminderMinutes = 0)
            }
            AlarmScheduler.KIND_BEDTIME -> {
                Notifications.bedtime(app, code)
                val lockEnabled = app.container.settings.settings.first().lock.enabled
                if (lockEnabled && !isLockServiceEnabled(app)) {
                    Notifications.lockOffWarning(app)
                    app.container.logs.addLockOff(LockOffEvent(Instant.now(app.container.clock)))
                }
            }
            AlarmScheduler.KIND_LIMIT -> {
                Notifications.timeLimitUp(app, code)
                // Record which end was announced so rescheduleAll does not re-arm it for the same session.
                app.container.settings.setLimitNotifiedEndsAt(app.container.settings.activeLimit.first()?.endsAt)
            }
        }
    }
}
