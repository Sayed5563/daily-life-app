package app.dailylife.run

import android.content.res.Resources
import app.dailylife.R
import app.dailylife.core.run.PaceRange
import app.dailylife.core.run.RunCue
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.Move
import app.dailylife.core.train.Phase
import app.dailylife.core.train.TrainCue
import app.dailylife.core.train.rung
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.RunStep
import app.dailylife.core.run.StepKind
import java.util.Locale
import kotlin.math.roundToInt

/** 12.3 or 12: never more than one figure after the point. */
internal fun kmText(km: Double): String = (km * 10).roundToInt().let { if (it % 10 == 0) "${it / 10}" else "%d.%d".format(Locale.ROOT, it / 10, it % 10) }
internal fun paceText(seconds: Int): String = "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
internal fun paceText(range: PaceRange): String = "${paceText(range.fast)}–${paceText(range.slow)}"

internal fun clockText(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60) else paceText(seconds)

internal fun stepName(kind: StepKind): Int = when (kind) {
    StepKind.WARM_WALK -> R.string.run_step_warm_walk
    StepKind.WARM_EASY -> R.string.run_step_warm_easy
    StepKind.EASY -> R.string.run_step_easy
    StepKind.STRONG -> R.string.run_step_strong
    StepKind.MARATHON -> R.string.run_step_marathon
    StepKind.FAST -> R.string.run_step_fast
    StepKind.REST -> R.string.run_step_rest
    StepKind.COOL_EASY -> R.string.run_step_cool_easy
    StepKind.COOL_WALK -> R.string.run_step_cool_walk
}

internal fun kindName(kind: RunKind): Int = when (kind) {
    RunKind.EASY -> R.string.run_kind_easy
    RunKind.LONG -> R.string.run_kind_long
    RunKind.SPEED -> R.string.run_kind_speed
    RunKind.RACE -> R.string.run_kind_race
    RunKind.VARIED -> R.string.run_kind_varied
    RunKind.STRENGTH -> R.string.run_kind_strength
    RunKind.FREE -> R.string.run_kind_free
    RunKind.OTHER -> R.string.run_kind_other
}

internal fun moveName(m: Move): Int = when (m) {
    Move.WARM_MARCH -> R.string.train_m_warm_march
    Move.WARM_ARMS -> R.string.train_m_warm_arms
    Move.WARM_SQUAT -> R.string.train_m_warm_squat
    Move.WARM_LUNGE -> R.string.train_m_warm_lunge
    Move.SQUAT -> R.string.train_m_squat
    Move.SQUAT_ONE -> R.string.train_m_squat_one
    Move.PUSH_KNEES -> R.string.train_m_push_knees
    Move.PUSH -> R.string.train_m_push
    Move.PUSH_FEET -> R.string.train_m_push_feet
    Move.BRIDGE -> R.string.train_m_bridge
    Move.BRIDGE_FAR -> R.string.train_m_bridge_far
    Move.BRIDGE_ONE -> R.string.train_m_bridge_one
    Move.BRIDGE_ONE_FAR -> R.string.train_m_bridge_one_far
    Move.ROW -> R.string.train_m_row
    Move.ROW_FAR -> R.string.train_m_row_far
    Move.CALF -> R.string.train_m_calf
    Move.CALF_ONE -> R.string.train_m_calf_one
    Move.CALF_STEP -> R.string.train_m_calf_step
    Move.PLANK_KNEES -> R.string.train_m_plank_knees
    Move.PLANK -> R.string.train_m_plank
    Move.PLANK_LEG -> R.string.train_m_plank_leg
    Move.SPLIT -> R.string.train_m_split
    Move.SPLIT_CHAIR -> R.string.train_m_split_chair
    Move.PIKE -> R.string.train_m_pike
    Move.PIKE_FEET -> R.string.train_m_pike_feet
    Move.SNOW -> R.string.train_m_snow
    Move.SNOW_BOTTLES -> R.string.train_m_snow_bottles
    Move.CALF_BENT -> R.string.train_m_calf_bent
    Move.CALF_BENT_ONE -> R.string.train_m_calf_bent_one
    Move.SIDE_KNEES -> R.string.train_m_side_knees
    Move.SIDE -> R.string.train_m_side
    Move.SIDE_LEG -> R.string.train_m_side_leg
    Move.GYM_ROW_HIGH -> R.string.train_m_gym_row_high
    Move.GYM_ROW -> R.string.train_m_gym_row
    Move.GYM_PUSH -> R.string.train_m_gym_push
    Move.GYM_SPLIT -> R.string.train_m_gym_split
    Move.GYM_SPLIT_DB -> R.string.train_m_gym_split_db
    Move.GYM_ONE_ROW -> R.string.train_m_gym_one_row
    Move.GYM_HINGE -> R.string.train_m_gym_hinge
}

internal fun moveTip(m: Move): Int = when (m) {
    Move.WARM_MARCH -> R.string.train_t_warm_march
    Move.WARM_ARMS -> R.string.train_t_warm_arms
    Move.WARM_SQUAT -> R.string.train_t_warm_squat
    Move.WARM_LUNGE -> R.string.train_t_warm_lunge
    Move.SQUAT -> R.string.train_t_squat
    Move.SQUAT_ONE -> R.string.train_t_squat_one
    Move.PUSH_KNEES -> R.string.train_t_push_knees
    Move.PUSH -> R.string.train_t_push
    Move.PUSH_FEET -> R.string.train_t_push_feet
    Move.BRIDGE -> R.string.train_t_bridge
    Move.BRIDGE_FAR -> R.string.train_t_bridge_far
    Move.BRIDGE_ONE -> R.string.train_t_bridge_one
    Move.BRIDGE_ONE_FAR -> R.string.train_t_bridge_one_far
    Move.ROW -> R.string.train_t_row
    Move.ROW_FAR -> R.string.train_t_row_far
    Move.CALF -> R.string.train_t_calf
    Move.CALF_ONE -> R.string.train_t_calf_one
    Move.CALF_STEP -> R.string.train_t_calf_step
    Move.PLANK_KNEES -> R.string.train_t_plank_knees
    Move.PLANK -> R.string.train_t_plank
    Move.PLANK_LEG -> R.string.train_t_plank_leg
    Move.SPLIT -> R.string.train_t_split
    Move.SPLIT_CHAIR -> R.string.train_t_split_chair
    Move.PIKE -> R.string.train_t_pike
    Move.PIKE_FEET -> R.string.train_t_pike_feet
    Move.SNOW -> R.string.train_t_snow
    Move.SNOW_BOTTLES -> R.string.train_t_snow_bottles
    Move.CALF_BENT -> R.string.train_t_calf_bent
    Move.CALF_BENT_ONE -> R.string.train_t_calf_bent_one
    Move.SIDE_KNEES -> R.string.train_t_side_knees
    Move.SIDE -> R.string.train_t_side
    Move.SIDE_LEG -> R.string.train_t_side_leg
    Move.GYM_ROW_HIGH -> R.string.train_t_gym_row_high
    Move.GYM_ROW -> R.string.train_t_gym_row
    Move.GYM_PUSH -> R.string.train_t_gym_push
    Move.GYM_SPLIT -> R.string.train_t_gym_split
    Move.GYM_SPLIT_DB -> R.string.train_t_gym_split_db
    Move.GYM_ONE_ROW -> R.string.train_t_gym_one_row
    Move.GYM_HINGE -> R.string.train_t_gym_hinge
}

/** The texts of a run, on the screen and spoken, in the language of [r]. */
internal class RunWords(private val r: Resources) {
    fun name(kind: RunKind): String = r.getString(kindName(kind))
    fun name(step: RunStep): String = r.getString(stepName(step.kind))

    /** How long or how far a part is, short: for the screen. */
    fun length(step: RunStep): String = step.metres?.let { if (it < 1000) r.getString(R.string.run_m, "$it") else r.getString(R.string.run_km, kmText(it / 1000.0)) }
        ?: step.seconds!!.let { if (it % 60 == 0) r.getString(R.string.run_min, "${it / 60}") else clockText(it) }

    /** How long a whole run is. */
    fun length(s: RunSession): String = when {
        !s.runs -> r.getString(R.string.run_min, "${s.strength}")
        s.km > 0 -> r.getString(if (s.kmIsGuess) R.string.run_km_about else R.string.run_km, kmText(s.km))
        else -> r.getString(R.string.run_min_running, "${s.runSeconds / 60}")
    }

    /** What to do, part after part; repetitions are put together. */
    fun parts(s: RunSession): String {
        val out = mutableListOf<String>()
        val steps = s.steps
        steps.forEachIndexed { i, step ->
            fun one(x: RunStep) = "${length(x)} ${name(x)}"
            when {
                step.rep == 0 -> out += one(step)
                // The first of a set stands for all of it.
                step.rep == 1 && steps.getOrNull(i - 1)?.rep != 1 ->
                    out += r.getString(R.string.run_times, "${step.reps}", steps.drop(i).takeWhile { it.rep == 1 }.joinToString(" + ", transform = ::one))
            }
        }
        if (s.strides > 0) out += r.getString(R.string.run_strides, "${s.strides}")
        return out.joinToString(" · ")
    }

    fun spoken(cue: RunCue): String = when (cue) {
        is RunCue.Part -> listOfNotNull(
            cue.step.takeIf { it.rep > 0 && it.kind != StepKind.REST && it.kind != StepKind.EASY }?.let { r.getString(R.string.run_say_rep, "${it.rep}", "${it.reps}") },
            r.getString(R.string.run_say_part, name(cue.step), spokenLength(cue.step)),
            cue.pace?.takeIf { cue.step.kind.running }?.let { r.getString(R.string.run_say_between, spokenPace(it.fast), spokenPace(it.slow)) },
        ).joinToString(". ")
        is RunCue.Kilometre -> r.getQuantityString(R.plurals.run_say_km, cue.number, "${cue.number}") + ". " + r.getString(R.string.run_say_pace, spokenPace(cue.pace))
        RunCue.TooFast -> r.getString(R.string.run_say_too_fast)
        RunCue.OneMinute -> r.getString(R.string.run_say_one_minute)
        RunCue.Halfway -> r.getString(R.string.run_say_half)
        RunCue.Strides -> r.getString(R.string.run_say_strides)
        RunCue.StrideGo -> r.getString(R.string.run_say_go)
        RunCue.StrideStop -> r.getString(R.string.run_say_ease)
        RunCue.Target -> r.getString(R.string.run_say_target)
        RunCue.Finished -> r.getString(R.string.run_say_finished)
        RunCue.Paused -> r.getString(R.string.run_say_paused)
        RunCue.Resumed -> r.getString(R.string.run_say_resumed)
    }

    /** Null: a beep says it all. */
    fun spoken(w: LiveWorkout, cue: TrainCue): String? = when (cue) {
        TrainCue.Tick -> null
        TrainCue.Finished -> r.getString(R.string.train_say_finished)
        is TrainCue.Begin -> cue.step.let { s ->
            val name = r.getString(moveName(s.move))
            when (s.phase) {
                Phase.WARM -> "$name. ${both(s.seconds!!)}"
                Phase.REST -> r.getString(R.string.train_say_rest, both(s.seconds!!), name)
                Phase.READY -> if (s.side == 2) r.getString(R.string.train_say_other_side) else r.getString(R.string.train_say_ready, name, both(w.place(s.slot!!).target))
                Phase.WORK -> if (s.seconds != null) r.getString(R.string.run_say_go) else {
                    val p = w.place(s.slot!!)
                    val rung = s.slot!!.rung(p)
                    listOfNotNull(
                        name, if (rung.slow) r.getString(R.string.train_slowly) else null,
                        r.getQuantityString(if (rung.sides) R.plurals.train_say_times_side else R.plurals.train_say_times, p.target, "${p.target}"),
                    ).joinToString(". ")
                }
            }
        }
    }

    private fun minutes(n: Int) = r.getQuantityString(R.plurals.run_say_minutes, n, "$n")
    private fun seconds(n: Int) = r.getQuantityString(R.plurals.run_say_seconds, n, "$n")
    private fun both(seconds: Int): String = listOfNotNull(
        (seconds / 60).takeIf { it > 0 }?.let(::minutes), (seconds % 60).takeIf { it > 0 }?.let(::seconds),
    ).joinToString(r.getString(R.string.run_say_and))

    private fun spokenPace(seconds: Int) = both(seconds)

    private fun spokenLength(step: RunStep): String = step.seconds?.let(::both) ?: step.metres!!.let { m ->
        when {
            m < 1000 -> r.getString(R.string.run_say_metres, "$m")
            m % 1000 == 0 -> r.getQuantityString(R.plurals.run_say_km, m / 1000, "${m / 1000}")
            else -> r.getString(R.string.run_say_km_part, kmText(m / 1000.0))
        }
    }
}
