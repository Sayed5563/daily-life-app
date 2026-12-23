package app.dailylife.adhan

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dailylife.R
import app.dailylife.alarm.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plays the adhan once, with a notification that has a Stop button. A call, another sound taking over, or turning the
 * phone to silent also stops it. If it cannot play, the ordinary "time for prayer" notification is posted instead.
 */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var ringer: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    private val audio get() = getSystemService(AudioManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            end()
            return START_NOT_STICKY
        }
        release()
        try {
            val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            ServiceCompat.startForeground(this, ID, notification(intent), type)
            play(isTest = !intent.hasExtra(EXTRA_FALLBACK_ID))
            playingState.value = true
        } catch (e: Exception) {
            Log.w(TAG, "The adhan could not play", e)
            fallBack(intent)
            end()
        }
        return START_NOT_STICKY
    }

    private fun play(isTest: Boolean) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ if (it < 0 && it != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) end() }, handler)
            .build()
        focus = request
        check(audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_FAILED) { "Another sound is in use" }
        player = MediaPlayer().apply {
            setAudioAttributes(attributes)
            setWakeMode(this@AdhanService, PowerManager.PARTIAL_WAKE_LOCK)
            setDataSource(AdhanFile(this@AdhanService).file.path)
            setOnCompletionListener { end() }
            setOnErrorListener { _, _, _ -> end(); true }
            prepare()
            start()
        }
        // The user asked to hear a test, so the silent switch does not matter then.
        if (!isTest) {
            val onRinger = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) end()
                }
            }
            ringer = onRinger
            ContextCompat.registerReceiver(
                this, onRinger, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        // A whole lecture picked by mistake must not play for an hour.
        handler.postDelayed({ end() }, MAX_MS)
    }

    private fun notification(intent: Intent): Notification {
        val stop = PendingIntent.getService(
            this, ID, Intent(this, AdhanService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(intent.getStringExtra(EXTRA_TITLE))
            .setContentText(intent.getStringExtra(EXTRA_TEXT))
            .setContentIntent(Notifications.openApp(this, ID))
            .setDeleteIntent(stop)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, intent.getStringExtra(EXTRA_STOP), stop)
            .build()
    }

    private fun fallBack(intent: Intent) {
        val id = intent.getIntExtra(EXTRA_FALLBACK_ID, -1)
        if (id < 0) return
        Notifications.prayerStart(this, id, intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getStringExtra(EXTRA_FALLBACK).orEmpty())
    }

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        ringer?.let { runCatching { unregisterReceiver(it) } }
        ringer = null
        player?.let { p ->
            runCatching { p.stop() }
            p.release()
        }
        player = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
        playingState.value = false
    }

    private fun end() {
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AdhanService"
        const val ID = 410
        const val ACTION_STOP = "app.dailylife.ADHAN_STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_STOP = "stop"
        private const val EXTRA_FALLBACK = "fallback"
        private const val EXTRA_FALLBACK_ID = "fallback_id"
        private const val MAX_MS = 10 * 60_000L

        private val playingState = MutableStateFlow(false)
        val playing: StateFlow<Boolean> = playingState.asStateFlow()

        /** Never on silent or vibrate, during a call, or when its Stop button could not be shown. */
        fun mayPlay(context: Context): Boolean {
            val audio = context.getSystemService(AudioManager::class.java) ?: return false
            return audio.ringerMode == AudioManager.RINGER_MODE_NORMAL && audio.mode == AudioManager.MODE_NORMAL &&
                NotificationManagerCompat.from(context).areNotificationsEnabled() && AdhanFile(context).file.exists()
        }

        /** The adhan for a prayer. [texts] is in the app's language. False when the phone does not let it start now. */
        fun start(context: Context, texts: Context, title: String, fallbackId: Int): Boolean =
            launch(context, intent(context, texts, title).putExtra(EXTRA_FALLBACK, texts.getString(R.string.prayer_start_text)).putExtra(EXTRA_FALLBACK_ID, fallbackId))

        /** The Listen button in settings. */
        fun test(context: Context) {
            launch(context, intent(context, context, context.getString(R.string.adhan_title)))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AdhanService::class.java))
        }

        private fun intent(context: Context, texts: Context, title: String) = Intent(context, AdhanService::class.java)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_TEXT, texts.getString(R.string.adhan_playing))
            .putExtra(EXTRA_STOP, texts.getString(R.string.adhan_stop))

        private fun launch(context: Context, intent: Intent): Boolean = try {
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Not allowed to start the adhan now", e)
            false
        }
    }
}
