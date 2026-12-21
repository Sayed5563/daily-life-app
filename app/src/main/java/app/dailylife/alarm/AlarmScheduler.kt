package app.dailylife.alarm

import android.app.AlarmManager
import android.app.NotificationManager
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
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.ReminderInput
import app.dailylife.core.programme.ReminderPlanner
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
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
        val programmeState = try {
            programmeState(texts, now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Planning programme reminders failed", e)
            ProgrammeState(emptyList(), emptyList())
        }
        val programmes = programmeState.alarms
        cancelProgrammeNotifications(programmeState.staleNotificationIds)

        ALL_CODES.forEach(::cancel)
        planned.forEach(::set)
        programmes.forEach { arm(it.planned.requestCode, it.planned.at.toInstant().toEpochMilli(), KIND_PROGRAMME, null, it.planned.runId) }

        refreshLive(planned.map { it.at.toInstant() })

        // The copy that re-arms alarms after a restart before the first unlock (R26).
        val ahead = if (place != null) {
            val days = (0L..2L).map { PrayerSchedule.day(now.toLocalDate().plusDays(it), place.coordinates, zone, settings.nudges, settings.highLat) }
            AlarmPlanner.planAhead(now, days, settings.reminderMinutes, settings.lock, activeLimit)
        } else {
            AlarmPlanner.planAhead(now, listOf(today, tomorrow), 0, settings.lock, activeLimit)
                .filter { it.kind == AlarmKind.Bedtime || it.kind == AlarmKind.TimeLimitEnd }
        }
        val mirrored = (planned + ahead.filter { it.kind != AlarmKind.TimeLimitEnd || it in planned })
            .distinctBy { it.requestCode to it.at.toInstant() }
            .map { mirror(texts, it, settings.reminderMinutes) }
        val programmeMirrored = programmes.map {
            MirroredAlarm(it.planned.at.toInstant().toEpochMilli(), KIND_PROGRAMME, it.planned.requestCode, null, it.title, it.text)
        }
        BootMirror(context).write(mirrored + programmeMirrored)
        // Last: the alarms and their copy must not wait for the launcher.
        refreshWidget(now)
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
        try {
            // A redraw that gets stuck must not hold up the next re-plan.
            if (withTimeoutOrNull(WIDGET_LIMIT_MS) { TodayWidget.refresh(context, container) } == false) return
            arm(CODE_MIDNIGHT, now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant().toEpochMilli(), KIND_LIVE, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Refreshing the widget failed", e)
        }
    }

    private class ProgrammeAlarm(val planned: ReminderPlanner.Planned, val title: String, val text: String)

    /** [staleNotificationIds]: posted reminders (150 to 152) whose run is stopped, finished or already done today. */
    private class ProgrammeState(val alarms: List<ProgrammeAlarm>, val staleNotificationIds: List<Int>)

    private fun cancelProgrammeNotifications(ids: List<Int>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ids.forEach { runCatching { manager.cancel(it) } }
    }

    /** The next reminder of each active run that has a time, with its notification text written out in advance. */
    private suspend fun programmeState(texts: Context, now: ZonedDateTime): ProgrammeState {
        // Oldest first: the repository lists newest first, and a run keeps its code for as long as it is active.
        val runs = activeRuns().reversed()
        val today = ProgrammeRules.programmeDate(now)
        val stale = (0 until ReminderPlanner.MAX_RUNS).filter { i ->
            val r = runs.getOrNull(i)
            if (r == null) {
                true
            } else {
                val day = ProgrammeRules.dayNumber(r.start, today)
                day !in 1..r.programme.days || r.days[day]?.done == true
            }
        }.map { Notifications.ID_PROGRAMME_FIRST + it }
        val inputs = runs.map { r ->
            val day = ProgrammeRules.dayNumber(r.start, today)
            ReminderInput(r.id, r.start, r.programme.days, r.reminder, r.days[day]?.done == true)
        }
        val alarms = ReminderPlanner.plan(inputs, now).mapNotNull { p ->
            val run = runs.firstOrNull { it.id == p.runId } ?: return@mapNotNull null
            val (title, text) = Notifications.programmeText(texts, run, ProgrammeRules.programmeDate(p.at))
            ProgrammeAlarm(p, title, text)
        }
        return ProgrammeState(alarms, stale)
    }

    private fun mirror(texts: Context, alarm: PlannedAlarm, reminderMinutes: Int): MirroredAlarm {
        val (kind, slot) = kindOf(alarm.kind)
        val (title, text) = when (val k = alarm.kind) {
            is AlarmKind.PrayerReminder -> Notifications.prayerText(texts, k.slot, isReminder = true, reminderMinutes = reminderMinutes)
            is AlarmKind.PrayerStart -> Notifications.prayerText(texts, k.slot, isReminder = false, reminderMinutes = 0)
            AlarmKind.Bedtime -> Notifications.bedtimeText(texts)
            AlarmKind.TimeLimitEnd -> Notifications.limitUpText(texts)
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

    private fun arm(code: Int, at: Long, kind: String, slot: String?, runId: String? = null) {
        val intent = intentFor().putExtra(EXTRA_CODE, code).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_AT, at)
        if (slot != null) intent.putExtra(EXTRA_SLOT, slot)
        if (runId != null) intent.putExtra(EXTRA_RUN, runId)
        val pi = PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            if (kind == KIND_LIMIT) {
                val show = Notifications.openApp(context, code)
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
            } else if (kind == KIND_LIVE_TICK) {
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
        const val EXTRA_RUN = "run"
        const val KIND_REMINDER = "reminder"
        const val KIND_START = "start"
        const val KIND_BEDTIME = "bedtime"
        const val KIND_LIMIT = "limit"
        const val KIND_PROGRAMME = "programme"
        const val KIND_LIVE = "live"
        const val KIND_LIVE_TICK = "live_tick"
        const val CODE_LIVE = 300
        const val CODE_MIDNIGHT = 301
        const val CODE_LIVE_TICK = 302
        val ALL_CODES = listOf(101, 102, 103, 111, 112, 113, 120, 130, 201, 202, 203, CODE_LIVE, CODE_MIDNIGHT, CODE_LIVE_TICK)
        private const val WIDGET_LIMIT_MS = 10_000L
    }
}
