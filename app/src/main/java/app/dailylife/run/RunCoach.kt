package app.dailylife.run

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import app.dailylife.core.run.RunCue
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.TrainCue
import app.dailylife.core.settings.Lang
import app.dailylife.ui.inLanguage
import app.dailylife.ui.locale

/**
 * Beeps, vibrates and speaks during a run, also with the screen off. Music gets quieter while it speaks. It is silent while an
 * alarm rings ([ringing]) and does not speak during a phone call. Nothing here may ever stop a run: every failure is swallowed.
 */
internal class RunCoach(context: Context, private val lang: Lang, private val ringing: () -> Boolean) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = app.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    private var words = RunWords(app.inLanguage(lang).resources)
    private var tone: ToneGenerator? = null
    private var voice: TextToSpeech? = null
    private var ready = false
    private val waiting = mutableListOf<Pair<Long, String>>()
    private var speaking = 0
    private var number = 0
    private var closed = false

    /** The choices of the user; they can change during the run. */
    var choices = RunChoices()
        set(value) {
            field = value
            if (ready) attempt("voice") { voice?.setSpeechRate(value.voiceRate / 100f) }
        }

    init {
        attempt("voice") { voice = TextToSpeech(app) { status -> main.post { opened(status) } } }
        attempt("tone") { tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90) }
    }

    private fun opened(status: Int) = attempt("voice") {
        val v = voice
        if (closed || v == null || status != TextToSpeech.SUCCESS) return@attempt
        if (v.setLanguage(lang.locale) < TextToSpeech.LANG_AVAILABLE) {
            // No Arabic voice on this phone: English words with an English voice are better than silence.
            words = RunWords(app.inLanguage(Lang.EN).resources)
            waiting.clear()
            if (v.setLanguage(Lang.EN.locale) < TextToSpeech.LANG_AVAILABLE) return@attempt
        }
        v.setAudioAttributes(attributes)
        // Said every time: without it the phone's own choice counts, which can be much faster.
        v.setSpeechRate(choices.voiceRate / 100f)
        v.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) { main.post(::spoken) }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { main.post(::spoken) }
            override fun onError(id: String?, code: Int) { main.post(::spoken) }
            override fun onStop(id: String?, interrupted: Boolean) { main.post(::spoken) }
        })
        ready = true
        val now = SystemClock.elapsedRealtime()
        waiting.filter { now - it.first < LATE_MS }.forEach { speak(it.second) }
        waiting.clear()
    }

    fun tell(cues: List<RunCue>) {
        if (cues.isNotEmpty()) signal(cues.maxOf(::beeps)) { cues.map(::spoken) }
    }

    /** The same during a workout. A new exercise does not wait for the end of a sentence about the last one. */
    fun tell(w: LiveWorkout, cues: List<TrainCue>) = cues.forEach { cue ->
        if (cue != TrainCue.Tick) hush()
        signal(when (cue) { TrainCue.Tick -> 1; is TrainCue.Begin -> 2; TrainCue.Finished -> 3 }) { listOfNotNull(spoken(w, cue)) }
    }

    private fun signal(beeps: Int, texts: RunWords.() -> List<String>) {
        if (closed || ringing()) return
        if (choices.vibrate) attempt("vibration") { buzz(beeps) }
        if (choices.sound) attempt("tone") { beep(beeps) }
        if (choices.voice && audio.mode == AudioManager.MODE_NORMAL) words.texts().forEach { text ->
            if (ready) speak(text) else waiting += SystemClock.elapsedRealtime() to text
        }
    }

    /** An alarm began to ring: everything stops at once. */
    fun hush() {
        waiting.clear()
        main.removeCallbacksAndMessages(BEEPS)
        if (speaking > 0) attempt("voice") { voice?.stop() }
    }

    fun close() {
        closed = true
        hush()
        attempt("voice") { voice?.shutdown() }
        attempt("tone") { tone?.release() }
        attempt("focus") { audio.abandonAudioFocusRequest(focus) }
    }

    private fun speak(text: String) = attempt("voice") {
        val v = voice ?: return@attempt
        if (speaking == 0) {
            audio.requestAudioFocus(focus)
            // After the beeps.
            if (choices.sound) v.playSilentUtterance(BEEP_EVERY * 3, TextToSpeech.QUEUE_ADD, null)
        } else {
            v.playSilentUtterance(BREATH_MS, TextToSpeech.QUEUE_ADD, null)
        }
        if (v.speak(text, TextToSpeech.QUEUE_ADD, null, "run${number++}") == TextToSpeech.SUCCESS) speaking++
        else if (speaking == 0) audio.abandonAudioFocusRequest(focus)
    }

    private fun spoken() {
        if (speaking > 0 && --speaking == 0) attempt("focus") { audio.abandonAudioFocusRequest(focus) }
    }

    private fun beeps(cue: RunCue) = when (cue) {
        RunCue.Target, RunCue.Finished -> 3
        is RunCue.Part, RunCue.StrideGo -> 2
        else -> 1
    }

    private fun beep(times: Int) = repeat(times) { i ->
        main.postAtTime({ if (!closed && !ringing()) attempt("tone") { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 180) } }, BEEPS, SystemClock.uptimeMillis() + i * BEEP_EVERY)
    }

    private fun buzz(times: Int) {
        val pattern = when (times) {
            3 -> longArrayOf(0, 500, 200, 500)
            2 -> longArrayOf(0, 300, 150, 300)
            else -> longArrayOf(0, 200)
        }
        val vibrator = if (Build.VERSION.SDK_INT >= 31) app.getSystemService(VibratorManager::class.java)?.defaultVibrator else app.getSystemService(Vibrator::class.java)
        val effect = VibrationEffect.createWaveform(pattern, -1)
        // Of the kind that a phone also lets through with its screen off.
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private inline fun attempt(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w("RunCoach", "The $what of the run failed", e)
        }
    }

    private companion object {
        val BEEPS = Any()
        const val LATE_MS = 10_000L
        const val BEEP_EVERY = 350L
        /** Between two sentences. */
        const val BREATH_MS = 400L
    }
}
