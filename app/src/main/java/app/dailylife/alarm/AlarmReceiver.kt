package app.dailylife.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.os.UserManagerCompat
import app.dailylife.DailyLifeApp
import app.dailylife.adhan.AdhanService
import app.dailylife.core.live.Live
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.stats.LockOffEvent
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.ui.inLanguage
import android.util.Log
import java.time.Instant
import java.time.ZoneId
import app.dailylife.core.things.Thing
import app.dailylife.core.things.Things
import app.dailylife.limit.TimeLimitController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

private const val TAG = "AlarmReceiver"

/** An alarm the phone delivered later than this only notifies: an adhan long after its time would mislead. */
private const val ADHAN_LATE_MS = 5 * 60_000L
private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Runs [block] off the main thread; always reschedules afterwards and finishes the broadcast, even on failure. */
internal fun BroadcastReceiver.runAsync(context: Context, reschedule: Boolean = true, block: suspend (DailyLifeApp) -> Unit) {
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
                if (reschedule) AlarmScheduler(app, app.container).rescheduleAll()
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
        if (intent.action == LiveUpdates.ACTION_DISMISS) {
            val key = intent.getStringExtra(LiveUpdates.EXTRA_KEY) ?: return
            if (UserManagerCompat.isUserUnlocked(context)) runAsync(context) { LiveUpdates(it, it.container).dismiss(key) }
            return
        }
        if (intent.action == ACTION_FOCUS_SEEN) {
            Notifications.cancel(context, Notifications.ID_FOCUS_SAYS)
            if (UserManagerCompat.isUserUnlocked(context)) runAsync(context, reschedule = false) { it.container.focus.seen() }
            return
        }
        if (intent.action != AlarmScheduler.ACTION_ALARM) return
        if (!UserManagerCompat.isUserUnlocked(context)) {
            handleBeforeUnlock(context, intent)
            return
        }
        if (intent.getStringExtra(AlarmScheduler.EXTRA_KIND) == AlarmScheduler.KIND_LIVE_TICK) {
            // Only the progress line moved on: nothing to re-plan.
            runAsync(context, reschedule = false) { AlarmScheduler(it, it.container).refreshLive() }
            return
        }
        if (intent.getStringExtra(AlarmScheduler.EXTRA_KIND) == AlarmScheduler.KIND_WIDGET) {
            runAsync(context, reschedule = false) { AlarmScheduler(it, it.container).drawWidget() }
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

    companion object {
        /** "Yes" to the question whether the focus clock goes on. */
        const val ACTION_FOCUS_SEEN = "app.dailylife.FOCUS_SEEN"
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val app = context.applicationContext as DailyLifeApp
        val code = intent.getIntExtra(AlarmScheduler.EXTRA_CODE, -1)
        val slot = intent.getStringExtra(AlarmScheduler.EXTRA_SLOT)?.let { runCatching { PrayerSlot.valueOf(it) }.getOrNull() }
        val settings = app.container.settings.settings.first()
        val texts = app.inLanguage(settings.lang)
        // The live countdown is the reminder; the plain one is for when it cannot show (a challenge is running).
        suspend fun live() = LiveUpdates(app, app.container).refresh(alert = true).show
        when (intent.getStringExtra(AlarmScheduler.EXTRA_KIND)) {
            AlarmScheduler.KIND_REMINDER -> if (slot != null && (live() as? Live.PrayerSoon)?.slot != slot) {
                Notifications.prayer(texts, code, slot, isReminder = true, reminderMinutes = settings.reminderMinutes)
            }
            AlarmScheduler.KIND_START -> if (slot != null) {
                val now = app.container.clock.millis()
                val onTime = now - intent.getLongExtra(AlarmScheduler.EXTRA_AT, now) <= ADHAN_LATE_MS
                val adhan = slot in settings.adhanSlots && onTime && !app.container.wake.isRinging && AdhanService.mayPlay(app) &&
                    AdhanService.start(app, texts, Notifications.slotName(texts, slot), code)
                if (adhan) {
                    // The adhan is the sound; the countdown only changes quietly.
                    LiveUpdates(app, app.container).refresh()
                } else if ((live() as? Live.PrayerNow)?.slot != slot) {
                    Notifications.prayer(texts, code, slot, isReminder = false, reminderMinutes = 0)
                }
            }
            AlarmScheduler.KIND_BEDTIME -> {
                Notifications.bedtime(texts, code)
                val lockEnabled = settings.lock.enabled
                if (lockEnabled && !isLockServiceEnabled(app)) {
                    Notifications.lockOffWarning(texts)
                    app.container.logs.addLockOff(LockOffEvent(Instant.now(app.container.clock)))
                }
            }
            AlarmScheduler.KIND_THING -> thingReminder(
                app, texts, settings.things, settings.place?.zone ?: app.container.clock.zone,
                intent.getLongExtra(AlarmScheduler.EXTRA_AT, 0),
            )
            AlarmScheduler.KIND_FOCUS -> app.container.focus.rang()
            AlarmScheduler.KIND_LIMIT -> {
                val limits = TimeLimitController(app, app.container)
                // Stopped just before its alarm came: nothing to ring for.
                val session = app.container.settings.activeLimit.first() ?: return
                Notifications.timeLimitUp(texts, code, limits.thingOf(session)?.name)
                limits.tickIfThing(session)
                // Record which end was announced so rescheduleAll does not re-arm it for the same session.
                app.container.settings.setLimitNotifiedEndsAt(session.endsAt)
            }
        }
    }

    /** What is due at [at] and not done yet, read afresh: a thing ticked or deleted since stays quiet. */
    private suspend fun thingReminder(app: DailyLifeApp, texts: Context, things: List<Thing>, zone: ZoneId, at: Long) {
        val moment = Instant.ofEpochMilli(at).atZone(zone)
        val done = app.container.plan.doneBlockIds(moment.toLocalDate()).first()
        val due = Things.reminders(things, moment.minusSeconds(1), done).firstOrNull { it.at.toInstant() == moment.toInstant() } ?: return
        Notifications.thing(texts, moment.hour * 60 + moment.minute, due.things)
    }
}
