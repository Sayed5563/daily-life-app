package app.dailylife.core.alarm

import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import java.time.ZonedDateTime

sealed interface AlarmKind {
    data class PrayerReminder(val slot: PrayerSlot) : AlarmKind
    data class PrayerStart(val slot: PrayerSlot) : AlarmKind
    data object Bedtime : AlarmKind
    data object TimeLimitEnd : AlarmKind
}

data class PlannedAlarm(val requestCode: Int, val at: ZonedDateTime, val kind: AlarmKind)

object AlarmPlanner {
    private const val BEDTIME_CODE = 120
    private const val TIME_LIMIT_CODE = 130

    private fun reminderCode(slot: PrayerSlot) = 101 + slot.ordinal
    private fun startCode(slot: PrayerSlot) = 111 + slot.ordinal

    /** The alarms that should exist at [now]: each kind's next future occurrence, sorted by time. */
    fun plan(
        now: ZonedDateTime,
        today: PrayerDay,
        tomorrow: PrayerDay,
        reminderMinutes: Int,
        lock: NightLockSettings,
        activeLimit: TimeLimitSession?,
    ): List<PlannedAlarm> {
        val alarms = mutableListOf<PlannedAlarm>()

        for (slot in PrayerSlot.entries) {
            val todayStart = today[slot].start
            val tomorrowStart = tomorrow[slot].start
            alarms += PlannedAlarm(
                startCode(slot),
                if (todayStart.isAfter(now)) todayStart else tomorrowStart,
                AlarmKind.PrayerStart(slot),
            )
            if (reminderMinutes > 0) {
                val todayReminder = todayStart.minusMinutes(reminderMinutes.toLong())
                val tomorrowReminder = tomorrowStart.minusMinutes(reminderMinutes.toLong())
                alarms += PlannedAlarm(
                    reminderCode(slot),
                    if (todayReminder.isAfter(now)) todayReminder else tomorrowReminder,
                    AlarmKind.PrayerReminder(slot),
                )
            }
        }

        if (lock.enabled) {
            val date = now.toLocalDate()
            var bedtime = date.atTime(lock.bedtime).atZone(now.zone)
            if (!bedtime.isAfter(now)) bedtime = date.plusDays(1).atTime(lock.bedtime).atZone(now.zone)
            alarms += PlannedAlarm(BEDTIME_CODE, bedtime, AlarmKind.Bedtime)
        }

        if (activeLimit != null) {
            val ends = activeLimit.endsAt.atZone(now.zone)
            // An already-passed end (e.g. the phone was off) still fires, so "Time's up" is never lost.
            alarms += PlannedAlarm(
                TIME_LIMIT_CODE,
                if (ends.isAfter(now)) ends else now.plusSeconds(1),
                AlarmKind.TimeLimitEnd,
            )
        }

        return alarms.sortedBy { it.at.toInstant() }
    }
}
