package app.dailylife.core.limit

import java.time.Duration
import java.time.Instant

data class TimeLimitSession(
    val blockId: String,
    val startedAt: Instant,
    val limitMinutes: Int,
    val extended: Boolean = false,
) {
    val endsAt: Instant
        get() = startedAt.plus(Duration.ofMinutes((limitMinutes + if (extended) EXTENSION_MINUTES else 0).toLong()))

    /** Adds one extension; null when the session was already extended. */
    fun extend(): TimeLimitSession? = if (extended) null else copy(extended = true)

    fun finish(now: Instant): TimeLimitRecord {
        val used = Duration.between(startedAt, now).toMinutes().toInt().coerceAtLeast(0)
        return TimeLimitRecord(blockId, startedAt, limitMinutes, used, (used - limitMinutes).coerceAtLeast(0))
    }

    companion object {
        const val EXTENSION_MINUTES = 15
    }
}

data class TimeLimitRecord(
    val blockId: String,
    val startedAt: Instant,
    val plannedMinutes: Int,
    val usedMinutes: Int,
    val overtimeMinutes: Int,
)
