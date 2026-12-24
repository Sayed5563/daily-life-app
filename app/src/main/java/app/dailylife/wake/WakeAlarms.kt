package app.dailylife.wake

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import app.dailylife.adhan.AdhanService
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakePlan
import app.dailylife.ui.inLanguage
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The alarm clock: keeps the alarms, tells the phone when to wake the app, and starts and ends the ringing. Everything
 * here works before the first unlock after a restart, so it must never touch Room, DataStore or the app's settings.
 */
class WakeAlarms(
    context: Context,
    private val clock: Clock,
    /** The phone's own zone, asked for every time: it can change while the app runs. */
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val context = context.applicationContext
    private val store = WakeStore(this.context)
    private val state = MutableStateFlow(store.all())
    val alarms: StateFlow<List<WakeAlarm>> = state.asStateFlow()

    /** The alarms this process is ringing for. One saved as ringing but not in here was cut off by a restart. */
    private val active = mutableSetOf<Int>()

    val isRinging: Boolean @Synchronized get() = active.isNotEmpty()

    var lang: Lang by store::lang

    fun now(): Instant = clock.instant()

    fun due(alarm: WakeAlarm): Instant? = WakePlan.due(alarm, zone())

    /** Settles what happened while the app was away, and arms every alarm again. Safe to call at any time. */
    @Synchronized
    fun sync() {
        val missed = mutableListOf<WakeAlarm>()
        val now = now()
        val settled = state.value.map { saved ->
            val alarm = if (saved.ringing != null && saved.id !in active) saved.copy(ringing = null) else saved
            WakePlan.settle(alarm, now, zone()).also { if (it.missed) missed += alarm }.alarm
        }
        val changed = settled - state.value.toSet()
        if (changed.isNotEmpty()) store.put(changed)
        state.value = settled
        settled.forEach(::arm)
        if (missed.isNotEmpty()) Notifications.wakeMissed(texts(), missed, unanswered = false)
    }

    /** Saves a new alarm (id 0) or a changed one, switched on. Returns when it will ring. */
    @Synchronized
    fun save(alarm: WakeAlarm): Instant? {
        val id = if (alarm.id != 0) alarm.id else (state.value.maxOfOrNull { it.id } ?: 0) + 1
        val fresh = WakePlan.fresh(alarm.copy(id = id), true, now())
        put(fresh)
        letGo(id)
        return due(fresh)
    }

    @Synchronized
    fun setOn(id: Int, on: Boolean): Instant? {
        val alarm = find(id) ?: return null
        val fresh = WakePlan.fresh(alarm, on, now())
        put(fresh)
        letGo(id)
        return due(fresh)
    }

    @Synchronized
    fun delete(id: Int) {
        alarmManager.cancel(ring(id))
        store.remove(id)
        state.value = state.value.filterNot { it.id == id }
        letGo(id)
    }

    /** Undo of [delete]. */
    @Synchronized
    fun restore(alarm: WakeAlarm) {
        put(alarm.copy(ringing = null))
        sync()
    }

    /** The phone woke the app for this alarm. */
    @Synchronized
    fun fire(id: Int) {
        val saved = find(id) ?: return
        if (id in active) return
        val alarm = saved.copy(ringing = null)
        val due = due(alarm) ?: return
        if (due > now().plusSeconds(EARLY_SECONDS)) {
            // Changed at the last moment: not now.
            arm(alarm)
            return
        }
        active += id
        // Saved first: whatever goes wrong from here on, the next start of the app knows it has not been answered.
        put(WakePlan.ring(alarm, due))
        AdhanService.stop(context)
        WakeService.start(context, this)
    }

    @Synchronized
    fun stop() = answer(WakePlan::stop)

    @Synchronized
    fun snooze() = answer { WakePlan.snooze(it, now()) }

    /** Nobody answered: it stops by itself, and says so. */
    @Synchronized
    fun giveUp() {
        val unanswered = state.value.filter { it.id in active }
        stop()
        if (unanswered.isNotEmpty()) Notifications.wakeMissed(texts(), unanswered, unanswered = true)
    }

    /** The app's strings in its own language, without reading the settings. */
    fun texts(): Context = context.inLanguage(lang)

    private fun answer(change: (WakeAlarm) -> WakeAlarm) {
        val answered = state.value.filter { it.id in active }
        active.clear()
        answered.forEach { put(change(it)) }
        WakeService.stop(context)
    }

    private fun letGo(id: Int) {
        if (active.remove(id) && active.isEmpty()) WakeService.stop(context)
    }

    private fun find(id: Int) = state.value.firstOrNull { it.id == id }

    private fun put(alarm: WakeAlarm) {
        store.put(listOf(alarm))
        state.value = (state.value.filterNot { it.id == alarm.id } + alarm).sortedBy { it.id }
        arm(alarm)
    }

    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)

    /** Arms [alarm] for its next moment, or cancels it. A failure here must not reach the other alarms. */
    private fun arm(alarm: WakeAlarm) {
        val intent = ring(alarm.id)
        try {
            val at = due(alarm)?.toEpochMilli()
            if (at == null) {
                alarmManager.cancel(intent)
                return
            }
            try {
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, Notifications.openApp(context, Notifications.ID_WAKE)), intent)
            } catch (e: SecurityException) {
                // Exact alarms are switched off (Android 12): late is better than never, and the alarm screen warns.
                Log.w(TAG, "Exact alarms are not allowed", e)
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Arming alarm ${alarm.id} failed", e)
        }
    }

    private fun ring(id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id, Intent(context, WakeReceiver::class.java).setAction(WakeReceiver.ACTION_RING).putExtra(WakeReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val TAG = "WakeAlarms"
        const val EARLY_SECONDS = 5L
    }
}
