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
import java.time.ZonedDateTime
import app.dailylife.programme.Run
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class AlarmScheduler(
    private val context: Context,
    private val container: AppContainer,
    /** Where the active programme runs come from; a seam so a failing source can be tested. */
    private val activeRuns: suspend () -> List<Run> = { container.programmes.active().first() },
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** Cancels every fixed request code, then sets what [AlarmPlanner] says should exist now. */
    suspend fun rescheduleAll() {
        val settings = container.settings.settings.first()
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
            programmeState(now)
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
            .map { mirror(it, settings.reminderMinutes) }
        val programmeMirrored = programmes.map {
            MirroredAlarm(it.planned.at.toInstant().toEpochMilli(), KIND_PROGRAMME, it.planned.requestCode, null, it.title, it.text)
        }
        BootMirror(context).write(mirrored + programmeMirrored)
    }

    private class ProgrammeAlarm(val planned: ReminderPlanner.Planned, val title: String, val text: String)

    /** [staleNotificationIds]: posted reminders (150 to 152) whose run is stopped, finished or already done today. */
    private class ProgrammeState(val alarms: List<ProgrammeAlarm>, val staleNotificationIds: List<Int>)

    private fun cancelProgrammeNotifications(ids: List<Int>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ids.forEach { runCatching { manager.cancel(it) } }
    }

    /** The next reminder of each active run that has a time, with its notification text written out in advance. */
    private suspend fun programmeState(now: ZonedDateTime): ProgrammeState {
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
            val (title, text) = Notifications.programmeText(context, run, ProgrammeRules.programmeDate(p.at))
            ProgrammeAlarm(p, title, text)
        }
        return ProgrammeState(alarms, stale)
    }

    private fun mirror(alarm: PlannedAlarm, reminderMinutes: Int): MirroredAlarm {
        val (kind, slot) = kindOf(alarm.kind)
        val (title, text) = when (val k = alarm.kind) {
            is AlarmKind.PrayerReminder -> Notifications.prayerText(context, k.slot, isReminder = true, reminderMinutes = reminderMinutes)
            is AlarmKind.PrayerStart -> Notifications.prayerText(context, k.slot, isReminder = false, reminderMinutes = 0)
            AlarmKind.Bedtime -> Notifications.bedtimeText(context)
            AlarmKind.TimeLimitEnd -> Notifications.limitUpText(context)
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
        val ALL_CODES = listOf(101, 102, 103, 111, 112, 113, 120, 130, 201, 202, 203)
    }
}
