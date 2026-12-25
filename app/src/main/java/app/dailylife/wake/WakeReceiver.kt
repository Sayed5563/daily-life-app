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
            ACTION_RING, ACTION_SKIPPED -> wake.fire(intent.getIntExtra(EXTRA_ID, 0))
            // The task comes first; a notification from before the alarm was changed cannot go around it.
            ACTION_STOP -> if (wake.task == null) wake.stop()
            ACTION_SNOOZE -> wake.snooze()
            ACTION_BEFORE -> wake.before(intent.getIntExtra(EXTRA_ID, 0))
            ACTION_SHOW -> wake.showAgain()
            ACTION_HUSH -> WakeSoftService.hush(context)
        }
    }

    companion object {
        const val ACTION_RING = "app.dailylife.WAKE_RING"
        /** The moment of an alarm that quiet hours or a profile skip: checked once more, and written down. */
        const val ACTION_SKIPPED = "app.dailylife.WAKE_SKIPPED"
        const val ACTION_STOP = "app.dailylife.WAKE_STOP"
        const val ACTION_SNOOZE = "app.dailylife.WAKE_SNOOZE"
        /** The gentle sound before an alarm. */
        const val ACTION_BEFORE = "app.dailylife.WAKE_BEFORE"
        /** Ends the gentle sound, or the one after Stop. */
        const val ACTION_HUSH = "app.dailylife.WAKE_HUSH"
        /** Puts the notification of a ringing alarm back. */
        const val ACTION_SHOW = "app.dailylife.WAKE_SHOW"
        const val EXTRA_ID = "id"
    }
}
