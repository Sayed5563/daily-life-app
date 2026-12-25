package app.dailylife.ui.motion

import android.app.Activity
import android.os.Handler
import android.os.Looper
import androidx.metrics.performance.JankStats

/**
 * Watches frames. When the app runs below about 30 fps ([SLOW_FRAME_NANOS] per frame) for about 3 s in a row,
 * [onSlow] is called once. Pure, so it can be tested without a window.
 */
class SlowFrameDetector(private val onSlow: () -> Unit) {
    private var slowSince = NONE
    private var fired = false
    private var lastStart = NONE

    fun onFrame(startNanos: Long, durationNanos: Long) {
        if (fired) return
        // A pause with no frames at all (the screen was still) breaks the run: only continuous slowness counts.
        val gap = if (lastStart == NONE) 0L else startNanos - lastStart
        lastStart = startNanos
        if (gap > MAX_GAP_NANOS || durationNanos < SLOW_FRAME_NANOS) {
            slowSince = NONE
            if (durationNanos < SLOW_FRAME_NANOS) return
        }
        if (slowSince == NONE) slowSince = startNanos
        if (startNanos - slowSince >= SLOW_FOR_NANOS) {
            fired = true
            onSlow()
        }
    }

    companion object {
        const val SLOW_FRAME_NANOS = 33_300_000L
        const val MAX_GAP_NANOS = 250_000_000L
        const val SLOW_FOR_NANOS = 3_000_000_000L
        private const val NONE = Long.MIN_VALUE
    }
}

/**
 * Attaches JankStats to an activity's window and switches [LiteMode] on when the phone is too slow. Reduce-motion is read
 * by [rememberMotionPrefs]; the lite flag is not saved, so it resets on the next app start.
 */
object MotionWatcher {
    fun attach(activity: Activity): JankStats? = try {
        val main = Handler(Looper.getMainLooper())
        val detector = SlowFrameDetector { main.post { LiteMode.on = true } }
        JankStats.createAndTrack(activity.window) { frame ->
            detector.onFrame(frame.frameStartNanos, frame.frameDurationUiNanos)
            Smooth.log.frame(frame.frameStartNanos, frame.frameDurationUiNanos, frame.isJank)
        }.also { it.isTrackingEnabled = true }
    } catch (e: Exception) {
        null // no frame data on this device: keep every effect on
    }
}
