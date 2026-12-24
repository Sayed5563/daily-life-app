package app.dailylife.wake

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.dailylife.adhan.AdhanService
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakePlan
import app.dailylife.ui.inLanguage
import java.time.Clock
import java.time.Duration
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

    /** Watches over the ringing from outside the service, which the phone may refuse without a word. */
    private val watch = Handler(Looper.getMainLooper())
    private var lastPlan: String? = null

    /** False once an alarm with a wake-up task has used up its snoozes. */
    val canSnooze: Boolean get() = state.value.none { it.ringing != null && it.snoozesLeft == 0 }

    /** The task that has to be done before Stop, or null. */
    val task: WakeExtras? get() = WakeExtras.hardest(state.value.filter { it.ringing != null }.map { it.extras })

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
        logPlan()
        if (missed.isNotEmpty()) {
            log("Missed alarm reported: ${missed.joinToString { it.time.toString() }}")
            Notifications.wakeMissed(texts(), missed, unanswered = false)
        }
    }

    /** The next moment of each alarm, whenever it is not what was logged last. */
    private fun logPlan() {
        val plan = state.value.mapNotNull { a -> due(a)?.let { "${a.time} for ${WakeLog.time(it.toEpochMilli())}" } }
        val text = if (plan.isEmpty()) "No alarm is on" else "Alarms set: ${plan.joinToString()}"
        if (text != lastPlan) log(text)
        lastPlan = text
        try {
            WakeCheckJob.keep(context, plan.isNotEmpty())
        } catch (e: Exception) {
            WakeLog.add(context, "Setting the regular check failed", e)
        }
    }

    private fun log(text: String) = WakeLog.add(context, text)

    private fun startRinging() {
        WakeService.start(context, this)
        watch.removeCallbacksAndMessages(null)
        watch.postDelayed({
            if (isRinging && !WakeService.running) {
                log("The alarm service did not start: ringing with a notification")
                Notifications.wakeAlone(texts(), state.value.filter { it.ringing != null })
            }
        }, START_MS)
        // The service gives up by itself; this is for when there is none.
        watch.postDelayed({ if (isRinging) giveUp() }, WakeService.MAX_MS + 60_000)
    }

    /** Saves a new alarm (id 0) or a changed one, switched on. Returns when it will ring. */
    @Synchronized
    fun save(alarm: WakeAlarm): Instant? {
        val id = if (alarm.id != 0) alarm.id else (state.value.maxOfOrNull { it.id } ?: 0) + 1
        val fresh = WakePlan.fresh(alarm.copy(id = id), true, now())
        put(fresh)
        logPlan()
        letGo(id)
        return due(fresh)
    }

    @Synchronized
    fun setOn(id: Int, on: Boolean): Instant? {
        val alarm = find(id) ?: return null
        val fresh = WakePlan.fresh(alarm, on, now())
        put(fresh)
        logPlan()
        letGo(id)
        return due(fresh)
    }

    @Synchronized
    fun delete(id: Int) {
        alarmManager.cancel(ring(id))
        alarmManager.cancel(gentle(id))
        store.remove(id)
        state.value = state.value.filterNot { it.id == id }
        logPlan()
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
        val saved = find(id) ?: return log("Alarm fired, but it was deleted")
        if (id in active) return
        val alarm = saved.copy(ringing = null)
        val due = due(alarm) ?: return log("Alarm ${alarm.time} fired, but it is off")
        if (due > now().plusSeconds(EARLY_SECONDS)) {
            // Changed at the last moment: not now.
            log("Alarm ${alarm.time} fired too early")
            arm(alarm)
            return
        }
        log("ALARM FIRED: ${alarm.time}, ${Duration.between(due, now()).seconds} s after its time")
        active += id
        WakeSoftService.stop(context)
        // Saved first: whatever goes wrong from here on, the next start of the app knows it has not been answered.
        put(WakePlan.ring(alarm, due))
        AdhanService.stop(context)
        startRinging()
    }

    /** Stop was pressed. */
    @Synchronized
    fun stop() {
        if (isRinging) log("Stopped")
        val after = state.value.firstOrNull { it.id in active && it.extras.after != null }
        answer(WakePlan::stop)
        if (after != null) WakeSoftService.start(context, WakeSoftService.Kind.AFTER, after.id)
    }

    /** A few minutes before the alarm [id]: the gentle sound, if the alarm is still to come. */
    @Synchronized
    fun before(id: Int) {
        val alarm = find(id) ?: return
        val due = due(alarm) ?: return
        val now = now()
        if (isRinging || alarm.snoozedUntil != null || due <= now || due > now + beforehand(alarm).plusSeconds(EARLY_SECONDS)) return
        WakeSoftService.start(context, WakeSoftService.Kind.BEFORE, id)
    }

    /** Adds alarms from a file, on or off as they were, and returns how many: those that are here already are left out. */
    @Synchronized
    fun add(alarms: List<WakeAlarm>): Int {
        var added = 0
        for (alarm in alarms) {
            if (state.value.any { it.plain() == alarm.plain() }) continue
            put(WakePlan.fresh(alarm.copy(id = (state.value.maxOfOrNull { it.id } ?: 0) + 1), alarm.on, now()))
            added++
        }
        logPlan()
        return added
    }

    @Synchronized
    fun snooze() {
        if (!isRinging || !canSnooze) return
        log("Snoozed")
        answer { WakePlan.snooze(it, now()) }
    }

    /** The notification was swiped away with no snooze left: it comes back. */
    @Synchronized
    fun showAgain() {
        if (isRinging) WakeService.start(context, this)
    }

    /** Nobody answered: it stops by itself, and says so. */
    @Synchronized
    fun giveUp() {
        log("Nobody answered: stopped by itself")
        val unanswered = state.value.filter { it.id in active }
        answer(WakePlan::stop)
        if (unanswered.isNotEmpty()) Notifications.wakeMissed(texts(), unanswered, unanswered = true)
    }

    /** The app's strings in its own language, without reading the settings. */
    fun texts(): Context = context.inLanguage(lang)

    private fun answer(change: (WakeAlarm) -> WakeAlarm) {
        val answered = state.value.filter { it.id in active }
        active.clear()
        watch.removeCallbacksAndMessages(null)
        answered.forEach { put(change(it)) }
        logPlan()
        WakeService.stop(context)
    }

    private fun letGo(id: Int) {
        WakeSoftService.stop(context)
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
        try {
            armRing(alarm)
        } catch (e: Exception) {
            WakeLog.add(context, "Setting alarm ${alarm.time} failed", e)
        }
        // Last and on its own: nothing here can touch the alarm itself.
        try {
            armBefore(alarm)
        } catch (e: Exception) {
            Log.e(TAG, "Arming the sound before alarm ${alarm.id} failed", e)
        }
    }

    private fun armRing(alarm: WakeAlarm) {
        val intent = ring(alarm.id)
        val at = due(alarm)?.toEpochMilli()
        if (at == null) {
            alarmManager.cancel(intent)
            return
        }
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(at, Notifications.openApp(context, Notifications.ID_WAKE)), intent)
        } catch (e: SecurityException) {
            // Exact alarms are switched off (Android 12): late is better than never, and the alarm screen warns.
            WakeLog.add(context, "Exact alarms are not allowed", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun armBefore(alarm: WakeAlarm) {
        val intent = gentle(alarm.id)
        val at = due(alarm)?.minus(beforehand(alarm))
        if (alarm.extras.preMinutes == 0 || alarm.snoozedUntil != null || at == null || at <= now()) {
            alarmManager.cancel(intent)
            return
        }
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        }
    }

    private fun beforehand(alarm: WakeAlarm) = Duration.ofMinutes(alarm.extras.preMinutes.toLong())

    private fun ring(id: Int) = intent(id, WakeReceiver.ACTION_RING)

    private fun gentle(id: Int) = intent(id, WakeReceiver.ACTION_BEFORE)

    private fun intent(id: Int, action: String): PendingIntent = PendingIntent.getBroadcast(
        context, id, Intent(context, WakeReceiver::class.java).setAction(action).putExtra(WakeReceiver.EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val TAG = "WakeAlarms"
        const val EARLY_SECONDS = 5L
        const val START_MS = 5_000L
    }
}
