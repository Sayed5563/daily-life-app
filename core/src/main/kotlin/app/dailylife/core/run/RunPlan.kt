package app.dailylife.core.run

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class RunKind {
    EASY, LONG, SPEED, RACE,
    /** Easy running with harder blocks, in the starter plan. */
    VARIED, STRENGTH, FREE,
    /** A run of a plan that is not here any more. */
    OTHER,
}

/** [running]: counts as running, not walking. */
enum class StepKind(val running: Boolean) {
    WARM_WALK(false), WARM_EASY(true), EASY(true), STRONG(true), MARATHON(true), FAST(true), REST(false), COOL_EASY(true), COOL_WALK(false);

    /** Meant to be easy: here too fast is a mistake. */
    val easy: Boolean get() = this == WARM_EASY || this == EASY || this == COOL_EASY
}

/** One part of a run: so many [seconds], or so many [metres]. [rep] of [reps] when it repeats. */
data class RunStep(val kind: StepKind, val seconds: Int? = null, val metres: Int? = null, val rep: Int = 0, val reps: Int = 0) {
    init { require((seconds == null) != (metres == null) && (seconds ?: metres!!) > 0) }
}

enum class RunLoad { LOW, MEDIUM, HIGH }

/** One session of a plan. [km]: how far, or 0 when it goes by time; [kmIsGuess]: the plan only says about how far. [strength]: minutes. */
data class RunSession(
    val key: String, val week: Int, val kind: RunKind, val steps: List<RunStep>, val km: Double = 0.0, val kmIsGuess: Boolean = false,
    val strides: Int = 0, val strength: Int = 0, val load: RunLoad = RunLoad.LOW,
) {
    val runs: Boolean get() = steps.isNotEmpty()
    val runSeconds: Int get() = steps.filter { it.kind.running }.sumOf { it.seconds ?: 0 }
    val seconds: Int get() = steps.sumOf { it.seconds ?: 0 }
}

/** [phase] is a word of the plan file: prep, build, recovery, peak, taper or race. */
data class RunWeek(val number: Int, val phase: String?, val km: Double, val sessions: List<RunSession>)

/** Seconds for a kilometre, from the fastest to the slowest. */
data class PaceRange(val fast: Int, val slow: Int)

/** [paces]: for each goal time, the pace of [StepKind.EASY], [StepKind.MARATHON] and [StepKind.FAST]. */
data class RunPlan(val weeks: List<RunWeek>, val paces: Map<String, Map<StepKind, PaceRange>> = emptyMap(), val title: String = "") {
    val sessions: List<RunSession> = weeks.flatMap { it.sessions }

    fun pace(goal: String?, step: StepKind): PaceRange? = paces[goal]?.get(if (step.easy) StepKind.EASY else step)
}

/** The plan inside the app: 12 weeks, from 20 minutes to an hour without stopping. */
object StarterPlan {
    private const val WALK = 5 * 60
    const val WEEKS = 12

    /** Minutes of the easy run; times, strong and easy minutes of the varied one; minutes of the long one. */
    private val weeks = listOf(
        listOf(20, 4, 1, 2, 25), listOf(22, 5, 1, 2, 28), listOf(25, 6, 1, 2, 32), listOf(20, 4, 1, 2, 25),
        listOf(25, 5, 2, 2, 35), listOf(28, 6, 2, 2, 40), listOf(30, 5, 3, 2, 45), listOf(25, 4, 2, 2, 35),
        listOf(30, 6, 3, 2, 50), listOf(32, 3, 6, 2, 55), listOf(35, 4, 5, 2, 60), listOf(30, 4, 3, 2, 60),
    )

    val plan: RunPlan = RunPlan(
        weeks.mapIndexed { i, (easy, reps, strong, rest, long) ->
            val n = i + 1
            RunWeek(
                n, null, 0.0,
                listOf(
                    RunSession("w$n-E", n, RunKind.EASY, easyFor(easy)),
                    RunSession("w$n-F", n, RunKind.VARIED, walks(varied(reps, strong * 60, rest * 60)), load = RunLoad.HIGH),
                    RunSession("w$n-L", n, RunKind.LONG, easyFor(long), load = RunLoad.HIGH),
                ),
            )
        },
    )

    /** Minutes of the long run of [week]. */
    fun long(week: Int): Int = weeks[week - 1][4]
    fun easy(week: Int): Int = weeks[week - 1][0]

    /** [week] asks more than all the weeks up to [before]. Weeks of rest do not. */
    fun longer(before: Int, week: Int): Boolean = (1..before).all { long(it) < long(week) }

    /** The next week that asks more than [week], or null when none does. */
    fun harder(week: Int): Int? = (week + 1..WEEKS).firstOrNull { long(it) > long(week) }

    val freeMinutes = listOf(15, 20, 30, 45, 60)

    /** A run outside any plan. */
    fun free(minutes: Int) = RunSession(FREE, 0, RunKind.FREE, easyFor(minutes))

    const val FREE = "free"

    private fun walks(middle: List<RunStep>) = listOf(RunStep(StepKind.WARM_WALK, WALK)) + middle + RunStep(StepKind.COOL_WALK, WALK)
    private fun easyFor(minutes: Int) = walks(listOf(RunStep(StepKind.EASY, minutes * 60)))
    private fun varied(reps: Int, strong: Int, rest: Int) = listOf(RunStep(StepKind.EASY, 5 * 60)) +
        (1..reps).flatMap { listOf(RunStep(StepKind.STRONG, strong, rep = it, reps = reps), RunStep(StepKind.EASY, rest, rep = it, reps = reps)) } +
        RunStep(StepKind.EASY, 3 * 60)
}

/** One run that is over, or a strength session. [km] null: not known. [effort] from 1, very easy, to 5, very hard. */
data class RunRecord(
    val id: String, val at: Long, val day: LocalDate, val session: String, val kind: RunKind, val week: Int, val runSeconds: Int, val totalSeconds: Int,
    val km: Double? = null, val effort: Int? = null, val note: String = "", val complete: Boolean = true,
) {
    val isRun: Boolean get() = kind != RunKind.STRENGTH
}

enum class RunAdvice { START, READY, DONE_TODAY, REST_FIRST, BACK_ONE, BACK_TWO, FINISHED }

/**
 * Where the user is in a plan. The sessions go in order, not by date: a day that was missed changes nothing, the same session
 * waits for the next of the chosen [days]. [position]: the first session still to do. [date]: the day the user moved it to.
 */
data class RunProgress(
    val plan: RunPlan, val position: Int = 0, val days: Set<DayOfWeek> = DefaultDays, val date: LocalDate? = null,
) {
    private val runs = plan.sessions.withIndex().filter { it.value.runs }
    private val at = runs.indexOfFirst { it.index >= position }

    /** The next run, or null when the plan is finished. */
    val next: RunSession? get() = runs.getOrNull(at)?.value

    /** The week of the next run. */
    val week: RunWeek? get() = next?.let { n -> plan.weeks.firstOrNull { it.number == n.week } }

    private fun dayFrom(from: LocalDate): LocalDate = days.ifEmpty { DefaultDays }.let { d -> generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek in d } }

    /** The day of the next run: never in the past, and never a second one on a day with a run. */
    fun nextDate(today: LocalDate, lastRun: LocalDate?): LocalDate {
        val from = if (lastRun == today) today.plusDays(1) else today
        return date?.takeIf { it >= from } ?: dayFrom(from)
    }

    /** The next run and those after it, each on its day. */
    fun ahead(today: LocalDate, lastRun: LocalDate?): Sequence<Pair<LocalDate, RunSession>> {
        if (at < 0) return emptySequence()
        var day = nextDate(today, lastRun)
        return runs.asSequence().drop(at).mapIndexed { i, s ->
            if (i > 0) day = dayFrom(day.plusDays(1))
            day to s.value
        }
    }

    fun moveTo(day: LocalDate) = copy(date = day)

    /** Leaves the next run out. The one after it keeps to its own day. */
    fun skip(today: LocalDate, lastRun: LocalDate?): RunProgress {
        val i = runs.getOrNull(at)?.index ?: return this
        return copy(position = i + 1, date = dayFrom(nextDate(today, lastRun).plusDays(1)))
    }

    /** [key] was run on [today]: the plan goes on after it, on a later day than the one it was meant for. Another run changes nothing. */
    fun done(key: String, today: LocalDate, lastRun: LocalDate?): RunProgress {
        val i = plan.sessions.indexOfFirst { it.key == key }
        if (i < position) return this
        return copy(position = i + 1, date = nextDate(today, lastRun).takeIf { it > today }?.let { dayFrom(it.plusDays(1)) })
    }

    fun pick(key: String): RunProgress = plan.sessions.indexOfFirst { it.key == key }.let { if (it < 0) this else copy(position = it, date = null) }

    /** To the first run of [week]. */
    fun toWeek(week: Int): RunProgress = plan.sessions.indexOfFirst { it.week == week }.let { if (it < 0) this else copy(position = it, date = null) }

    fun back(weeks: Int): RunProgress {
        val target = ((next ?: plan.sessions.lastOrNull() ?: return this).week - weeks).coerceAtLeast(plan.weeks.first().number)
        return copy(position = plan.sessions.indexOfFirst { it.week >= target }.coerceAtLeast(0), date = null)
    }

    /** Strength of this week that stands on its own, without a run, and is not done yet. It never holds up the runs. */
    fun strength(log: List<RunRecord>, today: LocalDate): RunSession? {
        val done = log.filter { it.day > today.minusDays(STRENGTH_DAYS) }.map { it.session }.toSet()
        return week?.sessions?.firstOrNull { !it.runs && it.strength > 0 && it.key !in done }
    }

    /** [placed]: the day the user chose this place in the plan. A long time without a run before it is known already. */
    fun advice(log: List<RunRecord>, today: LocalDate, placed: LocalDate? = null): RunAdvice {
        val session = next ?: return RunAdvice.FINISHED
        val last = log.filter { it.isRun }.maxByOrNull { it.at } ?: return RunAdvice.START
        val ran = ChronoUnit.DAYS.between(last.day, today)
        val since = if (placed != null && placed > last.day && ran > 1) ChronoUnit.DAYS.between(placed, today).coerceAtLeast(2) else ran
        val first = plan.weeks.first().number
        val lastLoad = plan.sessions.firstOrNull { it.key == last.session }?.load ?: RunLoad.MEDIUM
        return when {
            since <= 0 -> RunAdvice.DONE_TODAY
            since >= 21 && session.week > first + 1 -> RunAdvice.BACK_TWO
            since >= 10 && session.week > first -> RunAdvice.BACK_ONE
            since == 1L && session.load == RunLoad.HIGH && lastLoad != RunLoad.LOW -> RunAdvice.REST_FIRST
            else -> RunAdvice.READY
        }
    }

    companion object {
        val DefaultDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
        private const val STRENGTH_DAYS = 10L
    }
}

data class RunWeekTotal(val monday: LocalDate, val runs: Int, val km: Double, val minutes: Int)

data class RunStats(val runs: Int, val km: Double, val seconds: Int, val longestKm: Double, val longestSeconds: Int, val weeks: List<RunWeekTotal>) {
    val thisWeek: RunWeekTotal get() = weeks.last()
}

/** [weeks][RunStats.weeks]: the last 8, the oldest first. Strength is not counted. */
fun runStats(log: List<RunRecord>, today: LocalDate): RunStats {
    val runs = log.filter { it.isRun }
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    return RunStats(
        runs.size, runs.sumOf { it.km ?: 0.0 }, runs.sumOf { it.runSeconds }, runs.maxOfOrNull { it.km ?: 0.0 } ?: 0.0, runs.maxOfOrNull { it.runSeconds } ?: 0,
        (7 downTo 0).map { back ->
            val start = monday.minusWeeks(back.toLong())
            val week = runs.filter { it.day >= start && it.day < start.plusWeeks(1) }
            RunWeekTotal(start, week.size, week.sumOf { it.km ?: 0.0 }, week.sumOf { it.runSeconds } / 60)
        },
    )
}
