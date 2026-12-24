package app.dailylife.wake

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.Notifications
import app.dailylife.core.wake.WakeExtras
import app.dailylife.limit.AlarmPlayer

/** Rings, with a notification that opens the ringing screen, until the alarm is answered or [MAX_MS] have passed. */
class WakeService : Service() {
    private val wake get() = (application as DailyLifeApp).container.wake
    private val handler = Handler(Looper.getMainLooper())
    private var sound: AlarmPlayer? = null
    private var playing: WakeExtras? = null
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!wake.isRinging) {
            // Android closed the app while it rang and has started it again: arm what was cut off, which rings at once.
            if (intent != null) runCatching { show() }
            wake.sync()
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            show()
        } catch (e: Exception) {
            Log.e(TAG, "Not allowed to ring from a service", e)
            Notifications.wakeAlone(wake.texts(), wake.alarms.value.filter { it.ringing != null })
        }
        if (awake == null) {
            awake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dailylife:alarm")
                ?.also { it.acquire(MAX_MS + 60_000) }
        }
        val wanted = WakeExtras.together(wake.alarms.value.filter { it.ringing != null }.map { it.extras })
        // A second alarm joining in only changes the sound when it asks for more.
        if (sound == null || wanted != playing) {
            sound?.stop()
            sound = playerFactory(this, wanted).also { it.start() }
            playing = wanted
        }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ wake.giveUp() }, MAX_MS)
        return START_STICKY
    }

    private fun show() {
        val notification = Notifications.wakeRinging(wake.texts(), wake.alarms.value.filter { it.ringing != null })
        val types = when {
            Build.VERSION.SDK_INT >= 34 ->
                // The type Android keeps for alarm clocks; the other one is allowed too, but not right after a restart.
                listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            Build.VERSION.SDK_INT >= 29 -> listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else -> listOf(0)
        }
        startAs(notification, types)
    }

    private fun startAs(notification: Notification, types: List<Int>) {
        try {
            ServiceCompat.startForeground(this, Notifications.ID_WAKE, notification, types.first())
        } catch (e: Exception) {
            if (types.size == 1) throw e
            startAs(notification, types.drop(1))
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sound?.stop()
        sound = null
        awake?.let { if (it.isHeld) it.release() }
        awake = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WakeService"
        const val MAX_MS = 15 * 60_000L

        /** Tests replace this with a fake player. */
        internal var playerFactory: (Context, WakeExtras) -> AlarmPlayer = ::player

        internal fun player(context: Context, e: WakeExtras): AlarmPlayer {
            // Whatever is wrong with the user's own sound, the alarm rings.
            val own = runCatching { (context.applicationContext as DailyLifeApp).container.wakeSounds.file(e.sound) }.getOrNull()
            return WakeSound(context, WakePart(own, volume = e.volume, fadeSeconds = e.fadeSeconds, vibration = e.vibration))
        }

        fun start(context: Context, wake: WakeAlarms) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, WakeService::class.java))
            } catch (e: Exception) {
                // The phone will not let a service start now: the notification itself rings instead.
                Log.e(TAG, "The alarm service may not start", e)
                Notifications.wakeAlone(wake.texts(), wake.alarms.value.filter { it.ringing != null })
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeService::class.java))
            Notifications.cancel(context, Notifications.ID_WAKE)
            Notifications.cancel(context, Notifications.ID_WAKE_ALONE)
        }
    }
}
