package app.dailylife.wake

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dailylife.DailyLifeApp
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeVibration
import app.dailylife.limit.AlarmPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The gentle sound before an alarm, and the sound after Stop. Kept apart from [WakeService]: whatever goes wrong here,
 * the alarm itself knows nothing of it.
 */
class WakeSoftService : Service() {
    enum class Kind { BEFORE, AFTER }

    private val handler = Handler(Looper.getMainLooper())
    private var sound: AlarmPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as DailyLifeApp).container
        val wake = container.wake
        val alarm = wake.alarms.value.firstOrNull { it.id == intent?.getIntExtra(WakeReceiver.EXTRA_ID, 0) }
        val kind = if (intent?.action == Kind.BEFORE.name) Kind.BEFORE else Kind.AFTER
        try {
            val type = when {
                Build.VERSION.SDK_INT >= 34 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
                Build.VERSION.SDK_INT >= 29 -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                else -> 0
            }
            ServiceCompat.startForeground(this, Notifications.ID_WAKE_SOFT, Notifications.wakeSoft(wake.texts(), kind, alarm), type)
        } catch (e: Exception) {
            Log.e(TAG, "Not allowed to play now", e)
            stopSelf()
            return START_NOT_STICKY
        }
        sound?.stop()
        if (alarm == null || wake.isRinging) {
            stopSelf()
            return START_NOT_STICKY
        }
        val part = when (kind) {
            Kind.BEFORE -> WakePart(
                container.wakeSounds.file(alarm.extras.preSound), WakeTone.of(alarm.extras.preSound)?.raw ?: R.raw.wake_gentle,
                volume = alarm.extras.preVolume, fadeSeconds = 10, vibration = WakeVibration.OFF, alarm = false,
            )
            Kind.AFTER -> after(container.wakeSounds, alarm.extras, ::stopSelf)
        }
        playing.value = kind
        must = kind == Kind.AFTER && alarm.extras.afterMust
        sound = playerFactory(this, part).also { it.start() }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(::stopSelf, if (kind == Kind.BEFORE) BEFORE_MS else if (must) MUST_MS else AFTER_MS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sound?.stop()
        sound = null
        playing.value = null
        must = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WakeSoftService"
        const val BEFORE_MS = 2 * 60_000L
        const val AFTER_MS = 5 * 60_000L
        /** One that has to play to its end is not cut short; this is only for a file that never ends. */
        const val MUST_MS = 60 * 60_000L

        /** The sound after Stop, once. */
        fun after(sounds: WakeSounds, e: WakeExtras, onEnd: () -> Unit) = WakePart(
            sounds.file(e.after?.takeIf { it != WakeExtras.BUILT_IN }), WakeTone.of(e.after)?.raw ?: R.raw.wake_after, e.afterVolume ?: e.volume,
            vibration = WakeVibration.OFF, alarm = false, onEnd = onEnd,
        )

        /** Tests replace this with a fake player. */
        internal var playerFactory: (Context, WakePart) -> AlarmPlayer = ::WakeSound
        private val playing = MutableStateFlow<Kind?>(null)

        /** What is playing now, or null. */
        val now: StateFlow<Kind?> = playing.asStateFlow()

        fun start(context: Context, kind: Kind, id: Int) {
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, WakeSoftService::class.java).setAction(kind.name).putExtra(WakeReceiver.EXTRA_ID, id),
                )
            } catch (e: Exception) {
                Log.e(TAG, "The phone does not let it start now", e)
            }
        }

        /** The sound after Stop that has to play to its end. */
        @Volatile
        var must = false
            private set

        /** The user wants it quiet. */
        fun hush(context: Context) {
            if (!must) stop(context)
        }

        /** Only when it is there: stopping one that is still starting would crash the app. That one sees for itself. */
        fun stop(context: Context) {
            if (playing.value != null) context.stopService(Intent(context, WakeSoftService::class.java))
        }
    }
}
