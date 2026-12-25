package app.dailylife.core.wake

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** An alarm clock alarm. With no [days] it rings once and then switches itself off. */
data class WakeAlarm(
    val id: Int,
    val time: LocalTime,
    val name: String = "",
    val days: Set<DayOfWeek> = emptySet(),
    val on: Boolean = true,
    val snoozeMinutes: Int = SNOOZE_DEFAULT,
    /** Everything up to here has rung, was missed, or came before the alarm was set. */
    val doneUntil: Instant = Instant.EPOCH,
    val snoozedUntil: Instant? = null,
    /** The moment it is ringing for; kept until Stop or Snooze, so a restart in the middle is noticed. */
    val ringing: Instant? = null,
    val extras: WakeExtras = WakeExtras(),
    /** How often it has been snoozed since it first rang. */
    val snoozes: Int = 0,
    /** Rings in quiet hours that let important alarms through. */
    val important: Boolean = false,
    val category: WakeCategory = WakeCategory.PERSONAL,
    /** The quick timer: rings at exactly this moment, whatever [time] says. */
    val at: Instant? = null,
) {
    val once: Boolean get() = days.isEmpty()
    val timer: Boolean get() = at != null

    /** With a wake-up task the snoozes run out; then only the task stops it. Null: no limit. */
    val snoozesLeft: Int? get() = if (extras.task == WakeTaskKind.NONE) null else (TASK_SNOOZES - snoozes).coerceAtLeast(0)

    companion object {
        const val SNOOZE_STEP = 5
        const val SNOOZE_DEFAULT = 5
        const val TASK_SNOOZES = 2
        val SnoozeRange = 5..30
    }
}

enum class WakeCategory { WORK, SCHOOL, GYM, STUDY, PERSONAL, OTHER }

/** When alarms ring. Pure: the phone's clock and zone come in from outside. */
object WakePlan {
    /** An alarm whose moment passed while the phone was off still rings this long after it; later it counts as missed. */
    val GRACE: Duration = Duration.ofMinutes(30)

    /** A small step back of the phone's clock must not ring an alarm twice; a larger one is a real change. */
    private val CLOCK_SLACK: Duration = Duration.ofMinutes(15)

    /** The first time on the clock after [after] that [alarm] is set for. */
    fun occurrence(alarm: WakeAlarm, after: Instant, zone: ZoneId): Instant {
        alarm.at?.let { return it }
        val from = after.atZone(zone).toLocalDate()
        return (0L..8L).asSequence().map { from.plusDays(it) }
            .filter { alarm.once || it.dayOfWeek in alarm.days }
            // A time the clock skips in spring moves on by the hour that was skipped.
            .map { it.atTime(alarm.time).atZone(zone).toInstant() }
            .first { it > after }
    }

    /** The moment to arm next, or null. It can lie a little in the past: then it rings at once. */
    fun due(alarm: WakeAlarm, zone: ZoneId): Instant? = when {
        !alarm.on -> null
        alarm.ringing != null -> if (alarm.once) null else occurrence(alarm, maxOf(alarm.doneUntil, alarm.ringing), zone)
        else -> alarm.snoozedUntil ?: occurrence(alarm, alarm.doneUntil, zone)
    }

    /**
     * The moment [alarm] will really ring, with what [rules] skip left out; null when it is off or everything is skipped.
     * One that has been snoozed always rings.
     */
    fun nextRing(alarm: WakeAlarm, rules: WakeRules, zone: ZoneId): Instant? {
        var at = due(alarm, zone) ?: return null
        if (alarm.snoozedUntil != null) return at
        repeat(8) {
            if (rules.skip(alarm, at, zone) == null) return at
            if (alarm.once) return null
            at = occurrence(alarm, at, zone)
        }
        return null
    }

    /** Lets the moment [at] go by without ringing. An alarm for one time is then done, as if it had rung. */
    fun skip(alarm: WakeAlarm, at: Instant): WakeAlarm = finish(alarm.copy(ringing = null), at)

    class Settled(val alarm: WakeAlarm, val missed: Boolean)

    /** Drops moments that are too long ago to ring for, and mends what a changed clock would break. */
    fun settle(alarm: WakeAlarm, now: Instant, zone: ZoneId): Settled {
        if (!alarm.on || alarm.ringing != null) return Settled(alarm, false)
        var a = alarm
        if (a.doneUntil > now + CLOCK_SLACK) a = a.copy(doneUntil = now)
        val snooze = a.snoozedUntil
        if (snooze != null) {
            val longest = now + Duration.ofMinutes(a.snoozeMinutes.toLong())
            return when {
                snooze < now - GRACE -> Settled(finish(a, now - GRACE), true)
                snooze > longest -> Settled(a.copy(snoozedUntil = longest), false)
                else -> Settled(a, false)
            }
        }
        if (occurrence(a, a.doneUntil, zone) >= now - GRACE) return Settled(a, false)
        return Settled(finish(a, now - GRACE), true)
    }

    fun ring(alarm: WakeAlarm, at: Instant) = alarm.copy(ringing = at)

    fun stop(alarm: WakeAlarm): WakeAlarm = alarm.ringing?.let { finish(alarm, it) } ?: alarm

    fun snooze(alarm: WakeAlarm, now: Instant): WakeAlarm {
        val at = alarm.ringing ?: return alarm
        return alarm.copy(
            ringing = null, doneUntil = maxOf(alarm.doneUntil, at),
            snoozedUntil = now + Duration.ofMinutes(alarm.snoozeMinutes.toLong()), snoozes = alarm.snoozes + 1,
        )
    }

    /** Switched on or off, or changed: it starts afresh from [now]. */
    fun fresh(alarm: WakeAlarm, on: Boolean, now: Instant) =
        alarm.copy(on = on, doneUntil = now, snoozedUntil = null, ringing = null, snoozes = 0)

    private fun finish(alarm: WakeAlarm, until: Instant) = alarm.copy(
        on = !alarm.once, doneUntil = maxOf(alarm.doneUntil, until), snoozedUntil = null, ringing = null, snoozes = 0,
    )
}
