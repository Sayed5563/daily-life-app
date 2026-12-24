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
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import app.dailylife.R
import app.dailylife.limit.AlarmPlayer
import app.dailylife.limit.AlarmSound

/**
 * The alarm's own sound and vibration, looped until [stop]. The sound is inside the app, so it can be read before the
 * first unlock. If it will not play, or stops playing, the phone's tone generator takes over: never silent.
 */
class WakeSound(private val context: Context) : AlarmPlayer {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(AlarmSound.ATTRIBUTES).build()
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var volumeBefore: Int? = null
    private var volumeSet = 0
    private var running = false

    override fun start() {
        if (running) return
        running = true
        attempt("volume") { raiseVolume() }
        // Pauses music and videos. The alarm rings whatever the answer is.
        attempt("focus") { audio.requestAudioFocus(focus) }
        attempt("vibration") { vibrate() }
        play()
        handler.postDelayed(::check, CHECK_MS)
    }

    override fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        attempt("vibration") { vibrator()?.cancel() }
        dropPlayer()
        attempt("tone") { tone?.stopTone(); tone?.release() }
        tone = null
        attempt("focus") { audio.abandonAudioFocusRequest(focus) }
        // Put back what was there, unless the volume was changed by hand meanwhile.
        attempt("volume") {
            volumeBefore?.let { if (audio.getStreamVolume(STREAM) == volumeSet) audio.setStreamVolume(STREAM, it, 0) }
        }
        volumeBefore = null
    }

    private fun play() {
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AlarmSound.ATTRIBUTES)
                setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                context.resources.openRawResourceFd(R.raw.wake_tone).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                setOnErrorListener { _, _, _ -> playTone(); true }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "The alarm sound cannot play", e)
            playTone()
        }
    }

    private fun playTone() {
        dropPlayer()
        if (tone != null || !running) return
        attempt("tone") { tone = ToneGenerator(STREAM, ToneGenerator.MAX_VOLUME).also { it.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK) } }
    }

    /** Still sounding? Quieter while someone is on the phone, full again as soon as they hang up. */
    private fun check() {
        if (!running) return
        val p = player
        if (p != null) {
            val playing = runCatching { p.isPlaying }.getOrDefault(false)
            val volume = if (audio.mode == AudioManager.MODE_NORMAL) 1f else IN_CALL
            if (playing) attempt("volume") { p.setVolume(volume, volume) } else playTone()
        }
        handler.postDelayed(::check, CHECK_MS)
    }

    private fun dropPlayer() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.release() }
    }

    /** An alarm volume turned right down would be a silent alarm. */
    private fun raiseVolume() {
        val now = audio.getStreamVolume(STREAM)
        val wanted = (audio.getStreamMaxVolume(STREAM) * LOUD).toInt()
        if (now >= wanted) return
        audio.setStreamVolume(STREAM, wanted, 0)
        volumeBefore = now
        volumeSet = wanted
    }

    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    private fun vibrate() {
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 400, 600, 1200), 0)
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
        const val LOUD = 0.8f
        const val IN_CALL = 0.2f
        const val CHECK_MS = 2_000L
    }
}
