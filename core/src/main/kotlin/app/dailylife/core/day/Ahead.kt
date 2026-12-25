package app.dailylife.core.day

import app.dailylife.core.meals.Meal
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.run.RunSession
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** About how long a run takes. Distance is counted at an easy pace, so it is rather too long than too short. */
val RunSession.aboutMinutes: Int get() = ((steps.sumOf { (it.seconds ?: 0) + (it.metres ?: 0) / 2.5 }) / 60).toInt()

/** Something of the day that a run would get in the way of, at [at]. */
sealed interface Clash {
    val at: ZonedDateTime

    data class PrayerStarts(val slot: PrayerSlot, override val at: ZonedDateTime) : Clash
    /** Its time runs out during the run, and it is not ticked. */
    data class PrayerEnds(val slot: PrayerSlot, override val at: ZonedDateTime) : Clash
    data class MealDuring(val meal: Meal, override val at: ZonedDateTime) : Clash
    /** Too soon after eating. */
    data class MealBefore(val meal: Meal, override val at: ZonedDateTime) : Clash
}

/** The day a run has to fit into: [meals] are those still to eat or eaten on the day of [prayers]. */
class RunDay(private val prayers: PrayerDay, private val prayed: Set<PrayerSlot>, private val meals: List<Meal>) {
    /** What a run of [minutes] from [start] on would clash with, the most important first. */
    fun clashes(start: ZonedDateTime, minutes: Int): List<Clash> {
        val end = start.plusMinutes(minutes.toLong())
        fun inside(t: ZonedDateTime) = !t.isBefore(start) && t.isBefore(end)
        val open = prayers.slots.filter { it.slot !in prayed }
        return open.filter { inside(it.end) }.map { Clash.PrayerEnds(it.slot, it.end) } +
            open.filter { inside(it.start) }.map { Clash.PrayerStarts(it.slot, it.start) } +
            meals.map { it to prayers.date.atTime(it.time).atZone(start.zone) }.mapNotNull { (m, at) ->
                when {
                    inside(at) -> Clash.MealDuring(m, at)
                    at.isBefore(start) && at.isAfter(start.minusMinutes(AFTER_MEAL)) -> Clash.MealBefore(m, at)
                    else -> null
                }
            }
    }

    /** The first quarter of an hour after [from], today and not late, at which nothing clashes. */
    fun freeStart(from: ZonedDateTime, minutes: Int): LocalTime? {
        val first = from.truncatedTo(ChronoUnit.HOURS)
        return generateSequence(first) { it.plusMinutes(15) }.dropWhile { !it.isAfter(from) }
            .takeWhile { it.toLocalDate() == prayers.date && it.toLocalTime() <= LATEST }
            .firstOrNull { clashes(it, minutes).isEmpty() }?.toLocalTime()
    }

    private companion object {
        const val AFTER_MEAL = 45L
        val LATEST: LocalTime = LocalTime.of(21, 0)
    }
}

enum class WakeReason { FAJR, SUNRISE, RUN }

/** A time to wake up at. Only ever offered: nothing is set by itself. */
data class WakeIdea(val reason: WakeReason, val at: ZonedDateTime)

/** The morning to think of at [now]: today's until its sunrise, tomorrow's in the evening; null in between. */
fun morningAhead(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay): PrayerDay? = when {
    now.isBefore(today[PrayerSlot.FAJR].end.minusMinutes(BEFORE_SUNRISE)) -> today
    now.hour >= EVENING -> tomorrow
    else -> null
}

/**
 * Times to wake up at on [morning], when no alarm of [rings] is early enough: for Fajr, or for a run at [runAt] in the morning.
 */
fun wakeIdeas(now: ZonedDateTime, morning: PrayerDay, runAt: LocalTime?, rings: List<Instant>): List<WakeIdea> {
    val fajr = morning[PrayerSlot.FAJR]
    val run = runAt?.takeIf { it < LocalTime.NOON && it >= LocalTime.of(4, 0) }?.let { morning.date.atTime(it).atZone(fajr.start.zone) }
    fun rung(until: ZonedDateTime) = rings.any { it >= fajr.start.minusHours(1).toInstant() && it <= until.toInstant() }
    val ideas = mutableListOf<WakeIdea>()
    if (!rung(fajr.end)) {
        ideas += WakeIdea(WakeReason.FAJR, fajr.start.toFive(up = true))
        // In winter Fajr is near this; in summer it is a night's sleep away.
        val late = fajr.end.minusMinutes(BEFORE_SUNRISE).toFive(up = false)
        if (late.isAfter(fajr.start.plusMinutes(20))) ideas += WakeIdea(WakeReason.SUNRISE, late)
    }
    if (run != null) {
        val up = run.minusMinutes(BEFORE_RUN)
        if (rings.none { it <= up.toInstant() && it >= up.minusHours(4).toInstant() }) ideas += WakeIdea(WakeReason.RUN, up)
    }
    return ideas.filter { it.at.isAfter(now) }.distinctBy { it.at }.sortedBy { it.at }
}

private fun ZonedDateTime.toFive(up: Boolean): ZonedDateTime {
    val whole = truncatedTo(ChronoUnit.MINUTES)
    val over = whole.minute % 5L
    return if (over == 0L && (!up || whole == this)) whole else if (up) whole.plusMinutes(5 - over) else whole.minusMinutes(over)
}

private const val BEFORE_SUNRISE = 45L
private const val BEFORE_RUN = 45L
private const val EVENING = 17
