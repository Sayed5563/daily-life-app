package app.dailylife.core.train

import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.StarterPlan

/** How far the user can run now without stopping. */
enum class RunNow { NOT_YET, TEN_MINUTES, THREE_KM, FIVE_KM, TEN_KM }

/** Runs in the last four weeks: none, 1 to 3, 4 to 7, 8 or more. */
enum class Lately { NONE, FEW, SOME, MANY }

/** In one go: 0 to 4, 5 to 9, 10 to 19, 20 or more. */
enum class PushUps { FEW, SOME, MANY, LOTS }

/** A plank: under 20 seconds, 20 to 39, 40 to 59, a minute or more. */
enum class Hold { SHORT, SOME, LONG, MINUTE }

/** What the user said. Null: not asked, as that part is hidden or follows a plan of its own. */
data class StartAnswers(val run: RunNow? = null, val lately: Lately? = null, val push: PushUps? = null, val hold: Hold? = null, val pain: Boolean = false)

/** Where to begin. [week]: of the starter plan, or null when the runs were not asked about; [places]: of the exercises, empty when those were not. */
data class StartPoint(val week: Int?, val places: Map<Slot, Place>) {
    /** The first session of [week] in the plan. */
    val position: Int? get() = week?.let { w -> StarterPlan.plan.sessions.indexOfFirst { it.week == w } }
}

/**
 * A careful guess from five answers, not a test. Lungs come back faster than knees and tendons, so somebody who could run far but
 * has not run lately begins lower. [shift]: the user wants it easier, below 0, or harder.
 */
fun startPoint(a: StartAnswers, shift: Int = 0): StartPoint = StartPoint(
    a.run?.let { run ->
        val week = if (a.pain) 1 else when (run) {
            RunNow.NOT_YET, RunNow.TEN_MINUTES -> 1
            RunNow.THREE_KM -> listOf(1, 1, 2, 3)[(a.lately ?: Lately.NONE).ordinal]
            RunNow.FIVE_KM -> listOf(2, 3, 5, 6)[(a.lately ?: Lately.NONE).ordinal]
            RunNow.TEN_KM -> listOf(5, 7, 9, 9)[(a.lately ?: Lately.NONE).ordinal]
        }
        StartWeeks[(StartWeeks.indexOf(week) + shift).coerceIn(StartWeeks.indices)]
    },
    if (a.push == null || a.hold == null) emptyMap() else Slot.entries.associateWith { slot ->
        var at = first(slot, a, a.push, a.hold)
        repeat(minOf(kotlin.math.abs(shift), MAX_SHIFT)) { at = slot.after(at, if (shift > 0) Felt.EASY else Felt.HARD) }
        at
    },
)

private fun first(slot: Slot, a: StartAnswers, push: PushUps, hold: Hold): Place {
    if (a.pain) return Place(0, slot.rungs[0].low)
    // Legs that run often can do more from the first day.
    val legs = a.run != null && a.run >= RunNow.FIVE_KM && a.lately != null && a.lately >= Lately.SOME
    return slot.fit(
        when (slot) {
            Slot.PUSH -> listOf(Place(0, 6), Place(1, 5), Place(1, 8), Place(2, 8))[push.ordinal]
            Slot.PIKE -> listOf(Place(0, 6), Place(0, 10), Place(1, 6), Place(1, 8))[push.ordinal]
            Slot.ROW, Slot.SNOW -> listOf(Place(0, 8), Place(0, 8), Place(0, 10), Place(1, 8))[push.ordinal]
            Slot.PLANK -> listOf(Place(0, 20), Place(1, 20), Place(1, 30), Place(1, 40))[hold.ordinal]
            Slot.SIDE -> listOf(Place(0, 15), Place(0, 20), Place(1, 15), Place(1, 20))[hold.ordinal]
            Slot.SQUAT -> Place(0, if (legs) 12 else 8)
            Slot.SPLIT -> Place(0, if (legs) 10 else 8)
            Slot.BRIDGE, Slot.CALF_BENT -> Place(0, if (legs) 13 else 10)
            Slot.CALF -> if (a.run == null || a.run >= RunNow.THREE_KM) Place(1, if (legs) 10 else 8) else Place(0, 12)
            Slot.BRIDGE_ONE -> Place(1, if (legs) 8 else 6)
            Slot.GYM_ROW -> listOf(Place(0, 6), Place(0, 8), Place(1, 6), Place(1, 8))[push.ordinal]
            Slot.GYM_PUSH -> listOf(Place(0, 6), Place(1, 6), Place(1, 10), Place(2, 8))[push.ordinal]
            Slot.GYM_SPLIT -> Place(if (legs) 1 else 0, if (legs) 6 else 8)
            Slot.GYM_ONE_ROW, Slot.GYM_HINGE -> Place(0, 8)
        },
    )
}

/** Nobody begins in a week of rest. */
private val StartWeeks = (1..StarterPlan.WEEKS).filter { StarterPlan.longer(it - 1, it) }
private const val MAX_SHIFT = 4

enum class RunFeel { TOO_EASY, TOO_HARD }

/**
 * The last two runs both felt very easy, or both very hard. Only whole runs of the plan count, and only those after [seen], the
 * time of the last run the user was asked about, so that the same two never ask again.
 */
fun runFeel(log: List<RunRecord>, seen: Long): RunFeel? {
    val last = log.filter { it.isRun && it.complete && it.kind != RunKind.FREE && it.kind != RunKind.OTHER && it.at > seen }.sortedByDescending { it.at }.take(2)
    return when {
        last.size < 2 -> null
        last.all { it.effort == 1 } -> RunFeel.TOO_EASY
        last.all { it.effort == 5 } -> RunFeel.TOO_HARD
        else -> null
    }
}
