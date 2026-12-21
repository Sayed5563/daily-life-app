package app.dailylife.limit

import android.content.Context
import app.dailylife.AppContainer
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import app.dailylife.ui.inLanguage
import java.time.LocalDate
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
        val today = LocalDate.now(container.clock)
        container.plan.overrides(today, today).first()[today]?.firstOrNull { it.id == blockId }?.let { return it }
        return container.plan.templateBlocks().first().values.flatten().firstOrNull { it.id == blockId }
    }

    private suspend fun texts() = context.inLanguage(settings.settings.first().lang)

    private suspend fun reschedule() = AlarmScheduler(context, container).rescheduleAll()
}
