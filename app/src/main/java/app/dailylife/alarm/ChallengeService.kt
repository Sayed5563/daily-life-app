package app.dailylife.alarm

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the app alive while a challenge the user started is running, so its countdown shows outside the app and its end is
 * announced. Runs for those minutes only; it does no work of its own.
 */
class ChallengeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val (wanted, notification) = synchronized(Companion) {
            instance = this
            (key != null) to latest
        }
        if (notification != null) {
            try {
                val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
                ServiceCompat.startForeground(this, LiveUpdates.ID_CHALLENGE, notification, type)
            } catch (e: Exception) {
                Log.w(TAG, "Not allowed to run in the foreground; the countdown shows without it", e)
                Notifications.post(this, LiveUpdates.ID_CHALLENGE, notification)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        // Finished before it had even started.
        if (!wanted || notification == null) end()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        synchronized(Companion) { if (instance === this) instance = null }
        super.onDestroy()
    }

    private fun end() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "ChallengeService"
        private var instance: ChallengeService? = null
        private var key: String? = null
        private var latest: Notification? = null
        private var appContext: Context? = null

        /** Starts the timer for [newKey], or only updates its notification when it is already running. */
        fun show(context: Context, newKey: String, notification: Notification) {
            val running = synchronized(this) {
                val same = key == newKey
                key = newKey
                latest = notification
                appContext = context
                same
            }
            if (running) {
                Notifications.post(context, LiveUpdates.ID_CHALLENGE, notification)
                return
            }
            try {
                ContextCompat.startForegroundService(context, Intent(context, ChallengeService::class.java))
            } catch (e: Exception) {
                // Not allowed from where we are: the countdown still counts, the phone may only end it a little late.
                Log.w(TAG, "Starting the challenge timer failed", e)
                Notifications.post(context, LiveUpdates.ID_CHALLENGE, notification)
            }
        }

        fun stop() {
            val (service, context) = synchronized(this) {
                if (key == null) return
                key = null
                instance to appContext
            }
            // Before onStartCommand has run there is no instance yet; it sees there is nothing wanted and ends itself.
            service?.end()
            if (context != null) Notifications.cancel(context, LiveUpdates.ID_CHALLENGE)
        }
    }
}
