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
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.programme.Run
import java.time.Instant
import java.time.LocalDate

object Notifications {
    const val CHANNEL_PRAYER = "prayer"
    /** Silent itself: the adhan is played by its service. */
    const val CHANNEL_ADHAN = "adhan"
    const val CHANNEL_LIMIT = "limit"
    const val CHANNEL_LIMIT_RUNNING = "limit_running"
    const val CHANNEL_BEDTIME = "bedtime"
    const val CHANNEL_WARNING = "warning"
    const val CHANNEL_PROGRAMME = "programme"

    /** Live countdowns: silent. Their start and end alert through the prayer and challenge channels. */
    const val CHANNEL_LIVE = "live"
    const val CHANNEL_CHALLENGE = "challenge"

    /** Programme reminders use ids 150 to 152, one per active run. */
    const val ID_PROGRAMME_FIRST = 150
    const val PROGRAMME_ROUTE_PREFIX = "grow/programme/"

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
                NotificationChannel(CHANNEL_ADHAN, context.getString(R.string.channel_adhan), NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null) },
                NotificationChannel(CHANNEL_LIMIT, context.getString(R.string.channel_limit), NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setSound(alarmSound, alarmAttrs)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 800, 600)
                    },
                NotificationChannel(CHANNEL_LIMIT_RUNNING, context.getString(R.string.channel_limit_running), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_BEDTIME, context.getString(R.string.channel_bedtime), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_WARNING, context.getString(R.string.channel_warning), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_PROGRAMME, context.getString(R.string.channel_programme), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_LIVE, context.getString(R.string.channel_live), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
                NotificationChannel(CHANNEL_CHALLENGE, context.getString(R.string.channel_challenge), NotificationManager.IMPORTANCE_DEFAULT),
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

    /** Title and text of a prayer reminder ("Maghrib & Isha in 15 minutes") or, when not [isReminder], of its start. */
    fun prayerText(context: Context, slot: PrayerSlot, isReminder: Boolean, reminderMinutes: Int): Pair<String, String> {
        val name = slotName(context, slot)
        val text = if (isReminder) {
            context.resources.getQuantityString(R.plurals.prayer_reminder_text, reminderMinutes, name, reminderMinutes)
        } else {
            context.getString(R.string.prayer_start_text)
        }
        return name to text
    }

    fun bedtimeText(context: Context): Pair<String, String> =
        context.getString(R.string.bedtime_title) to context.getString(R.string.bedtime_text)

    fun limitUpText(context: Context): Pair<String, String> =
        context.getString(R.string.limit_up_title) to context.getString(R.string.limit_up_text)

    /** A prayer reminder ("Maghrib & Isha in 15 minutes") or, when not [isReminder], the start of the slot. */
    fun prayer(context: Context, id: Int, slot: PrayerSlot, isReminder: Boolean, reminderMinutes: Int) {
        val (title, text) = prayerText(context, slot, isReminder, reminderMinutes)
        post(context, id, base(context, CHANNEL_PRAYER, id).setContentTitle(title).setContentText(text).build())
    }

    /** The start of a slot when its adhan could not play; the texts are ready-made. */
    fun prayerStart(context: Context, id: Int, title: String, text: String) =
        post(context, id, base(context, CHANNEL_PRAYER, id).setContentTitle(title).setContentText(text).build())

    /**
     * An alarm that fired before the phone was unlocked after a restart: the text was written out in advance (no
     * settings can be read yet). Tapping opens the app once the phone is unlocked.
     */
    fun mirrored(context: Context, alarm: MirroredAlarm) {
        val channel = when (alarm.kind) {
            AlarmScheduler.KIND_BEDTIME -> CHANNEL_BEDTIME
            AlarmScheduler.KIND_LIMIT -> CHANNEL_LIMIT
            AlarmScheduler.KIND_PROGRAMME -> CHANNEL_PROGRAMME
            else -> CHANNEL_PRAYER
        }
        val b = base(context, channel, alarm.code).setContentTitle(alarm.title).setContentText(alarm.text)
        if (alarm.kind == AlarmScheduler.KIND_LIMIT) b.setCategory(NotificationCompat.CATEGORY_ALARM)
        post(context, alarm.code, b.build())
    }

    /** Programme title, and "Day 3 of 7: <today's task>" for the programme day [date], in the phone's language. */
    fun programmeText(context: Context, run: Run, date: LocalDate): Pair<String, String> {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val day = ProgrammeRules.dayNumber(run.start, date).coerceIn(1, run.programme.days)
        val task = ProgrammeRules.task(run.programme, run.level, day).first.of(arabic)
        return run.programme.title.of(arabic) to context.getString(R.string.programme_reminder_text, day, run.programme.days, task)
    }

    /** The daily programme reminder; tapping it opens the programme page. [index] is the run's position (0 to 2). */
    fun programme(context: Context, index: Int, run: Run, date: LocalDate) {
        val id = ID_PROGRAMME_FIRST + index
        val (title, text) = programmeText(context, run, date)
        val open = openApp(context, id, PROGRAMME_ROUTE_PREFIX + run.id)
        post(context, id, base(context, CHANNEL_PROGRAMME, id, open).setContentTitle(title).setContentText(text).build())
    }

    /** "Time's up": heads-up plus a full-screen takeover where allowed; tapping it opens the same screen. */
    fun timeLimitUp(context: Context, id: Int) {
        val screen = timeUpIntent(context, id)
        val (title, text) = limitUpText(context)
        val b = base(context, CHANNEL_LIMIT, id, screen)
            .setContentTitle(title)
            .setContentText(text)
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
            .setSmallIcon(R.drawable.ic_notification)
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

    internal fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    fun bedtime(context: Context, id: Int) {
        val open = openApp(context, id, ROUTE_READING)
        val (title, text) = bedtimeText(context)
        val b = base(context, CHANNEL_BEDTIME, id, open)
            .setContentTitle(title)
            .setContentText(text)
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
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)

    /** Posts unless notification permission is missing; never throws. */
    internal fun post(context: Context, id: Int, notification: Notification) {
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
