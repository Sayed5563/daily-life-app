package app.dailylife.me.settings

import android.content.Context
import app.dailylife.AppContainer
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.core.lock.NightLock
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Feature
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.ThingTimer
import app.dailylife.limit.TimeLimitController
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** Why a feature cannot be hidden at this moment. */
enum class CannotHide { RUN_GOING_ON, NIGHT_LOCK_NOW }

/** Takes a feature off the screen and turns off what it does by itself. Nothing saved is ever deleted here. */
class FeatureSwitch(private val context: Context, private val container: AppContainer) {
    suspend fun cannot(f: Feature): CannotHide? {
        val s = container.settings.settings.first()
        return when (f) {
            Feature.RUNNING -> CannotHide.RUN_GOING_ON.takeIf { container.live.state.value != null || container.training.state.value != null }
            Feature.WORKOUTS -> CannotHide.RUN_GOING_ON.takeIf { container.training.state.value != null }
            // The same rule as on its own page: not to be weakened in the night.
            Feature.NIGHT_LOCK -> CannotHide.NIGHT_LOCK_NOW.takeIf {
                s.lock.enabled && NightLock.changesGuarded(ZonedDateTime.now(container.clock.withZone(s.place?.zone ?: container.clock.zone)), s.lock)
            }
            else -> null
        }
    }

    /** False when it cannot be hidden now. Off first, off the screen after: a failure can never leave something hidden that still acts. */
    suspend fun hide(f: Feature): Boolean {
        if (cannot(f) != null) return false
        turnOff(f)
        change { it.copy(hidden = it.hidden + f) }
        return true
    }

    /** Back on the screen. What was turned off stays off until the user turns it on. */
    suspend fun show(f: Feature) {
        if (f == Feature.QR_TASK) container.wake.settings.run { setLook(look.value.copy(qr = true)) }
        change { it.copy(hidden = it.hidden - f) }
    }

    /** After settings came from a file: what they hide does not act either, and what they show can be used. */
    suspend fun apply() {
        val hidden = container.settings.settings.first().hidden
        hidden.filter { cannot(it) == null }.forEach { turnOff(it) }
        container.wake.settings.run { setLook(look.value.copy(qr = Feature.QR_TASK !in hidden)) }
    }

    private suspend fun turnOff(f: Feature) {
        val wake = container.wake
        when (f) {
            Feature.NIGHT_LOCK -> container.settings.update { it.copy(lock = it.lock.copy(enabled = false)) }
            Feature.GAMING -> {
                stop { it == GamingBudget.ID }
                container.settings.update { it.copy(gamingClosed = false) }
            }
            // Its reminders: the planner leaves them out while it is hidden.
            Feature.THINGS -> stop { ThingTimer.thingId(it) != null }
            Feature.FOCUS -> container.focus.done()
            Feature.TIMER -> wake.cancelTimer()
            Feature.PROFILES -> wake.setRules { it.copy(activeProfile = null) }
            Feature.QUIET_HOURS -> wake.setRules { it.copy(quiet = it.quiet.copy(on = false)) }
            Feature.QR_TASK -> wake.settings.run { setLook(look.value.copy(qr = false)) }
            Feature.MEALS, Feature.RUNNING, Feature.WORKOUTS, Feature.QUICK_ALARMS, Feature.HISTORY, Feature.RINGING_LOOK, Feature.MONTH,
            Feature.TODAY_ALARM, Feature.TODAY_MEALS, Feature.TODAY_RUN, Feature.TODAY_START, Feature.TODAY_WEEK, Feature.WAKE_IDEAS -> Unit
        }
    }

    private suspend fun stop(which: (String) -> Boolean) {
        if (container.settings.activeLimit.first()?.let { which(it.blockId) } == true) TimeLimitController(context, container).stop()
    }

    private suspend fun change(f: (AppSettings) -> AppSettings) {
        container.settings.update(f)
        AlarmScheduler(context, container).rescheduleAll()
    }
}
