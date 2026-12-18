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
import app.dailylife.core.prayer.SlotTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

class AlarmScheduler(private val context: Context, private val container: AppContainer) {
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

        ALL_CODES.forEach(::cancel)
        planned.forEach(::set)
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
        val kind = alarm.kind
        val intent = intentFor().putExtra(EXTRA_CODE, alarm.requestCode)
        when (kind) {
            is AlarmKind.PrayerReminder -> intent.putExtra(EXTRA_KIND, KIND_REMINDER).putExtra(EXTRA_SLOT, kind.slot.name)
            is AlarmKind.PrayerStart -> intent.putExtra(EXTRA_KIND, KIND_START).putExtra(EXTRA_SLOT, kind.slot.name)
            AlarmKind.Bedtime -> intent.putExtra(EXTRA_KIND, KIND_BEDTIME)
            AlarmKind.TimeLimitEnd -> intent.putExtra(EXTRA_KIND, KIND_LIMIT)
        }
        val pi = PendingIntent.getBroadcast(
            context, alarm.requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val at = alarm.at.toInstant().toEpochMilli()
        runCatching {
            if (kind == AlarmKind.TimeLimitEnd) {
                val show = Notifications.openApp(context, alarm.requestCode)
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi)
            } else if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }.onFailure { e ->
            // Missing exact-alarm access revoked mid-call: fall back rather than lose the reminder.
            Log.w(TAG, "Setting alarm ${alarm.requestCode} failed; falling back to inexact", e)
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
                .onFailure { Log.e(TAG, "Fallback for alarm ${alarm.requestCode} failed", it) }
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
        const val KIND_REMINDER = "reminder"
        const val KIND_START = "start"
        const val KIND_BEDTIME = "bedtime"
        const val KIND_LIMIT = "limit"
        val ALL_CODES = listOf(101, 102, 103, 111, 112, 113, 120, 130)
    }
}
