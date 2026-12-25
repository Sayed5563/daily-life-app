package app.dailylife.wake

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import app.dailylife.R
import app.dailylife.core.wake.WakeVibration
import app.dailylife.limit.AlarmPlayer
import app.dailylife.limit.AlarmSound
import java.io.File

/** What [WakeSound] plays. As it stands: the plain alarm, loud at once, until it is stopped. */
class WakePart(
    /** The user's own sound; when it is missing or will not play, [builtIn] takes its place, and then the app's own alarm sound. */
    val own: File? = null,
    val builtIn: Int = R.raw.wake_tone,
    /** Of the alarm volume, in percent. */
    val volume: Int = 100,
    val fadeSeconds: Int = 0,
    val vibration: WakeVibration = WakeVibration.NORMAL,
    /** The alarm itself: when nothing else plays, the phone's tone generator does. */
    val alarm: Boolean = true,
    /** Played once instead of looped; then this is called. */
    val onEnd: (() -> Unit)? = null,
)

/**
 * An alarm's sound and vibration, until [stop]. The sounds are inside the app or in storage it can read before the first
 * unlock. If one will not play, or stops playing, the next takes over: the alarm is never silent.
 */
class WakeSound(private val context: Context, private val part: WakePart = WakePart()) : AlarmPlayer {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(AlarmSound.ATTRIBUTES).build()
    private val sources = ArrayDeque<(MediaPlayer) -> Unit>()
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var startedAt = 0L
    private var running = false

    /** Which of the sounds plays now, for tests: 0 is the first choice. */
    internal var fallbacks = 0
        private set

    override fun start() {
        if (running) return
        running = true
        startedAt = SystemClock.elapsedRealtime()
        if (part.alarm && part.own == null) WakeLog.add(context, "Sound: the built-in one")
        part.own?.let { file -> sources += { it.setDataSource(file.path) } }
        for (raw in setOf(part.builtIn, if (part.alarm) R.raw.wake_tone else part.builtIn)) {
            sources += { p -> context.resources.openRawResourceFd(raw).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) } }
        }
        attempt("volume") { AlarmVolume.raise(audio, this) }
        // Pauses music and videos. The alarm rings whatever the answer is.
        attempt("focus") { audio.requestAudioFocus(focus) }
        attempt("vibration") { vibrate() }
        play()
        handler.postDelayed(::check, CHECK_MS)
        if (part.fadeSeconds > 0) handler.postDelayed(::louder, FADE_MS)
    }

    override fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        attempt("vibration") { if (part.vibration != WakeVibration.OFF) vibrator()?.cancel() }
        dropPlayer()
        attempt("tone") { tone?.stopTone(); tone?.release() }
        tone = null
        attempt("focus") { audio.abandonAudioFocusRequest(focus) }
        attempt("volume") { AlarmVolume.release(audio, this) }
    }

    /** Plays the next sound that works, and the tone generator when none does. */
    private fun play() {
        while (running) {
            val source = sources.removeFirstOrNull() ?: return playTone()
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(AlarmSound.ATTRIBUTES)
                p.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                source(p)
                p.isLooping = part.onEnd == null
                p.setOnErrorListener { _, _, _ -> if (player === p) next(); true }
                if (part.onEnd != null) p.setOnCompletionListener { if (player === p) end() }
                p.prepare()
                level().let { p.setVolume(it, it) }
                p.start()
                player = p
                WakeLog.add(context, "SOUND STARTED${if (part.alarm) "" else " (gentle or after Stop)"}, choice ${fallbacks + 1}, alarm volume ${audio.getStreamVolume(STREAM)} of ${audio.getStreamMaxVolume(STREAM)}")
                return
            } catch (e: Exception) {
                WakeLog.add(context, "A sound cannot play, trying the next", e)
                runCatching { p.release() }
                fallbacks++
            }
        }
    }

    private fun next() {
        dropPlayer()
        fallbacks++
        play()
    }

    private fun playTone() {
        if (!part.alarm) return end()
        if (tone != null) return
        WakeLog.add(context, "Ringing with the phone's own tone")
        attempt("tone") { tone = ToneGenerator(STREAM, ToneGenerator.MAX_VOLUME).also { it.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK) } }
    }

    private fun end() {
        if (running) part.onEnd?.invoke()
    }

    /** Still sounding? Quieter while someone is on the phone, full again as soon as they hang up. */
    private fun check() {
        if (!running) return
        val p = player
        if (p != null) {
            when {
                runCatching { p.isPlaying }.getOrDefault(false) -> applyLevel(p)
                part.onEnd != null -> end()
                else -> next()
            }
        }
        if (running) handler.postDelayed(::check, CHECK_MS)
    }

    private fun louder() {
        if (!running) return
        player?.let(::applyLevel)
        if (faded() < 1f) handler.postDelayed(::louder, FADE_MS)
    }

    private fun applyLevel(p: MediaPlayer) = attempt("volume") { level().let { p.setVolume(it, it) } }

    private fun faded(): Float =
        if (part.fadeSeconds <= 0) 1f else ((SystemClock.elapsedRealtime() - startedAt) / (part.fadeSeconds * 1000f)).coerceIn(0f, 1f)

    /** Never quite silent, not even at the first moment of a slow start. */
    internal fun level(): Float {
        val call = if (audio.mode == AudioManager.MODE_NORMAL) 1f else IN_CALL
        return part.volume / 100f * faded().coerceAtLeast(FADE_FROM) * call
    }

    private fun dropPlayer() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.release() }
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    private fun vibrate() {
        val pattern = when (part.vibration) {
            WakeVibration.OFF -> return
            WakeVibration.SHORT -> longArrayOf(0, 250, 1750)
            WakeVibration.NORMAL -> longArrayOf(0, 600, 400, 600, 400, 600, 1200)
            WakeVibration.STRONG -> longArrayOf(0, 1000, 200, 1000, 200, 1000, 400)
        }
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator()?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator()?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    /** Each part on its own: one that fails must not take the rest of the alarm with it. */
    private inline fun attempt(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "Alarm $what failed", e)
        }
    }

    private companion object {
        const val TAG = "WakeSound"
        const val STREAM = AudioManager.STREAM_ALARM
        const val IN_CALL = 0.2f
        const val CHECK_MS = 2_000L
        const val FADE_MS = 500L
        const val FADE_FROM = 0.05f
    }
}

/**
 * An alarm volume turned right down would be a silent alarm: it is raised while anything of the alarm clock plays, and put
 * back when the last of it stops. Shared, so a gentle sound that ends late cannot turn the alarm after it down.
 */
internal object AlarmVolume {
    private const val LOUD = 0.8f
    private const val STREAM = AudioManager.STREAM_ALARM
    private val holders = mutableSetOf<Any>()
    private var before: Int? = null
    private var set = 0

    @Synchronized
    fun raise(audio: AudioManager, holder: Any) {
        holders += holder
        val now = audio.getStreamVolume(STREAM)
        val wanted = (audio.getStreamMaxVolume(STREAM) * LOUD).toInt()
        if (now >= wanted) return
        audio.setStreamVolume(STREAM, wanted, 0)
        if (before == null) before = now
        set = wanted
    }

    @Synchronized
    fun release(audio: AudioManager, holder: Any) {
        if (!holders.remove(holder) || holders.isNotEmpty()) return
        val back = before ?: return
        before = null
        // Unless it was changed by hand meanwhile.
        if (audio.getStreamVolume(STREAM) == set) audio.setStreamVolume(STREAM, back, 0)
    }
}
