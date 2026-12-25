package app.dailylife.core.focus

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Work in blocks with breaks: a longer break after every [longEvery] blocks. */
data class FocusBlocks(val focus: Int = 25, val pause: Int = 5, val longPause: Int = 15, val longEvery: Int = 4) {
    fun sane() = copy(focus = focus.coerceIn(5, 120), pause = pause.coerceIn(1, 60), longPause = longPause.coerceIn(1, 90), longEvery = longEvery.coerceIn(2, 8))
}

/** Time a day for one of the user's things: at least [minutes] of it (a goal) or at most (a limit). */
data class FocusPlan(val limit: Boolean = false, val minutes: Int = 60, val blocks: FocusBlocks? = null) {
    fun sane() = copy(minutes = minutes.coerceIn(Range), blocks = blocks?.sane())

    companion object {
        const val STEP = 15
        val Range = 15..720
    }
}

enum class FocusPhase { FOCUS, BREAK, FREE, PAUSED }

data class FocusSpan(val thing: String, val start: Instant, val end: Instant, val day: LocalDate)

/** What runs now. [ends] is null while nothing ends by itself. */
data class FocusRun(
    val thing: String,
    val phase: FocusPhase,
    val since: Instant,
    val ends: Instant? = null,
    val block: Int = 0,
    /** Paused out of this phase, with this much of a block to go. */
    val from: FocusPhase? = null,
    val left: Duration? = null,
    /** The last sign that the user is still there; a clock without an end stops when it is too long ago. */
    val seen: Instant = since,
)

/**
 * The focus tracker. Pure: the clock, the zone and the things' plans come in from outside. A day begins at [dayStart]
 * o'clock, so work after midnight still counts for the evening before.
 */
data class FocusState(
    val spans: List<FocusSpan> = emptyList(),
    val run: FocusRun? = null,
    /** The target of each thing on each day, so a change today does not rewrite the days before. */
    val targets: Map<LocalDate, Map<String, FocusPlan>> = emptyMap(),
    val blocksDone: Map<LocalDate, Map<String, Int>> = emptyMap(),
    val dayStart: Int = 4,
) {
    fun day(at: Instant, zone: ZoneId): LocalDate = at.atZone(zone).minusHours(dayStart.toLong()).toLocalDate()

    fun blocks(day: LocalDate, thing: String): Int = blocksDone[day]?.get(thing) ?: 0

    /** Time spent on [thing] on [day], what runs now included. */
    fun spent(thing: String, day: LocalDate, now: Instant, zone: ZoneId): Duration {
        val r = run
        val open = if (r != null && r.thing == thing) openSpans(now, zone) else emptyList()
        return (spans + open).filter { it.thing == thing && it.day == day }.fold(Duration.ZERO) { sum, s -> sum + Duration.between(s.start, s.end) }
    }

    fun start(thing: String, plan: FocusPlan, now: Instant, zone: ZoneId): FocusState {
        val s = advance(now, zone, mapOf(thing to plan)).first
        val r = s.run
        if (r != null && r.thing == thing && r.phase != FocusPhase.BREAK) return if (r.phase == FocusPhase.PAUSED) s.resume(now) else s
        // A block cut short by starting something else still counts.
        val counted = if (r != null && r.phase == FocusPhase.FOCUS) s.addBlock(s.day(r.since, zone), r.thing) else s
        val closed = counted.copy(spans = s.spans + s.openSpans(now, zone))
        val blocks = plan.blocks
        val run = if (blocks == null) FocusRun(thing, FocusPhase.FREE, now)
        else FocusRun(thing, FocusPhase.FOCUS, now, now + Duration.ofMinutes(blocks.focus.toLong()), closed.blocks(s.day(now, zone), thing) + 1)
        return closed.copy(run = run)
    }

    fun pause(now: Instant, zone: ZoneId): FocusState {
        val r = run?.takeIf { it.phase == FocusPhase.FOCUS || it.phase == FocusPhase.FREE } ?: return this
        val left = r.ends?.let { Duration.between(now, it).coerceAtLeast(Duration.ZERO) }
        return copy(spans = spans + openSpans(now, zone), run = r.copy(phase = FocusPhase.PAUSED, since = now, ends = null, from = r.phase, left = left))
    }

    fun resume(now: Instant): FocusState {
        val r = run?.takeIf { it.phase == FocusPhase.PAUSED } ?: return this
        val back = r.from ?: FocusPhase.FREE
        return copy(run = r.copy(phase = back, since = now, ends = if (back == FocusPhase.FOCUS) now + (r.left ?: Duration.ZERO) else null, from = null, left = null, seen = now))
    }

    /** Ends the block now: it counts, and the break begins. */
    fun endBlock(now: Instant, zone: ZoneId, plan: FocusPlan?): FocusState {
        val r = run?.takeIf { it.phase == FocusPhase.FOCUS } ?: return this
        val blocks = plan?.blocks ?: return done(now, zone)
        val end = minOf(now, r.ends ?: now)
        val day = day(r.since, zone)
        val s = copy(spans = spans + openSpans(end, zone)).addBlock(day, r.thing)
        val rest = if (s.blocks(day, r.thing) % blocks.longEvery == 0) blocks.longPause else blocks.pause
        return s.copy(run = r.copy(phase = FocusPhase.BREAK, since = end, ends = end + Duration.ofMinutes(rest.toLong())))
    }

    fun longerBreak(minutes: Int, now: Instant): FocusState {
        val r = run?.takeIf { it.phase == FocusPhase.BREAK } ?: return this
        return copy(run = r.copy(ends = maxOf(r.ends ?: now, now) + Duration.ofMinutes(minutes.toLong())))
    }

    fun done(now: Instant, zone: ZoneId): FocusState = copy(spans = spans + openSpans(now, zone), run = null)

    /** The user is here: a clock without an end goes on. */
    fun seen(now: Instant): FocusState = run?.takeIf { it.phase == FocusPhase.FREE }?.let { copy(run = it.copy(seen = now)) } ?: this

    /**
     * Catches up with [now]: a block that is over becomes a break, and a clock nobody looked at stopped when it asked.
     * The second value is when such a clock stopped.
     */
    fun advance(now: Instant, zone: ZoneId, plans: Map<String, FocusPlan>): Pair<FocusState, Instant?> {
        val r = run ?: return this to null
        val ends = r.ends
        if (r.phase == FocusPhase.FOCUS && ends != null && now >= ends) return endBlock(ends, zone, plans[r.thing]) to null
        if (r.phase == FocusPhase.FREE && now >= r.seen + ASK_EVERY + ASK_GRACE) {
            val at = r.seen + ASK_EVERY
            return done(at, zone) to at
        }
        return this to null
    }

    /** Remembers today's targets and forgets what is older than [KEEP_DAYS] days. */
    fun tidy(now: Instant, zone: ZoneId, plans: Map<String, FocusPlan>): FocusState {
        val today = day(now, zone)
        val first = today.minusDays(KEEP_DAYS)
        return copy(
            spans = spans.filter { it.day >= first }, blocksDone = blocksDone.filterKeys { it >= first },
            targets = targets.filterKeys { it >= first } + (today to plans),
        )
    }

    /** Whether the target of [day] was met; null when the thing had none that day. */
    fun met(thing: String, day: LocalDate, now: Instant, zone: ZoneId): Boolean? {
        val plan = targets.filterKeys { it <= day }.entries.sortedByDescending { it.key }.firstNotNullOfOrNull { it.value[thing] } ?: return null
        val minutes = spent(thing, day, now, zone).toMinutes()
        return if (plan.limit) minutes <= plan.minutes else minutes >= plan.minutes
    }

    /** Days in a row, ending yesterday or today. */
    fun streak(thing: String, now: Instant, zone: ZoneId): Int {
        val today = day(now, zone)
        var n = if (met(thing, today, now, zone) == true) 1 else 0
        var d = today.minusDays(1)
        while (met(thing, d, now, zone) == true) { n++; d = d.minusDays(1) }
        return n
    }

    /** This and what [old] knows too, from a saved file: nothing twice, and nothing here is changed. */
    fun with(old: FocusState): FocusState = copy(
        spans = (spans + old.spans).distinctBy { Triple(it.thing, it.start, it.end) }.sortedBy { it.start },
        targets = (old.targets.keys + targets.keys).associateWith { old.targets[it].orEmpty() + targets[it].orEmpty() },
        blocksDone = (old.blocksDone.keys + blocksDone.keys).associateWith { day ->
            val a = blocksDone[day].orEmpty()
            val b = old.blocksDone[day].orEmpty()
            (a.keys + b.keys).associateWith { maxOf(a[it] ?: 0, b[it] ?: 0) }
        },
    )

    /** When the app has to look again, by itself: the end of a block or a break, or the question whether it goes on. */
    fun wakeAt(now: Instant): Instant? {
        val r = run ?: return null
        if (r.phase == FocusPhase.FREE) return (r.seen + ASK_EVERY).let { if (it > now) it else it + ASK_GRACE }
        // A block that ended while the phone was off is told at once.
        return r.ends?.let { if (it > now) it else if (r.phase == FocusPhase.FOCUS) now else null }
    }

    private fun addBlock(day: LocalDate, thing: String) =
        copy(blocksDone = blocksDone + (day to (blocksDone[day].orEmpty() + (thing to blocks(day, thing) + 1))))

    /** What runs now as closed pieces, cut where a day ends. A block counts whole for the day it began. */
    private fun openSpans(now: Instant, zone: ZoneId): List<FocusSpan> {
        val r = run ?: return emptyList()
        if (r.phase == FocusPhase.FOCUS) {
            val end = minOf(now, r.ends ?: now)
            return if (end > r.since) listOf(FocusSpan(r.thing, r.since, end, day(r.since, zone))) else emptyList()
        }
        if (r.phase != FocusPhase.FREE) return emptyList()
        val out = mutableListOf<FocusSpan>()
        var from = r.since
        while (from < now) {
            val day = day(from, zone)
            val to = minOf(now, day.plusDays(1).atTime(dayStart, 0).atZone(zone).toInstant()).let { if (it > from) it else now }
            out += FocusSpan(r.thing, from, to, day)
            from = to
        }
        return out
    }

    companion object {
        /** A clock without an end asks whether it should go on this often, and stops when nobody answers. */
        val ASK_EVERY: Duration = Duration.ofHours(2)
        val ASK_GRACE: Duration = Duration.ofMinutes(15)
        const val KEEP_DAYS = 90L
    }
}
