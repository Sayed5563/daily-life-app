package app.dailylife.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.dailylife.MainActivity
import app.dailylife.R
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.limit.AlarmSound
import app.dailylife.limit.TimeUpActivity
import java.time.Instant

object Notifications {
    const val CHANNEL_PRAYER = "prayer"
    const val CHANNEL_LIMIT = "limit"
    const val CHANNEL_LIMIT_RUNNING = "limit_running"
    const val CHANNEL_BEDTIME = "bedtime"
    const val CHANNEL_WARNING = "warning"

    const val ID_LOCK_OFF_WARNING = 140
    const val ID_LIMIT_UP = 130
    const val ID_LIMIT_RUNNING = 131
    const val EXTRA_ROUTE = "route"
    const val ROUTE_READING = "reading"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSound = AlarmSound.alarmUri()
        val alarmAttrs = AlarmSound.ATTRIBUTES
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_PRAYER, context.getString(R.string.channel_prayer), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_LIMIT, context.getString(R.string.channel_limit), NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setSound(alarmSound, alarmAttrs)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 800, 600)
                    },
                NotificationChannel(CHANNEL_LIMIT_RUNNING, context.getString(R.string.channel_limit_running), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_BEDTIME, context.getString(R.string.channel_bedtime), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_WARNING, context.getString(R.string.channel_warning), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun slotName(context: Context, slot: PrayerSlot): String = context.getString(
        when (slot) {
            PrayerSlot.FAJR -> R.string.slot_fajr
            PrayerSlot.DHUHR_ASR -> R.string.slot_dhuhr_asr
            PrayerSlot.MAGHRIB_ISHA -> R.string.slot_maghrib_isha
        },
    )

    /** A prayer reminder ("Maghrib & Isha in 15 minutes") or, when not [isReminder], the start of the slot. */
    fun prayer(context: Context, id: Int, slot: PrayerSlot, isReminder: Boolean, reminderMinutes: Int) {
        val name = slotName(context, slot)
        val builder = base(context, CHANNEL_PRAYER, id)
        if (isReminder) {
            builder.setContentTitle(name)
                .setContentText(context.resources.getQuantityString(R.plurals.prayer_reminder_text, reminderMinutes, name, reminderMinutes))
        } else {
            builder.setContentTitle(name).setContentText(context.getString(R.string.prayer_start_text))
        }
        post(context, id, builder.build())
    }

    /** "Time's up": heads-up plus a full-screen takeover where allowed; tapping it opens the same screen. */
    fun timeLimitUp(context: Context, id: Int) {
        val screen = timeUpIntent(context, id)
        val b = base(context, CHANNEL_LIMIT, id, screen)
            .setContentTitle(context.getString(R.string.limit_up_title))
            .setContentText(context.getString(R.string.limit_up_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOnlyAlertOnce(true)
            .setFullScreenIntent(screen, true)
        // Rings until tapped when the phone is in use and the full screen cannot take over.
        post(context, id, b.build().apply { flags = flags or Notification.FLAG_INSISTENT })
    }

    private fun timeUpIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, TimeUpActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** The silent, ongoing countdown shown while a time limit runs. */
    fun limitRunning(context: Context, endsAt: Instant) {
        val b = NotificationCompat.Builder(context, CHANNEL_LIMIT_RUNNING)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(context.getString(R.string.limit_running_title))
            .setContentIntent(openApp(context, ID_LIMIT_RUNNING))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(endsAt.toEpochMilli())
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
        post(context, ID_LIMIT_RUNNING, b.build())
    }

    fun cancelLimitRunning(context: Context) = cancel(context, ID_LIMIT_RUNNING)

    fun cancelLimitUp(context: Context) = cancel(context, ID_LIMIT_UP)

    private fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    fun bedtime(context: Context, id: Int) {
        val open = openApp(context, id, ROUTE_READING)
        val b = base(context, CHANNEL_BEDTIME, id, open)
            .setContentTitle(context.getString(R.string.bedtime_title))
            .setContentText(context.getString(R.string.bedtime_text))
            .setFullScreenIntent(open, true)
        post(context, id, b.build())
    }

    fun lockOffWarning(context: Context) {
        val b = base(context, CHANNEL_WARNING, ID_LOCK_OFF_WARNING)
            .setContentTitle(context.getString(R.string.lock_off_warning_title))
            .setContentText(context.getString(R.string.lock_off_warning_text))
        post(context, ID_LOCK_OFF_WARNING, b.build())
    }

    fun openApp(context: Context, requestCode: Int, route: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (route != null) intent.putExtra(EXTRA_ROUTE, route)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun base(context: Context, channel: String, id: Int, tap: PendingIntent = openApp(context, id)) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)

    /** Posts unless notification permission is missing; never throws. */
    private fun post(context: Context, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(id, notification)
        } catch (e: Exception) {
            Log.e("Notifications", "Posting notification $id failed", e)
        }
    }
}
