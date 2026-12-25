package app.dailylife.run

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dailylife.DailyLifeApp
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.core.run.GpsState
import app.dailylife.core.settings.Lang
import app.dailylife.ui.inLanguage
import app.dailylife.ui.lang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps a run going with the screen off or another app open: position, clock, voice. It is started from the app while that is
 * on screen, so the position goes on afterwards without the "all the time" permission. If Android ends it, Android starts it
 * again and the run goes on from its file.
 */
class RunService : Service(), LocationListener {
    private val container get() = (application as DailyLifeApp).container
    private val live get() = container.live
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var coach: RunCoach? = null
    private var awake: PowerManager.WakeLock? = null
    private var located = false
    private var shown: String? = null
    private var shownAt = 0L
    private var closing = false
    private var begun = false
    private var words: Context? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> live.pause()
            ACTION_RESUME -> live.resume()
        }
        val active = live.state.value
        if (!foreground()) {
            // Android restarted it in the background and allows nothing: the run waits in its file for a tap.
            Notifications.post(this, Notifications.ID_RUN, notification(getString(R.string.run_tap_to_go_on)))
            handler.removeCallbacksAndMessages(null)
            stopSelf()
            return START_NOT_STICKY
        }
        if (active == null || active.ended) {
            close()
            return START_NOT_STICKY
        }
        if (!begun) begin()
        else if (closing) {
            // The last run ended by itself and its last words were still being spoken: this is the next one.
            closing = false
            handler.removeCallbacksAndMessages(null)
            handler.post(::tick)
        }
        locate()
        return START_STICKY
    }

    private fun begin() {
        begun = true
        awake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dailylife:run")?.apply {
            setReferenceCounted(false)
            acquire(12 * 3_600_000L)
        }
        // Until the settings are read, which takes a moment, the phone's language for this app decides.
        words = this
        scope.launch {
            val lang = runCatching { container.settings.settings.first().lang }.getOrDefault(resources.configuration.lang)
            words = inLanguage(lang)
            speakIn(lang)
        }
        handler.post(::tick)
    }

    private suspend fun speakIn(lang: Lang) {
        val c = RunCoach(this, lang) { container.wake.isRinging }
        coach = c
        c.choices = runCatching { container.runs.state.first().choices }.getOrDefault(RunChoices())
        live.onCues = c::tell
        // The first part was already counted from, but nobody was there to say it.
        live.tick()
        container.runs.state.collect { c.choices = it.choices }
    }

    private fun tick() {
        if (closing) return
        if (live.onCues != null) live.tick()
        if (container.wake.isRinging) coach?.hush()
        val active = live.state.value
        if (active == null) return close()
        if (active.ended && !active.run.stopped) return close()
        if (active.ended) {
            // It ended by itself: the phone may be in a pocket. The last words are still spoken.
            closing = true
            Notifications.post(this, Notifications.ID_RUN_OVER, over())
            handler.postDelayed(::close, LAST_WORDS_MS)
            return
        }
        show()
        handler.postDelayed(::tick, 1_000)
    }

    /** False when Android does not let it run on. */
    private fun foreground(): Boolean {
        val n = notification()
        val types = when {
            Build.VERSION.SDK_INT < 29 -> listOf(0)
            Build.VERSION.SDK_INT < 34 -> listOf(if (mayLocate(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
            // Restarted without the app on screen, the position is not allowed; the clock and the voice may still be.
            else -> listOfNotNull(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION.takeIf { mayLocate(this) }, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        }
        return types.any { type ->
            try {
                ServiceCompat.startForeground(this, Notifications.ID_RUN, n, type)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Not allowed to run on as type $type", e)
                false
            }
        }
    }

    @SuppressLint("MissingPermission") // checked just below
    private fun locate() {
        val manager = getSystemService(LocationManager::class.java)
        if (!mayLocate(this) || manager == null) return live.gps(GpsState.OFF)
        try {
            // Asked for again each time the app comes back: after a restart in the background Android gives no positions until then.
            manager.removeUpdates(this)
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this, Looper.getMainLooper())
            located = true
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) live.gps(GpsState.OFF)
            else if (live.state.value?.run?.gps == GpsState.OFF) live.gps(GpsState.SEARCHING)
        } catch (e: Exception) {
            Log.w(TAG, "No position", e)
            live.gps(GpsState.OFF)
        }
    }

    override fun onLocationChanged(l: Location) {
        // Not before there is somebody to say what it leads to.
        if (coach != null) live.fix(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 99f, l.elapsedRealtimeNanos / 1_000_000)
    }

    override fun onProviderEnabled(provider: String) = live.gps(GpsState.SEARCHING)
    override fun onProviderDisabled(provider: String) = live.gps(GpsState.OFF)
    @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    /** The notification follows the run, but not every second. */
    private fun show() {
        val run = live.state.value?.run ?: return
        val key = "${run.paused} ${run.step} ${run.gps} ${words === this}"
        val now = SystemClock.elapsedRealtime()
        if (key == shown && now - shownAt < SHOW_MS) return
        if (key == shown && run.paused) return
        shown = key
        shownAt = now
        Notifications.post(this, Notifications.ID_RUN, notification())
    }

    private fun notification(text: String? = null): Notification {
        val c = words ?: this
        val run = live.state.value?.run
        val w = RunWords(c.resources)
        val line = run?.let { r ->
            listOfNotNull(
                c.getString(R.string.run_km, "%.2f".format(java.util.Locale.ROOT, r.metres / 1000)), clockText((r.elapsed / 1000).toInt()),
                r.averagePace?.let { c.getString(R.string.run_per_km, paceText(it)) },
            ).joinToString(" · ")
        }.orEmpty()
        val title = when {
            run == null -> c.getString(R.string.run_title)
            run.paused -> c.getString(R.string.run_paused)
            else -> run.current?.let(w::name) ?: w.name(run.session.kind)
        }
        return NotificationCompat.Builder(this, Notifications.CHANNEL_RUN)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text ?: line)
            .setContentIntent(Notifications.openApp(this, Notifications.ID_RUN, Notifications.ROUTE_RUN))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (run != null && text == null) {
                    val action = if (run.paused) ACTION_RESUME else ACTION_PAUSE
                    addAction(
                        0, c.getString(if (run.paused) R.string.run_resume else R.string.run_pause),
                        PendingIntent.getService(
                            this@RunService, Notifications.ID_RUN, Intent(this@RunService, RunService::class.java).setAction(action),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }.build()
    }

    private fun over(): Notification = NotificationCompat.Builder(this, Notifications.CHANNEL_WARNING)
        .setSmallIcon(R.drawable.ic_notification).setContentTitle((words ?: this).getString(R.string.run_over)).setContentText((words ?: this).getString(R.string.run_over_save))
        .setContentIntent(Notifications.openApp(this, Notifications.ID_RUN_OVER, Notifications.ROUTE_RUN)).setAutoCancel(true).build()

    private fun close() {
        closing = true
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        if (located) runCatching { getSystemService(LocationManager::class.java)?.removeUpdates(this) }
        if (coach != null) live.onCues = null
        coach?.close()
        runCatching { awake?.release() }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RunService"
        internal const val ACTION_PAUSE = "app.dailylife.run.PAUSE"
        internal const val ACTION_RESUME = "app.dailylife.run.RESUME"
        private const val SHOW_MS = 5_000L
        private const val LAST_WORDS_MS = 8_000L

        fun mayLocate(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Starts it, or brings it back, for the run in [RunLive]. To be called while the app is on screen. */
        fun ensure(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RunService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "The run cannot go on in the background", e)
            }
        }
    }
}
