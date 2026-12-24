package app.dailylife.wake

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import app.dailylife.DailyLifeApp

/**
 * A second way back after a restart. The phone keeps this check over a restart by itself, so alarms are set again and a
 * missed one is reported even when the app is not told that the phone restarted.
 */
class WakeCheckJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        try {
            (application as DailyLifeApp).container.wake.sync()
        } catch (e: Exception) {
            WakeLog.add(this, "The regular check failed", e)
        }
        return false
    }

    override fun onStopJob(params: JobParameters?) = false

    companion object {
        /** Far from the numbers WorkManager counts through. */
        internal const val ID = 774_001
        private const val EVERY_MS = 30 * 60_000L

        /** On while any alarm is on. */
        fun keep(context: Context, needed: Boolean) {
            val jobs = context.getSystemService(JobScheduler::class.java) ?: return
            val there = jobs.getPendingJob(ID) != null
            if (needed && !there) {
                jobs.schedule(JobInfo.Builder(ID, ComponentName(context, WakeCheckJob::class.java)).setPeriodic(EVERY_MS).setPersisted(true).build())
            } else if (!needed && there) {
                jobs.cancel(ID)
            }
        }
    }
}
