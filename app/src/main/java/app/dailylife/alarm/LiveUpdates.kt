package app.dailylife.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.live.Live
import app.dailylife.core.live.LiveCountdown
import app.dailylife.core.live.LivePlan
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.settings.AppSettings
import app.dailylife.grow.CHALLENGE_MINUTES
import app.dailylife.grow.resolveChallenge
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.today.Clock24
import app.dailylife.ui.inLanguage
import app.dailylife.ui.theme.Slate
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one live countdown outside the app: a Live Update on Android 16, a counting ongoing notification before that.
 * [LiveCountdown] says what to show; the phone counts the seconds itself, so nothing here runs in between.
 */
class LiveUpdates(context: Context, private val container: AppContainer) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("live", Context.MODE_PRIVATE)

    /** Shows, changes or removes the countdown so it matches this moment. [alert]: a reminder is due, so make a sound. */
    suspend fun refresh(alert: Boolean = false): LivePlan = lock.withLock {
        val settings = container.settings.settings.first()
        val zone = settings.place?.zone ?: container.clock.zone
        val now = ZonedDateTime.now(container.clock.withZone(zone))
        val today = now.toLocalDate()
        val days = settings.place?.let { p ->
            (0L..1L).map { PrayerSchedule.day(today.plusDays(it), p.coordinates, zone, settings.nudges, settings.highLat) }
        }.orEmpty()
        val session = container.challengeSession.state.value
        val logs = container.logs.logs(minOf(today, session.date ?: today).minusDays(CHALLENGE_DAYS), today).first()
        val challenge = session.date?.let { resolveChallenge(it, logs.challenges, session.skip) }
        val running = session.startedAt?.takeIf { challenge?.done == false }?.atZone(zone)
        val plan = LiveCountdown.plan(
            now, days, settings.reminderMinutes, logs.prayers.map { it.date to it.slot }.toSet(),
            settings.lock.takeIf { it.enabled && it.lockedPackages.isNotEmpty() && isLockServiceEnabled(context) },
            running?.let { it to it.plusMinutes(CHALLENGE_MINUTES) },
            prefs.getStringSet(DISMISSED, null).orEmpty(),
        )
        show(plan.show, now, settings, challenge?.text(settings.lang).orEmpty(), alert)
        plan
    }

    /** «Done» or a swipe: this showing stays away. Only the last few are remembered; keys carry their date. */
    fun dismiss(key: String) {
        val order = prefs.getString(ORDER, null).orEmpty().split('\n').filter { it.isNotEmpty() && it != key }.takeLast(KEEP - 1) + key
        prefs.edit().putString(ORDER, order.joinToString("\n")).putStringSet(DISMISSED, order.toSet()).commit()
    }

    private fun show(live: Live?, now: ZonedDateTime, settings: AppSettings, challenge: String, alert: Boolean) {
        val shown = context.getSystemService(NotificationManager::class.java)?.activeNotifications.orEmpty()
            .firstOrNull { it.id == ID_LIVE }?.notification
        if (live !is Live.Challenge) ChallengeService.stop()
        if (live == null || live is Live.Challenge) Notifications.cancel(context, ID_LIVE)
        if (live == null) return

        // A reminder that is due rings once; so does the end of a challenge. Every other refresh is silent.
        val rings = prefs.getString(RANG, null) != live.key &&
            (alert && (live is Live.PrayerSoon || live is Live.PrayerNow) || live is Live.ChallengeOver)
        if (rings) prefs.edit().putString(RANG, live.key).apply()
        val same = shown?.takeIf { it.extras.getString(EXTRA_KEY) == live.key }
        val channel = when {
            // An update stays in the channel it rang in, where "only once" keeps it quiet.
            !rings -> same?.channelId ?: Notifications.CHANNEL_LIVE
            live is Live.ChallengeOver -> Notifications.CHANNEL_CHALLENGE
            else -> Notifications.CHANNEL_PRAYER
        }
        val notification = build(live, now, settings, challenge, channel, rings)
        if (live is Live.Challenge) ChallengeService.show(context, live.key, notification) else Notifications.post(context, ID_LIVE, notification)
    }

    private fun build(live: Live, now: ZonedDateTime, settings: AppSettings, challenge: String, channel: String, rings: Boolean): Notification {
        val texts = context.inLanguage(settings.lang)
        val city = settings.place?.nameIn(settings.lang).orEmpty()
        fun prayer(at: ZonedDateTime) = texts.getString(R.string.live_prayer_text, at.format(Clock24), city)
        val (title, text) = when (live) {
            is Live.PrayerSoon -> Notifications.slotName(texts, live.slot) to prayer(live.until)
            is Live.PrayerNow -> texts.getString(R.string.prayer_start_text) to "${Notifications.slotName(texts, live.slot)} · ${prayer(live.from)}"
            is Live.LockSoon -> texts.getString(R.string.live_lock_title) to texts.getString(R.string.live_lock_soon, live.until.format(Clock24))
            is Live.LockOn -> texts.getString(R.string.live_lock_title) to texts.getString(R.string.live_lock_on, live.until.format(Clock24))
            is Live.Challenge -> texts.getString(R.string.challenge_title) to challenge
            is Live.ChallengeOver -> texts.getString(R.string.live_challenge_over) to challenge
        }
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setColor(Slate.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(Notifications.openApp(context, ID_LIVE))
            .setDeleteIntent(dismissIntent(live.key, REQUEST_SWIPE))
            .setCategory(if (live.moving) NotificationCompat.CATEGORY_PROGRESS else NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setOnlyAlertOnce(!rings)
            .setPriority(if (rings) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setRequestPromotedOngoing(true)
            // Belt and braces: gone on time even if the alarm that removes it comes late.
            .setTimeoutAfter(Duration.between(now, live.until).toMillis().coerceAtLeast(1) + if (live.moving) GRACE_MS else 0)
            .addExtras(Bundle().apply { putString(EXTRA_KEY, live.key) })
        if (live.moving) {
            b.setWhen(live.until.toInstant().toEpochMilli()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            val total = Duration.between(live.from, live.until).toMillis().coerceAtLeast(1)
            val done = (Duration.between(live.from, now).toMillis() * 100 / total).toInt().coerceIn(0, 100)
            if (Build.VERSION.SDK_INT >= 36) {
                b.setStyle(
                    NotificationCompat.ProgressStyle().setStyledByProgress(true).setProgress(done)
                        .addProgressSegment(NotificationCompat.ProgressStyle.Segment(100).setColor(Slate.toArgb())),
                )
            } else {
                b.setProgress(100, done, false)
            }
        } else {
            b.setShowWhen(false).setShortCriticalText(if (live is Live.LockOn) live.until.format(Clock24) else texts.getString(R.string.live_now))
        }
        if (live is Live.PrayerSoon || live is Live.PrayerNow) {
            b.addAction(0, texts.getString(R.string.live_dismiss), dismissIntent(live.key, REQUEST_DONE))
        }
        return b.build()
    }

    private fun dismissIntent(key: String, request: Int): PendingIntent = PendingIntent.getBroadcast(
        context, request, Intent(context, AlarmReceiver::class.java).setAction(ACTION_DISMISS).putExtra(EXTRA_KEY, key),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ID_LIVE = 400
        const val ID_CHALLENGE = 401
        const val ACTION_DISMISS = "app.dailylife.LIVE_DISMISS"
        const val EXTRA_KEY = "live_key"
        private const val REQUEST_DONE = 400
        private const val REQUEST_SWIPE = 401
        private const val DISMISSED = "dismissed"
        private const val ORDER = "dismissed_order"
        private const val RANG = "rang"
        private const val KEEP = 12
        private const val GRACE_MS = 60_000L
        private const val CHALLENGE_DAYS = 31L

        /** Refreshes can come from an alarm and the app at once; one at a time keeps the last one right. */
        private val lock = Mutex()
    }
}
