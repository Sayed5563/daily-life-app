package app.dailylife.wake

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import app.dailylife.adhan.AdhanService
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeEntry
import app.dailylife.core.wake.WakeOutcome
import app.dailylife.core.wake.WakePlan
import app.dailylife.core.wake.WakeRules
import app.dailylife.core.wake.WakeSkip
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.ui.inLanguage
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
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
    val settings = WakeSettings(this.context)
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

    /** The next moment of [alarm], whether or not it will be skipped. */
    private fun moment(alarm: WakeAlarm): Instant? = WakePlan.due(alarm, zone())

    /** When [alarm] will really ring. If that cannot be worked out, its next moment: then it rings. */
    fun due(alarm: WakeAlarm): Instant? = try {
        val at = moment(alarm)
        if (at == null || why(alarm, at) == null) at else WakePlan.nextRing(alarm, settings.rules.value, zone())
    } catch (e: Exception) {
        WakeLog.add(context, "Checking for a skip failed: it rings", e)
        moment(alarm)
    }

    /** The next moment of an alarm that will not ring then, why, and when it rings after that, if ever. */
    class Skipped(val at: Instant, val why: WakeSkip, val next: Instant?)

    fun skipped(alarm: WakeAlarm): Skipped? {
        val at = moment(alarm) ?: return null
        return why(alarm, at)?.let { Skipped(at, it, due(alarm)) }
    }

    /** What an alarm in the making would do if it were saved now. A new one joins the profile that is on. */
    fun draft(alarm: WakeAlarm): Pair<Instant?, Skipped?> {
        val all = settings.rules.value
        val rules = if (alarm.id == 0) all.copy(activeProfile = null) else all
        val fresh = WakePlan.fresh(alarm, true, now())
        val at = moment(fresh) ?: return null to null
        val why = runCatching { rules.skip(fresh, at, zone()) }.getOrNull() ?: return at to null
        val next = runCatching { WakePlan.nextRing(fresh, rules, zone()) }.getOrNull()
        return next to Skipped(at, why, next)
    }

    /** The alarm that really rings next, of those in the list. */
    fun next(): Pair<WakeAlarm, Instant>? = state.value.filter { !it.timer }.mapNotNull { a -> due(a)?.let { a to it } }.minByOrNull { it.second }

    /** When each alarm of the list really rings next. */
    fun rings(): List<Instant> = state.value.filter { !it.timer }.mapNotNull(::due)

    /** Tests make the check fail. */
    internal var check: (WakeAlarm, Instant) -> WakeSkip? = { alarm, at -> settings.rules.value.skip(alarm, at, zone()) }

    /** Null is: ring. So is every failure, and an alarm that rang already and was snoozed. */
    private fun why(alarm: WakeAlarm, at: Instant): WakeSkip? = try {
        if (alarm.snoozedUntil != null) null else check(alarm, at)
    } catch (e: Exception) {
        WakeLog.add(context, "Checking for a skip failed: it rings", e)
        null
    }

    /** Lets the moments go by that have come and are skipped, and writes each one down. */
    private fun passSkipped(saved: WakeAlarm): WakeAlarm {
        var alarm = saved
        repeat(MAX_PASSED) {
            val at = moment(alarm) ?: return alarm
            if (at > now().plusSeconds(EARLY_SECONDS)) return alarm
            val why = why(alarm, at) ?: return alarm
            log("Alarm ${alarm.time} of ${WakeLog.time(at.toEpochMilli())} skipped: $why")
            record(alarm.copy(ringing = at), if (why == WakeSkip.QUIET) WakeOutcome.SKIPPED_QUIET else WakeOutcome.SKIPPED_PROFILE)
            alarm = WakePlan.skip(alarm, at)
        }
        return alarm
    }

    private fun record(alarm: WakeAlarm, outcome: WakeOutcome) {
        val rang = outcome == WakeOutcome.SOLVED || outcome == WakeOutcome.STOPPED || outcome == WakeOutcome.GAVE_UP
        settings.record(
            listOf(
                WakeEntry(
                    alarm.ringing ?: now(), alarm.name, alarm.category, outcome, alarm.snoozes, alarm.extras.task != WakeTaskKind.NONE,
                    if (rang) wrong else 0, alarm.timer, if (rang) now() else null,
                ),
            ),
        )
    }

    /** Changes what may skip an alarm, and arms every alarm again by the new rules. */
    @Synchronized
    fun setRules(change: (WakeRules) -> WakeRules) {
        settings.setRules(change(settings.rules.value))
        sync()
    }

    /** The quick timer: an alarm for one exact moment, gone once it has been answered. */
    val timer: WakeAlarm? get() = state.value.firstOrNull { it.timer }

    @Synchronized
    fun startTimer(length: Duration, name: String): Instant {
        val at = now() + length
        val own = settings.defaults.value.extras
        put(
            WakeAlarm(
                TIMER, at.atZone(zone()).toLocalTime().truncatedTo(ChronoUnit.MINUTES), name, at = at, doneUntil = now(),
                extras = WakeExtras(sound = own.sound, volume = own.volume, vibration = own.vibration),
            ),
        )
        logPlan()
        return at
    }

    fun cancelTimer() = delete(TIMER)

    /** Wrong answers to the wake-up task since it last rang. */
    private var wrong = 0

    fun wrongAnswer() { wrong++ }

    /** Since when the QR task is open for what rings now; a minute later there is another task. Not the clock on the wall: that can be set back. */
    private var scanning: Long? = null

    /** Tests turn the time forward. */
    internal var ticks: () -> Long = SystemClock::elapsedRealtime

    fun scannedFor(): Duration = Duration.ofMillis(ticks() - (scanning ?: ticks().also { scanning = it }))

    /** Settles what happened while the app was away, and arms every alarm again. Safe to call at any time. */
    @Synchronized
    fun sync() {
        val missed = mutableListOf<WakeAlarm>()
        val now = now()
        val settled = state.value.map { saved ->
            val alarm = if (saved.ringing != null && saved.id !in active) saved.copy(ringing = null) else saved
            if (saved.id in active) return@map saved
            val passed = passSkipped(alarm)
            val at = moment(passed)
            WakePlan.settle(passed, now, zone()).also {
                if (it.missed) {
                    missed += passed
                    record(passed.copy(ringing = at), WakeOutcome.MISSED)
                }
            }.alarm
        }.filterNot(::gone)
        state.value.filter { old -> settled.none { it.id == old.id } }.forEach { drop(it.id) }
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
        watch.postDelayed({ if (isRinging) giveUp() }, ringMs() + 60_000)
    }

    /** How long it may ring before it stops by itself. */
    internal fun ringMs(): Long = WakeExtras.together(state.value.filter { it.ringing != null }.map { it.extras }).ringMinutes * 60_000L

    /** Saves a new alarm (id 0) or a changed one, switched on. Returns when it will ring. */
    @Synchronized
    fun save(alarm: WakeAlarm): Instant? {
        val id = if (alarm.id != 0) alarm.id else newId()
        if (alarm.id == 0) join(id)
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
        drop(id)
        val rules = settings.rules.value
        profilesOf[id] = rules.profiles.filter { id in it.alarms }.map { it.id }.toSet()
        if (rules.profiles.isNotEmpty()) runCatching { settings.setRules(rules.without(id)) }
        logPlan()
        letGo(id)
    }

    /** Undo of [delete]. */
    @Synchronized
    fun restore(deleted: WakeAlarm) {
        val back = profilesOf[deleted.id].orEmpty()
        // A new alarm may have been given its number meanwhile: that one stays.
        val alarm = if (find(deleted.id) == null) deleted else deleted.copy(id = newId())
        val rules = settings.rules.value
        if (back.isNotEmpty()) {
            runCatching { settings.setRules(rules.copy(profiles = rules.profiles.map { if (it.id in back) it.copy(alarms = it.alarms + alarm.id) else it })) }
        }
        put(alarm.copy(ringing = null))
        sync()
    }

    /** The phone woke the app for this alarm. */
    @Synchronized
    fun fire(id: Int) {
        val saved = find(id) ?: return log("Alarm fired, but it was deleted")
        if (id in active) return
        val alarm = passSkipped(saved.copy(ringing = null))
        if (alarm != saved.copy(ringing = null)) {
            // Skipped, and written down. If what comes next is still to come, that is all.
            put(alarm)
            logPlan()
            if (moment(alarm).let { it == null || it > now().plusSeconds(EARLY_SECONDS) }) return
        }
        val due = moment(alarm) ?: return log("Alarm ${alarm.time} fired, but it is off")
        if (due > now().plusSeconds(EARLY_SECONDS)) {
            // Changed at the last moment: not now.
            log("Alarm ${alarm.time} fired too early")
            arm(alarm)
            return
        }
        log("ALARM FIRED: ${alarm.time}, ${Duration.between(due, now()).seconds} s after its time")
        active += id
        wrong = 0
        scanning = null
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
        state.value.filter { it.id in active }.forEach { record(it, if (it.extras.task == WakeTaskKind.NONE) WakeOutcome.STOPPED else WakeOutcome.SOLVED) }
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
    fun add(
        alarms: List<WakeAlarm>,
        /** What an earlier version made of the same alarm: that one is the same too. */
        before: (WakeAlarm) -> WakeAlarm = { it },
        /** Receives the id each of them has here. */
        ids: MutableList<Int> = mutableListOf(),
    ): Int {
        var added = 0
        for (alarm in alarms) {
            val here = state.value.firstOrNull { it.plain() == alarm.plain() || it.plain() == before(alarm).plain() }
            val id = here?.id ?: newId()
            ids += id
            if (here != null) continue
            join(id)
            put(WakePlan.fresh(alarm.copy(id = id), alarm.on, now()))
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
        unanswered.forEach { record(it, WakeOutcome.GAVE_UP) }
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

    /** In which profiles a deleted alarm was, for Undo. */
    private val profilesOf = mutableMapOf<Int, Set<String>>()

    private fun newId() = (state.value.filter { !it.timer }.maxOfOrNull { it.id } ?: 0) + 1

    /** A new alarm belongs to the profile that is on: otherwise it would never ring. */
    private fun join(id: Int) {
        if (settings.rules.value.profile != null) runCatching { settings.setRules(settings.rules.value.with(id)) }
    }

    /** A timer that has been answered is not kept. */
    private fun gone(alarm: WakeAlarm) = alarm.timer && !alarm.on

    private fun drop(id: Int) {
        for (action in listOf(WakeReceiver.ACTION_RING, WakeReceiver.ACTION_BEFORE, WakeReceiver.ACTION_SKIPPED)) alarmManager.cancel(intent(id, action))
        store.remove(id)
        state.value = state.value.filterNot { it.id == id }
    }

    private fun put(alarm: WakeAlarm) {
        if (gone(alarm)) return drop(alarm.id)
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
        try {
            armSkipped(alarm)
        } catch (e: Exception) {
            Log.e(TAG, "Arming the skipped moment of alarm ${alarm.id} failed", e)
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

    /**
     * The alarm itself is armed for when it really rings, so nothing that happens here can lose it. The moment that is
     * skipped only gets a look: it is written down then, or rings after all when the rules have changed or cannot be read.
     */
    private fun armSkipped(alarm: WakeAlarm) {
        val intent = intent(alarm.id, WakeReceiver.ACTION_SKIPPED)
        val at = moment(alarm)
        if (at == null || why(alarm, at) == null) {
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
        const val TIMER = 1_000_000
        const val MAX_PASSED = 400
    }
}
