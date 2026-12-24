package app.dailylife.run

import android.content.res.Resources
import app.dailylife.R
import app.dailylife.core.run.PaceRange
import app.dailylife.core.run.RunCue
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
