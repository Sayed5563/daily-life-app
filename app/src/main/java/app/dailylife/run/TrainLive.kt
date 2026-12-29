package app.dailylife.run

import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.Phase
import app.dailylife.core.train.Place
import app.dailylife.core.train.Slot
import app.dailylife.core.train.TrainCue
import app.dailylife.core.train.Workout
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [ended]: it is over, but the user has not said yet how it was. */
data class ActiveWorkout(val workout: LiveWorkout, val ended: Boolean)

/**
 * The one workout that is going on. Each step is written to a file, so a closed app or an empty battery loses nothing; it then
 * waits until the user goes on. Used on the main thread; its page moves it forward.
 */
class TrainLive(file: File, private val now: () -> Long = SystemClock::elapsedRealtime, private val wall: () -> Long = System::currentTimeMillis) {
    private val store = AtomicFile(file)
    private val writer = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ActiveWorkout?> = _state

    /** Whoever speaks. */
    var onCues: ((LiveWorkout, List<TrainCue>) -> Unit)? = null

    fun start(workout: Workout, rounds: Int, places: Map<Slot, Place>, noRow: Boolean) {
        if (_state.value != null) return
        val at = wall()
        set(ActiveWorkout(LiveWorkout.start("$at", workout, rounds, places, noRow, at, now()), false))
    }

    fun tick() = act { it.tick(now()) }
    fun next() = act { it.next(now()) }
    fun skip() = act { it.skip(now()) }
    fun pause() = act { it.pause(now()) to emptyList() }
    fun resume() = act { w -> w.resume(now()).let { it to if (w.paused) it.now() else emptyList() } }
    fun change(harder: Boolean) = act { it.change(now(), harder) }
    fun row(noRow: Boolean) = act { it.row(now(), noRow) }
    /** What is on now, for a voice that has just come. */
    fun again() = _state.value?.takeIf { !it.ended && !it.workout.paused }?.let { onCues?.invoke(it.workout, it.workout.now()) }

    fun end() { _state.value?.let { set(ActiveWorkout(it.workout.pause(now()), true)) } }

    /** Ended by mistake. */
    fun goOn() { _state.value?.takeIf { it.ended && !it.workout.finished }?.let { set(ActiveWorkout(it.workout.resume(now()), false)) } }

    /** After it was saved or thrown away. */
    fun clear() {
        _state.value = null
        writer.execute { store.delete() }
    }

    private fun act(change: (LiveWorkout) -> Pair<LiveWorkout, List<TrainCue>>) {
        val active = _state.value?.takeIf { !it.ended } ?: return
        val (w, cues) = change(active.workout)
        set(ActiveWorkout(w, w.finished))
        if (cues.isNotEmpty()) onCues?.invoke(w, cues)
    }

    private fun set(new: ActiveWorkout) {
        val old = _state.value
        _state.value = new
        // The seconds of a step are not worth a write each.
        if (old != null && old.ended == new.ended && old.workout.run { step == new.workout.step && paused == new.workout.paused && places == new.workout.places && noRow == new.workout.noRow }) return
        val text = RunJson.encodeToString(WorkoutDto.serializer(), new.workout.toDto(new.ended))
        writer.execute {
            var out: java.io.FileOutputStream? = null
            try {
                out = store.startWrite()
                out.write(text.toByteArray())
                store.finishWrite(out)
            } catch (e: Exception) {
                Log.e("TrainLive", "The workout could not be written", e)
                store.failWrite(out)
            }
        }
    }

    private fun read(): ActiveWorkout? = try {
        if (!store.baseFile.exists()) null
        else RunJson.decodeFromString(WorkoutDto.serializer(), store.readFully().decodeToString()).let { d ->
            // The seconds of a held exercise begin again: nobody was holding it.
            val w = d.toWorkout(now()).let { if (it.current?.phase == Phase.WORK) it.copy(stepMs = 0) else it }
            ActiveWorkout(w, d.ended || w.finished)
        }
    } catch (e: Exception) {
        Log.e("TrainLive", "The workout that was going on could not be read", e)
        null
    }

    /** Everything is written. For tests. */
    internal fun flush() { writer.submit {}.get(1, TimeUnit.MINUTES) }

    companion object { const val FILE = "workout-going-on.json" }
}
