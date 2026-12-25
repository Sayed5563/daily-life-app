package app.dailylife.limit

import android.content.Context
import app.dailylife.AppContainer
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.Thing
import app.dailylife.core.things.ThingTimer
import app.dailylife.ui.inLanguage
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Starts, extends and stops the one running time limit; keeps the alarm and notifications in step. */
class TimeLimitController(private val context: Context, private val container: AppContainer) {
    private val settings get() = container.settings

    /** Starts [block]'s limit. Any session still running is stopped (and logged) first. */
    suspend fun start(block: Block) {
        begin(block.id, block.timeLimitMinutes ?: return)
    }

    private suspend fun begin(id: String, minutes: Int) {
        if (settings.activeLimit.first() != null) stop()
        val session = TimeLimitSession(id, container.clock.instant(), minutes)
        settings.setLimitNotifiedEndsAt(null)
        settings.setActiveLimit(session)
        Notifications.limitRunning(texts(), session.endsAt, thingOf(session)?.name)
        reschedule()
    }

    /** Starts what is left of today's gaming time; does nothing when none is left. */
    suspend fun startGaming() {
        // A session still running is part of what has been used.
        if (settings.activeLimit.first() != null) stop()
        val s = settings.settings.first()
        val today = container.clock.instant().atZone(s.place?.zone ?: container.clock.zone).toLocalDate()
        val used = container.logs.logs(today, today).first().limits.map { it.second }.let(GamingBudget::used)
        val left = GamingBudget.left(s.gamingMinutes, used)
        if (left > 0) start(gamingBlock(left))
    }

    /** Starts what is left of a thing's timer today; does nothing for a thing without one. */
    suspend fun startThing(id: String) {
        // Also when it is this one that runs: what it has done so far counts.
        if (settings.activeLimit.first() != null) stop()
        val s = settings.settings.first()
        val thing = s.things.firstOrNull { it.id == id && it.minutes != null } ?: return
        val today = container.clock.instant().atZone(s.place?.zone ?: container.clock.zone).toLocalDate()
        begin(ThingTimer.id(id), ThingTimer.left(thing, container.logs.logs(today, today).first().limits.map { it.second }))
    }

    /** Stops the timer if it is this thing's: it was ticked by hand, or deleted. */
    suspend fun stopThing(id: String) {
        settings.activeLimit.first()?.takeIf { it.blockId == ThingTimer.id(id) }?.let { stop(only = it) }
    }

    /** The thing whose timer [session] is; null for any other timer, and for a thing deleted since. */
    suspend fun thingOf(session: TimeLimitSession): Thing? {
        val id = ThingTimer.thingId(session.blockId) ?: return null
        return settings.settings.first().things.firstOrNull { it.id == id }
    }

    /** The timer of a thing has run: that ticks it, on the day it was started. One still running (an old alarm came late) does not. */
    suspend fun tickIfThing(session: TimeLimitSession) {
        val id = ThingTimer.thingId(session.blockId) ?: return
        // An alarm may be a moment early.
        if (container.clock.instant().plusSeconds(2) < session.endsAt) return
        val zone = settings.settings.first().place?.zone ?: container.clock.zone
        container.plan.setBlockDone(session.startedAt.atZone(zone).toLocalDate(), id, true)
    }

    private fun gamingBlock(minutes: Int) =
        Block(GamingBudget.ID, BlockKind.GAMING, anchor = Anchor.Clock(LocalTime.MIDNIGHT), durationMinutes = minutes, timeLimitMinutes = minutes)

    /** Adds the one 15-minute extension. Returns false when there is no session or it was already extended. */
    suspend fun extend(): Boolean {
        val extended = settings.activeLimit.first()?.extend() ?: return false
        settings.setActiveLimit(extended)
        Notifications.cancelLimitUp(context)
        Notifications.limitRunning(texts(), extended.endsAt, thingOf(extended)?.name)
        reschedule()
        return true
    }

    /**
     * Logs the session (with any overtime) and clears everything about it. [at]: when it really ended, if that was earlier;
     * [only]: the session meant, so that one started since is left alone.
     */
    suspend fun stop(at: Instant = container.clock.instant(), only: TimeLimitSession? = null) {
        val session = settings.activeLimit.first() ?: return
        if (only != null && only.startedAt != session.startedAt) return
        val s = settings.settings.first()
        val gaming = session.blockId == GamingBudget.ID
        val thing = ThingTimer.thingId(session.blockId) != null
        // Stopped after its end but before the alarm could say so.
        if (thing && at >= session.endsAt && settings.limitNotifiedEndsAt.first() != session.endsAt) tickIfThing(session)
        val record = if (thing) {
            session.finish(minOf(at, session.endsAt))
        } else if (gaming && s.gamingClosed) {
            // The apps closed when the time ended, so nothing after it was played. A begun minute counts, or many
            // short visits would cost nothing.
            val end = minOf(at, session.endsAt)
            val used = ((Duration.between(session.startedAt, end).seconds.coerceAtLeast(0) + 59) / 60).toInt()
            session.finish(end).copy(usedMinutes = used)
        } else {
            session.finish(at)
        }
        val zone: ZoneId = s.place?.zone ?: container.clock.zone
        // Time belongs to the day it was started on: gaming left running past midnight must not eat the new day.
        container.logs.addLimit((if (gaming || thing) session.startedAt else at).atZone(zone).toLocalDate(), record)
        settings.setActiveLimit(null)
        settings.setLimitNotifiedEndsAt(null)
        Notifications.cancelLimitRunning(context)
        Notifications.cancelLimitUp(context)
        reschedule()
    }

    /** The block a session belongs to: a saved change for today first, then the template blocks. */
    suspend fun blockFor(blockId: String): Block? {
        if (blockId == GamingBudget.ID) return gamingBlock(0)
        val today = LocalDate.now(container.clock.withZone(settings.settings.first().place?.zone ?: container.clock.zone))
        container.plan.overrides(today, today).first()[today]?.firstOrNull { it.id == blockId }?.let { return it }
        return container.plan.templateBlocks().first().values.flatten().firstOrNull { it.id == blockId }
    }

    private suspend fun texts() = context.inLanguage(settings.settings.first().lang)

    private suspend fun reschedule() = AlarmScheduler(context, container).rescheduleAll()
}
