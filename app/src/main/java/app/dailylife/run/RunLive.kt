package app.dailylife.run

import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import app.dailylife.core.run.GpsState
import app.dailylife.core.run.LiveRun
import app.dailylife.core.run.PaceRange
import app.dailylife.core.run.RunCue
import app.dailylife.core.run.RunSession
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** [ended]: the run is over, but not yet saved or thrown away by the user. */
data class ActiveRun(val run: LiveRun, val ended: Boolean)

/**
 * The one run that is going on. It is written to a file every few seconds and at every change, so it is still there when the
 * app was closed, crashed or the phone went off. Used on the main thread; [RunService] moves it forward.
 */
class RunLive(file: File, private val now: () -> Long = SystemClock::elapsedRealtime, private val wall: () -> Long = System::currentTimeMillis) {
    private val store = AtomicFile(file)
    private val writer = Executors.newSingleThreadExecutor()
    private var savedAt = 0L
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ActiveRun?> = _state

    /** Whoever speaks. */
    var onCues: ((List<RunCue>) -> Unit)? = null

    fun start(session: RunSession, paces: List<PaceRange?>) {
        if (_state.value != null) return
        val at = now()
        set(ActiveRun(LiveRun(UUID.randomUUID().toString(), session, paces, wall(), at), false), true)
    }

    fun tick() = act(false) { it.tick(now()) }
    fun fix(lat: Double, lon: Double, accuracy: Float, at: Long) = act(false) { it.fix(lat, lon, accuracy, now(), at) }
    fun gps(state: GpsState) = act(false) { it.copy(gps = state) to emptyList() }
    fun pause() = act { it.pause(now()) }
    fun resume() = act { it.resume(now()) }
    fun nextStep() = act { it.nextStep(now()) }

    /** The user ends it. */
    fun end() {
        val active = _state.value ?: return
        val (run, _) = active.run.tick(now())
        set(ActiveRun(run.copy(paused = true, point = null), true), true)
    }

    /** Ended by mistake: it goes on, without the time in between. */
    fun goOn() {
        val active = _state.value?.takeIf { it.ended && !it.run.stopped } ?: return
        set(ActiveRun(active.run.resume(now()).first, false), true)
    }

    /** After it was saved or thrown away. */
    fun clear() {
        _state.value = null
        writer.execute { store.delete() }
    }

    private fun act(important: Boolean = true, change: (LiveRun) -> Pair<LiveRun, List<RunCue>>) {
        val active = _state.value?.takeIf { !it.ended } ?: return
        val (run, cues) = change(active.run)
        set(ActiveRun(run, run.stopped), important || cues.isNotEmpty())
        if (cues.isNotEmpty()) onCues?.invoke(cues)
    }

    private fun set(new: ActiveRun, important: Boolean) {
        _state.value = new
        val at = now()
        if (!important && at - savedAt < SAVE_MS) return
        savedAt = at
        val text = RunJson.encodeToString(LiveDto.serializer(), new.run.toDto(wall(), new.ended))
        writer.execute {
            var out: java.io.FileOutputStream? = null
            try {
                out = store.startWrite()
                out.write(text.toByteArray())
                store.finishWrite(out)
            } catch (e: Exception) {
                Log.e("RunLive", "The run could not be written", e)
                store.failWrite(out)
            }
        }
    }

    private fun read(): ActiveRun? {
        val dto = try {
            if (!store.baseFile.exists()) return null
            RunJson.decodeFromString(LiveDto.serializer(), store.readFully().decodeToString())
        } catch (e: Exception) {
            Log.e("RunLive", "The run that was going on could not be read", e)
            return null
        }
        val at = now()
        val gone = wall() - dto.savedAt
        // Closed for a moment: the run went on. For longer nobody knows, so it waits at the last moment that is known.
        return if (gone in 0..SHORT_MS && !dto.paused && !dto.ended) ActiveRun(dto.toRun(at - gone), false)
        else ActiveRun(dto.toRun(at).copy(paused = true, point = null), dto.ended)
    }

    /** Everything is written. For tests. */
    internal fun flush() { writer.submit {}.get(1, TimeUnit.MINUTES) }

    companion object {
        const val FILE = "run-going-on.json"
        private const val SAVE_MS = 5_000L
        private const val SHORT_MS = 10 * 60_000L
    }
}
