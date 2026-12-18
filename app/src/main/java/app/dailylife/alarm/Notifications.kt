package app.dailylife.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.dailylife.MainActivity
import app.dailylife.R
import app.dailylife.core.prayer.PrayerSlot

object Notifications {
    const val CHANNEL_PRAYER = "prayer"
    const val CHANNEL_LIMIT = "limit"
    const val CHANNEL_BEDTIME = "bedtime"
    const val CHANNEL_WARNING = "warning"

    const val ID_LOCK_OFF_WARNING = 140
    const val EXTRA_ROUTE = "route"
    const val ROUTE_READING = "reading"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val alarmAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_PRAYER, context.getString(R.string.channel_prayer), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_LIMIT, context.getString(R.string.channel_limit), NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(alarmSound, alarmAttrs) },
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

    fun timeLimitUp(context: Context, id: Int) {
        val b = base(context, CHANNEL_LIMIT, id)
            .setContentTitle(context.getString(R.string.limit_up_title))
            .setContentText(context.getString(R.string.limit_up_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOnlyAlertOnce(true)
        post(context, id, b.build())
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
