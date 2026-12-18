package app.dailylife.limit

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.util.Log

/** Something that can ring until stopped; tests swap in a fake. */
interface AlarmPlayer {
    fun start()
    fun stop()
}

/** Loops the default alarm ringtone on the alarm stream. Vibration comes from the notification channel, not here. */
class AlarmSound(private val context: Context) : AlarmPlayer {
    private var player: MediaPlayer? = null

    override fun start() {
        if (player != null) return
        try {
            val uri = alarmUri()
            if (uri != null) {
                player = MediaPlayer().apply {
                    setAudioAttributes(ATTRIBUTES)
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        } catch (e: Exception) {
            Log.e("AlarmSound", "Could not play the alarm sound", e)
            runCatching { player?.release() }
            player = null
        }
    }

    override fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    companion object {
        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        /** The default alarm ringtone, or the default notification sound if there is none. */
        fun alarmUri() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }
}
