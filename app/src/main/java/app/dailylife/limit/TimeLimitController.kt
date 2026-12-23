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
import app.dailylife.ui.inLanguage
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Starts, extends and stops the one running time limit; keeps the alarm and notifications in step. */
class TimeLimitController(private val context: Context, private val container: AppContainer) {
    private val settings get() = container.settings

    /** Starts [block]'s limit. Any session still running is stopped (and logged) first. */
    suspend fun start(block: Block) {
        val minutes = block.timeLimitMinutes ?: return
        if (settings.activeLimit.first() != null) stop()
        val session = TimeLimitSession(block.id, container.clock.instant(), minutes)
        settings.setLimitNotifiedEndsAt(null)
        settings.setActiveLimit(session)
        Notifications.limitRunning(texts(), session.endsAt)
        reschedule()
    }

    /** Starts what is left of today's gaming time; does nothing when none is left. */
    suspend fun startGaming() {
        // A session still running is part of what has been used.
        if (settings.activeLimit.first() != null) stop()
        val s = settings.settings.first()
        val today = container.clock.instant().atZone(s.place?.zone ?: container.clock.zone).toLocalDate()
        val used = container.logs.logs(today, today).first().limits.sumOf { it.second.usedMinutes }
        val left = GamingBudget.left(s.gamingMinutes, used)
        if (left > 0) start(gamingBlock(left))
    }

    private fun gamingBlock(minutes: Int) =
        Block(GamingBudget.ID, BlockKind.GAMING, anchor = Anchor.Clock(LocalTime.MIDNIGHT), durationMinutes = minutes, timeLimitMinutes = minutes)

    /** Adds the one 15-minute extension. Returns false when there is no session or it was already extended. */
    suspend fun extend(): Boolean {
        val extended = settings.activeLimit.first()?.extend() ?: return false
        settings.setActiveLimit(extended)
        Notifications.cancelLimitUp(context)
        Notifications.limitRunning(texts(), extended.endsAt)
        reschedule()
        return true
    }

    /** Logs the session (with any overtime) and clears everything about it. */
    suspend fun stop() {
        val session = settings.activeLimit.first() ?: return
        val now = container.clock.instant()
        val record = session.finish(now)
        val zone: ZoneId = settings.settings.first().place?.zone ?: container.clock.zone
        container.logs.addLimit(now.atZone(zone).toLocalDate(), record)
        settings.setActiveLimit(null)
        settings.setLimitNotifiedEndsAt(null)
        Notifications.cancelLimitRunning(context)
        Notifications.cancelLimitUp(context)
        reschedule()
    }

    /** The block a session belongs to: a saved change for today first, then the template blocks. */
    suspend fun blockFor(blockId: String): Block? {
        if (blockId == GamingBudget.ID) return gamingBlock(0)
        val today = LocalDate.now(container.clock)
        container.plan.overrides(today, today).first()[today]?.firstOrNull { it.id == blockId }?.let { return it }
        return container.plan.templateBlocks().first().values.flatten().firstOrNull { it.id == blockId }
    }

    private suspend fun texts() = context.inLanguage(settings.settings.first().lang)

    private suspend fun reschedule() = AlarmScheduler(context, container).rescheduleAll()
}
