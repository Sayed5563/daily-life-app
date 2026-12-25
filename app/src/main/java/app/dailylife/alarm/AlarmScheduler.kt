package app.dailylife.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import app.dailylife.AppContainer
import app.dailylife.core.alarm.AlarmKind
import app.dailylife.core.alarm.AlarmPlanner
import app.dailylife.core.alarm.PlannedAlarm
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Feature
import app.dailylife.core.things.ThingTimer
import app.dailylife.core.things.Things
import app.dailylife.core.prayer.SlotTime
import java.time.Instant
import java.time.ZonedDateTime
import app.dailylife.programme.Run
import kotlinx.coroutines.CancellationException
import app.dailylife.ui.inLanguage
import app.dailylife.widget.TodayWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class AlarmScheduler(
    private val context: Context,
    private val container: AppContainer,
    /** Where the active programme runs come from; a seam so a failing source can be tested. */
    private val activeRuns: suspend () -> List<Run> = { container.programmes.active().first() },
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** Cancels every fixed request code, then sets what [AlarmPlanner] says should exist now. */
    suspend fun rescheduleAll() = container.planLock.withLock { reschedule() }

    private suspend fun reschedule() {
        val settings = container.settings.settings.first()
        val texts = context.inLanguage(settings.lang)
        val activeLimit = container.settings.activeLimit.first()
        val notifiedEnd = container.settings.limitNotifiedEndsAt.first()
        val zone = settings.place?.zone ?: container.clock.zone
        val now = ZonedDateTime.now(container.clock.withZone(zone))

        val place = settings.place
        val (today, tomorrow) = if (place != null) {
            fun day(date: java.time.LocalDate) =
                PrayerSchedule.day(date, place.coordinates, zone, settings.nudges, settings.highLat)
            day(now.toLocalDate()) to day(now.toLocalDate().plusDays(1))
        } else {
            placeholderDay(now) to placeholderDay(now)
        }

        val planned = AlarmPlanner.plan(now, today, tomorrow, settings.reminderMinutes, settings.lock, activeLimit)
            .filter { place != null || !(it.kind is AlarmKind.PrayerReminder || it.kind is AlarmKind.PrayerStart) }
            // A session end already announced must not fire again; an extension moves endsAt, so it does.
            .filter { !(it.kind == AlarmKind.TimeLimitEnd && activeLimit != null && activeLimit.endsAt == notifiedEnd) }

        // A failure here must never stop prayer, bedtime and limit alarms from being armed.
        val things = try {
            // A thing already done is left out when the alarm rings, so unticking it brings the reminder back.
            if (settings.shows(Feature.THINGS)) Things.reminders(settings.things, now) else emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Planning the reminders of the list failed", e)
            emptyList()
        }

        ALL_CODES.forEach(::cancel)
        planned.forEach(::set)
        things.firstOrNull()?.let { arm(CODE_THING, it.at.toInstant().toEpochMilli(), KIND_THING, null) }

        try {
            armFocus(container.focus.state.value.wakeAt(now.toInstant()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Arming the focus tracker failed", e)
        }

        refreshLive(planned.map { it.at.toInstant() })

        // The copy that re-arms alarms after a restart before the first unlock (R26).
        val ahead = if (place != null) {
            val days = (0L..2L).map { PrayerSchedule.day(now.toLocalDate().plusDays(it), place.coordinates, zone, settings.nudges, settings.highLat) }
            AlarmPlanner.planAhead(now, days, settings.reminderMinutes, settings.lock, activeLimit)
        } else {
            AlarmPlanner.planAhead(now, listOf(today, tomorrow), 0, settings.lock, activeLimit)
                .filter { it.kind == AlarmKind.Bedtime || it.kind == AlarmKind.TimeLimitEnd }
        }
        val timed = activeLimit?.let { ThingTimer.thingId(it.blockId) }?.let { id -> settings.things.firstOrNull { it.id == id }?.name }
        val mirrored = (planned + ahead.filter { it.kind != AlarmKind.TimeLimitEnd || it in planned })
            .distinctBy { it.requestCode to it.at.toInstant() }
            .map { mirror(texts, it, settings.reminderMinutes, timed) }
        val thingsMirrored = things.map {
            val (title, text) = Notifications.thingText(texts, it.things)
            MirroredAlarm(it.at.toInstant().toEpochMilli(), KIND_THING, CODE_THING, null, title, text)
        }
        BootMirror(context).write(mirrored + thingsMirrored)
        // Last: the alarms and their copy must not wait for the launcher.
        refreshWidget(now)
    }

    /** The one alarm of the focus tracker. */
    fun armFocus(at: Instant?) {
        cancel(CODE_FOCUS)
        if (at != null) arm(CODE_FOCUS, at.toEpochMilli(), KIND_FOCUS, null)
    }

    /**
     * Brings the live countdown up to date and plans when it next changes: its next start or end ([planned] alarms at the
     * same moment do that already), and, while a progress line is moving, once a minute as long as the phone is awake.
     */
    suspend fun refreshLive(planned: List<Instant>? = null) {
        try {
            val plan = LiveUpdates(context, container).refresh()
            if (planned != null) plan.next?.toInstant()?.takeIf { it !in planned }?.let { arm(CODE_LIVE, it.toEpochMilli(), KIND_LIVE, null) }
            cancel(CODE_LIVE_TICK)
            if (plan.show?.moving == true) arm(CODE_LIVE_TICK, container.clock.millis() + 60_000, KIND_LIVE_TICK, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Refreshing the live countdown failed", e)
        }
    }

    /** Redraws the home-screen widget, if there is one, and plans the next redraw at midnight. */
    private suspend fun refreshWidget(now: ZonedDateTime) {
        if (!drawWidget()) return
        try {
            arm(CODE_MIDNIGHT, now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli(), KIND_LIVE, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Planning the widget's midnight failed", e)
        }
    }

    /**
     * Redraws the home-screen widget and plans its next small step (the bar, or the colour of the last minutes), which
     * never wakes the phone. False when there is no widget, so nothing is planned.
     */
    suspend fun drawWidget(): Boolean {
        try {
            // A redraw that gets stuck must not hold up the next re-plan.
            if (withTimeoutOrNull(WIDGET_LIMIT_MS) { TodayWidget.refresh(context, container) } == false) return false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Refreshing the widget failed", e)
        }
        // Also after a redraw that failed: the next step is the next try.
        TodayWidget.redrawAt()?.let { arm(CODE_WIDGET, it.toEpochMilli(), KIND_WIDGET, null) }
        return true
    }

    private fun mirror(texts: Context, alarm: PlannedAlarm, reminderMinutes: Int, timed: String?): MirroredAlarm {
        val (kind, slot) = kindOf(alarm.kind)
        val (title, text) = when (val k = alarm.kind) {
            is AlarmKind.PrayerReminder -> Notifications.prayerText(texts, k.slot, isReminder = true, reminderMinutes = reminderMinutes)
            is AlarmKind.PrayerStart -> Notifications.prayerText(texts, k.slot, isReminder = false, reminderMinutes = 0)
            AlarmKind.Bedtime -> Notifications.bedtimeText(texts)
            AlarmKind.TimeLimitEnd -> Notifications.limitUpText(texts, timed)
        }
        return MirroredAlarm(alarm.at.toInstant().toEpochMilli(), kind, alarm.requestCode, slot?.name, title, text)
    }

    private fun kindOf(kind: AlarmKind): Pair<String, PrayerSlot?> = when (kind) {
        is AlarmKind.PrayerReminder -> KIND_REMINDER to kind.slot
        is AlarmKind.PrayerStart -> KIND_START to kind.slot
        AlarmKind.Bedtime -> KIND_BEDTIME to null
        AlarmKind.TimeLimitEnd -> KIND_LIMIT to null
    }

    /** Before the first unlock: arms, for each request code, the copy's first alarm after [after]. No settings read. */
    fun armFromMirror(after: Long, codes: Set<Int>? = null) {
        BootMirror(context).nextPerCode(after)
            .filter { codes == null || it.code in codes }
            .forEach { arm(it.code, it.at, it.kind, it.slot) }
    }

    // Without a place there are no real prayer times; the planner needs days, and its prayer alarms are filtered out.
    private fun placeholderDay(now: ZonedDateTime): PrayerDay = PrayerDay(
        now.toLocalDate(),
        PrayerSlot.entries.map { SlotTime(it, now.plusDays(1), now.plusDays(1)) },
    )

    private fun cancel(code: Int) {
        val existing = PendingIntent.getBroadcast(context, code, intentFor(), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun set(alarm: PlannedAlarm) {
        val (kind, slot) = kindOf(alarm.kind)
        arm(alarm.requestCode, alarm.at.toInstant().toEpochMilli(), kind, slot?.name)
    }

    private fun arm(code: Int, at: Long, kind: String, slot: String?) {
        val intent = intentFor().putExtra(EXTRA_CODE, code).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_AT, at)
        if (slot != null) intent.putExtra(EXTRA_SLOT, slot)
        val pi = PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            if (kind == KIND_LIMIT) {
                val show = Notifications.openApp(context, code)
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
            } else if (kind == KIND_LIVE_TICK || kind == KIND_WIDGET) {
                // Never wakes the phone: a sleeping screen has no progress line to look at.
                if (canScheduleExact()) alarmManager.setExact(AlarmManager.RTC, at, pi) else alarmManager.set(AlarmManager.RTC, at, pi)
            } else if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }.onFailure { e ->
            // Missing exact-alarm access revoked mid-call: fall back rather than lose the reminder.
            Log.w(TAG, "Setting alarm $code failed; falling back to inexact", e)
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
                .onFailure { Log.e(TAG, "Fallback for alarm $code failed", it) }
        }
    }

    private fun canScheduleExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun intentFor() = Intent(context, AlarmReceiver::class.java).setAction(ACTION_ALARM)

    companion object {
        private const val TAG = "AlarmScheduler"
        const val ACTION_ALARM = "app.dailylife.ALARM"
        const val EXTRA_CODE = "code"
        const val EXTRA_KIND = "kind"
        const val EXTRA_SLOT = "slot"
        const val EXTRA_AT = "at"
        const val KIND_REMINDER = "reminder"
        const val KIND_START = "start"
        const val KIND_BEDTIME = "bedtime"
        const val KIND_LIMIT = "limit"
        const val KIND_THING = "thing"
        const val KIND_LIVE = "live"
        const val KIND_LIVE_TICK = "live_tick"
        const val KIND_WIDGET = "widget"
        const val KIND_FOCUS = "focus"
        /** One alarm for the user's list: the next reminder; each firing plans the one after it. */
        const val CODE_THING = 160
        const val CODE_LIVE = 300
        const val CODE_MIDNIGHT = 301
        const val CODE_LIVE_TICK = 302
        const val CODE_WIDGET = 303
        const val CODE_FOCUS = 304
        // 201 to 203 belonged to programme reminders, which are no longer sent.
        val ALL_CODES = listOf(101, 102, 103, 111, 112, 113, 120, 130, CODE_THING, 201, 202, 203, CODE_LIVE, CODE_MIDNIGHT, CODE_LIVE_TICK, CODE_WIDGET, CODE_FOCUS)
        private const val WIDGET_LIMIT_MS = 10_000L
    }
}
