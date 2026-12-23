package app.dailylife.core.things

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Something the user wants to do on its [days]: any time that day, or with one reminder at [time]. */
data class Thing(
    val id: String,
    val name: String,
    val time: LocalTime? = null,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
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

/** The daily gaming time: used whenever the user likes. */
object GamingBudget {
    /** The id its sessions are logged under. */
    const val ID = "gaming"
    const val STEP = 15
    val Range = 15..300

    fun left(allowance: Int, used: Int): Int = (allowance - used).coerceAtLeast(0)

    /** Closed until one thing is done; a day with nothing on the list has nothing to wait for. */
    fun locked(rule: Boolean, today: List<Thing>, done: Set<String>): Boolean = rule && today.isNotEmpty() && today.none { it.id in done }
}
