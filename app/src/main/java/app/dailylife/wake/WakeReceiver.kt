package app.dailylife.wake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.dailylife.DailyLifeApp

/** An alarm is due, or a button on its notification was pressed. Works before the first unlock. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wake = (context.applicationContext as DailyLifeApp).container.wake
        when (intent.action) {
            ACTION_RING -> wake.fire(intent.getIntExtra(EXTRA_ID, 0))
            ACTION_STOP -> wake.stop()
            ACTION_SNOOZE -> wake.snooze()
        }
    }

    companion object {
        const val ACTION_RING = "app.dailylife.WAKE_RING"
        const val ACTION_STOP = "app.dailylife.WAKE_STOP"
        const val ACTION_SNOOZE = "app.dailylife.WAKE_SNOOZE"
        const val EXTRA_ID = "id"
    }
}
