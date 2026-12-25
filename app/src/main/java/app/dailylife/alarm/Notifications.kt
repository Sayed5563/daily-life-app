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
import android.net.Uri
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.wake.WakeActivity
import app.dailylife.wake.WakeReceiver
import app.dailylife.wake.WakeService
import app.dailylife.wake.WakeSoftService
import java.util.Locale
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.dailylife.MainActivity
import app.dailylife.R
import app.dailylife.core.focus.FocusPhase
import app.dailylife.core.focus.FocusRun
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.focus.FocusTracker
import app.dailylife.core.things.Thing
import app.dailylife.limit.AlarmSound
import app.dailylife.limit.TimeUpActivity
import java.time.Duration
import java.time.Instant

object Notifications {
    const val CHANNEL_PRAYER = "prayer"
    /** Silent itself: the adhan is played by its service. */
    const val CHANNEL_ADHAN = "adhan"
    const val CHANNEL_LIMIT = "limit"
    const val CHANNEL_LIMIT_RUNNING = "limit_running"
    const val CHANNEL_BEDTIME = "bedtime"
    const val CHANNEL_WARNING = "warning"
    const val CHANNEL_THING = "thing"

    /** The alarm clock. Silent itself: its service rings. */
    const val CHANNEL_WAKE = "wake"
    /** Rings by itself, for when the service may not start. */
    const val CHANNEL_WAKE_ALONE = "wake_alone"
    const val ID_WAKE = 500
    const val ID_WAKE_ALONE = 501
    const val ID_WAKE_MISSED = 502
    const val ID_WAKE_SOFT = 503

    /** Live countdowns: silent. Their start and end alert through the prayer and challenge channels. */
    const val CHANNEL_LIVE = "live"
    const val CHANNEL_CHALLENGE = "challenge"

    /** A run that is going on: silent, its voice speaks for it. */
    const val CHANNEL_RUN = "run"
    const val ID_RUN = 600
    const val ID_RUN_OVER = 601
    const val ROUTE_RUN = "run"

    /** From the widgets: the alarms, and starting today's run or a focus. */
    const val ROUTE_WAKE = "wake"
    const val ROUTE_RUN_START = "run/start"
    const val ROUTE_FOCUS_START = "focus/start"

    /** The focus tracker: what runs now, and what it has to say. */
    const val CHANNEL_FOCUS = "focus"
    const val ID_FOCUS_RUNNING = 610
    const val ID_FOCUS_SAYS = 611
    const val ROUTE_FOCUS = "focus"

    /** Reminders of the user's list: this plus the minute of the day. */
    const val ID_THING_FIRST = 1000

    const val ID_LOCK_OFF_WARNING = 140
    const val ID_AUTO_SAVE = 141
    const val ID_LIMIT_UP = 130
    const val ID_LIMIT_RUNNING = 131
    const val EXTRA_ROUTE = "route"
    const val ROUTE_READING = "reading"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSound = AlarmSound.alarmUri()
        val alarmAttrs = AlarmSound.ATTRIBUTES
        // Programme reminders are gone; so is their row in the phone's settings.
        nm.deleteNotificationChannel("programme")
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
                NotificationChannel(CHANNEL_WAKE, context.getString(R.string.channel_wake), NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null); enableVibration(false); setBypassDnd(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
                NotificationChannel(CHANNEL_WAKE_ALONE, context.getString(R.string.channel_wake_alone), NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        setSound(Uri.parse("android.resource://${context.packageName}/raw/wake_tone"), alarmAttrs)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600, 1200)
                        setBypassDnd(true)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                NotificationChannel(CHANNEL_LIMIT_RUNNING, context.getString(R.string.channel_limit_running), NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(CHANNEL_BEDTIME, context.getString(R.string.channel_bedtime), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_WARNING, context.getString(R.string.channel_warning), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_THING, context.getString(R.string.channel_thing), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_FOCUS, context.getString(R.string.channel_focus), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_LIVE, context.getString(R.string.channel_live), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
                NotificationChannel(CHANNEL_RUN, context.getString(R.string.channel_run), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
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

    /** [thing]: the name of the thing whose timer it was, if any. */
    fun limitUpText(context: Context, thing: String? = null): Pair<String, String> =
        if (thing != null) thing to context.getString(R.string.thing_up_text)
        else context.getString(R.string.limit_up_title) to context.getString(R.string.limit_up_text)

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
            AlarmScheduler.KIND_THING -> CHANNEL_THING
            else -> CHANNEL_PRAYER
        }
        val b = base(context, channel, alarm.code).setContentTitle(alarm.title).setContentText(alarm.text)
        if (alarm.kind == AlarmScheduler.KIND_LIMIT) b.setCategory(NotificationCompat.CATEGORY_ALARM)
        post(context, alarm.code, b.build())
    }

    /** The names of what is due, and "It is time". */
    fun thingText(context: Context, things: List<Thing>): Pair<String, String> =
        things.joinToString(context.getString(R.string.list_separator)) { it.name } to context.getString(R.string.thing_reminder_text)

    /** The one reminder of things with a set time; [minute] of the day keeps an earlier unread one on screen. */
    fun thing(context: Context, minute: Int, things: List<Thing>) {
        val id = ID_THING_FIRST + minute
        val (title, text) = thingText(context, things)
        post(context, id, base(context, CHANNEL_THING, id).setContentTitle(title).setContentText(text).build())
    }

    /** "Time's up": heads-up plus a full-screen takeover where allowed; tapping it opens the same screen. */
    fun timeLimitUp(context: Context, id: Int, thing: String? = null) {
        val screen = timeUpIntent(context, id)
        val (title, text) = limitUpText(context, thing)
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
    fun limitRunning(context: Context, endsAt: Instant, thing: String? = null) {
        val b = NotificationCompat.Builder(context, CHANNEL_LIMIT_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(thing ?: context.getString(R.string.limit_running_title))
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

    /** The silent clock of the focus tracker: down in a block or a break, up when nothing ends it. */
    fun focusRunning(context: Context, thing: String, run: FocusRun) {
        val ends = run.ends
        if (ends == null || ends > Instant.now()) cancel(context, ID_FOCUS_SAYS)
        val b = NotificationCompat.Builder(context, CHANNEL_LIMIT_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(thing.ifEmpty { context.getString(R.string.focus_title) })
            .setContentText(context.getString(if (run.phase == FocusPhase.BREAK) R.string.focus_break else R.string.focus_on))
            .setContentIntent(openApp(context, ID_FOCUS_RUNNING, ROUTE_FOCUS))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(true)
            .setWhen((ends ?: run.since).toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(ends != null)
        post(context, ID_FOCUS_RUNNING, b.build())
    }

    fun cancelFocus(context: Context, all: Boolean) {
        cancel(context, ID_FOCUS_RUNNING)
        if (all) cancel(context, ID_FOCUS_SAYS)
    }

    /** [what]: one of FocusTracker's messages. */
    fun focusSays(context: Context, what: Int, thing: String, run: FocusRun?) {
        val minutes = run?.ends?.let { Duration.between(run.since, it).toMinutes().toInt() } ?: 0
        val text = when (what) {
            FocusTracker.R_BREAK -> context.getString(R.string.focus_say_break, minutes)
            FocusTracker.R_BACK -> context.getString(R.string.focus_say_back)
            FocusTracker.R_STILL -> context.getString(R.string.focus_say_still)
            else -> context.getString(R.string.focus_say_stopped)
        }
        val b = base(context, CHANNEL_FOCUS, ID_FOCUS_SAYS, openApp(context, ID_FOCUS_SAYS, ROUTE_FOCUS))
            .setContentTitle(thing.ifEmpty { context.getString(R.string.focus_title) }).setContentText(text)
        if (what == FocusTracker.R_STILL) b.addAction(
            0, context.getString(R.string.focus_yes),
            PendingIntent.getBroadcast(
                context, ID_FOCUS_SAYS, Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FOCUS_SEEN),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        post(context, ID_FOCUS_SAYS, b.build())
    }

    fun cancelLimitRunning(context: Context) = cancel(context, ID_LIMIT_RUNNING)

    fun cancelLimitUp(context: Context) = cancel(context, ID_LIMIT_UP)

    internal fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    /** The ringing alarm: opens its screen over the lock screen, with Stop and Snooze for when the phone is in use. */
    fun wakeRinging(context: Context, alarms: List<WakeAlarm>): Notification = wake(context, CHANNEL_WAKE, alarms).build()

    /** The same, ringing by itself. */
    fun wakeAlone(context: Context, alarms: List<WakeAlarm>) {
        val n = wake(context, CHANNEL_WAKE_ALONE, alarms).setTimeoutAfter(WakeService.MAX_MS).build()
        post(context, ID_WAKE_ALONE, n.apply { flags = flags or Notification.FLAG_INSISTENT })
    }

    private fun wake(context: Context, channel: String, alarms: List<WakeAlarm>): NotificationCompat.Builder {
        val screen = PendingIntent.getActivity(
            context, ID_WAKE, Intent(context, WakeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun button(action: String) = PendingIntent.getBroadcast(
            context, ID_WAKE, Intent(context, WakeReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val snooze = button(WakeReceiver.ACTION_SNOOZE)
        val canSnooze = alarms.none { it.snoozesLeft == 0 }
        // With a wake-up task, Stop opens the task instead.
        val task = WakeExtras.hardest(alarms.map { it.extras }) != null
        val toTask = PendingIntent.getActivity(
            context, ID_WAKE, Intent(context, WakeActivity::class.java).setAction(WakeActivity.ACTION_TASK).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return base(context, channel, ID_WAKE, screen)
            .setContentTitle(wakeNames(context, alarms))
            .setContentText(context.getString(R.string.wake_ringing))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // Swiped away it would ring on with no button left: it comes back after the snooze instead.
            .setDeleteIntent(if (canSnooze) snooze else button(WakeReceiver.ACTION_SHOW))
            .setFullScreenIntent(screen, true)
            .apply { if (canSnooze) addAction(0, context.getString(R.string.wake_snooze), snooze) }
            .addAction(0, context.getString(R.string.wake_stop), if (task) toTask else button(WakeReceiver.ACTION_STOP))
    }

    /** The gentle sound before [alarm], or the one after Stop, with a button that ends it. */
    fun wakeSoft(context: Context, kind: WakeSoftService.Kind, alarm: WakeAlarm?): Notification {
        val hush = PendingIntent.getBroadcast(
            context, ID_WAKE_SOFT, Intent(context, WakeReceiver::class.java).setAction(WakeReceiver.ACTION_HUSH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val before = kind == WakeSoftService.Kind.BEFORE
        return base(context, CHANNEL_WAKE, ID_WAKE_SOFT)
            .setContentTitle(alarm?.let { wakeNames(context, listOf(it)) } ?: context.getString(R.string.wake_ringing))
            .setContentText(context.getString(if (before) R.string.wake_soon else R.string.wake_after_playing))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setDeleteIntent(hush)
            .apply { if (before || alarm?.extras?.afterMust != true) addAction(0, context.getString(R.string.wake_hush), hush) }
            .build()
    }

    private fun wakeNames(context: Context, alarms: List<WakeAlarm>) = alarms.joinToString(context.getString(R.string.list_separator)) {
        val time = "%02d:%02d".format(Locale.ROOT, it.time.hour, it.time.minute)
        if (it.name.isBlank()) time else "$time ${it.name}"
    }

    /** Alarms that passed while the phone was off, or that rang until they gave up ([unanswered]). */
    fun wakeMissed(context: Context, alarms: List<WakeAlarm>, unanswered: Boolean) {
        val b = base(context, CHANNEL_WARNING, ID_WAKE_MISSED)
            .setContentTitle(context.getString(R.string.wake_missed_title, wakeNames(context, alarms)))
            .setContentText(context.getString(if (unanswered) R.string.wake_missed_unanswered else R.string.wake_missed_off))
        post(context, ID_WAKE_MISSED, b.build())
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

    fun autoSaveFailed(context: Context) {
        val text = context.getString(R.string.auto_failed_text)
        post(
            context, ID_AUTO_SAVE,
            base(context, CHANNEL_WARNING, ID_AUTO_SAVE).setContentTitle(context.getString(R.string.auto_failed)).setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text)).build(),
        )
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
