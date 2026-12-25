package app.dailylife.core.things

import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.limit.TimeLimitRecord
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Something the user wants to do on its [days]: any time that day, or with one reminder at [time]. With [minutes] it has a
 * timer, and is done when that has run.
 */
data class Thing(
    val id: String,
    val name: String,
    val time: LocalTime? = null,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val minutes: Int? = null,
    /** Time a day for it, kept by the focus tracker. */
    val focus: FocusPlan? = null,
)

/** Every thing whose reminder falls at the same moment. */
data class ThingReminder(val at: ZonedDateTime, val things: List<Thing>)

object Things {
    /** The things due on [date], in the order they were added. */
    fun on(date: LocalDate, things: List<Thing>): List<Thing> = things.filter { date.dayOfWeek in it.days }

    /** The reminders after [now] in the coming week, soonest first. A thing in [doneToday] stays quiet today. */
    fun reminders(things: List<Thing>, now: ZonedDateTime, doneToday: Set<String> = emptySet()): List<ThingReminder> {
        val today = now.toLocalDate()
        return (0L..DAYS_AHEAD).map(today::plusDays)
            .flatMap { date ->
                on(date, things).filter { it.time != null && !(date == today && it.id in doneToday) }
                    .map { date.atTime(it.time).atZone(now.zone) to it }
            }
            .filter { it.first.isAfter(now) }
            .groupBy({ it.first }, { it.second })
            .map { (at, list) -> ThingReminder(at, list) }
            .sortedBy { it.at }
    }

    private const val DAYS_AHEAD = 7L
}

/** The timer of a thing: it runs until the thing is done, where gaming time runs until it has to stop. */
object ThingTimer {
    const val STEP = 5
    val Range = 5..180
    const val DEFAULT = 20
    private const val PREFIX = "thing:"

    /** The id its sessions are logged under, so they are never taken for gaming. */
    fun id(thingId: String): String = PREFIX + thingId

    /** The thing a session belongs to; null for any other timer. */
    fun thingId(sessionId: String): String? = sessionId.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)

    /** Minutes of [thing]'s timer still to go today; all of them again once it has run and was unticked. */
    fun left(thing: Thing, today: List<TimeLimitRecord>): Int {
        val minutes = thing.minutes ?: return 0
        val left = minutes - today.filter { it.blockId == id(thing.id) }.sumOf { it.usedMinutes }
        return if (left > 0) left else minutes
    }
}

/** The daily gaming time: used whenever the user likes. */
object GamingBudget {
    /** The id its sessions are logged under. */
    const val ID = "gaming"
    const val STEP = 15
    val Range = 15..300

    /** Minutes played, of everything timed on a day: what a thing's timer ran is not gaming. */
    fun used(today: List<TimeLimitRecord>): Int = today.filter { ThingTimer.thingId(it.blockId) == null }.sumOf { it.usedMinutes }

    fun left(allowance: Int, used: Int): Int = (allowance - used).coerceAtLeast(0)

    /** Closed until one thing is done; a day with nothing on the list has nothing to wait for. */
    fun locked(rule: Boolean, today: List<Thing>, done: Set<String>): Boolean = rule && today.isNotEmpty() && today.none { it.id in done }
}
