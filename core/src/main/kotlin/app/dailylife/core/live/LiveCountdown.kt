package app.dailylife.core.live

import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import java.time.ZonedDateTime

/** Something happening now that is worth a countdown outside the app, shown from [from] until [until]. */
sealed interface Live {
    /** Names this one showing of it, so one the user dismissed stays away. */
    val key: String
    val from: ZonedDateTime
    val until: ZonedDateTime

    /** Counts down to [until] with a progress line. */
    val moving: Boolean get() = false

    data class PrayerSoon(val slot: PrayerSlot, override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        // Without the reminder minutes: changing them must not bring back a countdown already dismissed.
        override val key get() = "soon-${until.toLocalDate()}-$slot"
        override val moving get() = true
    }

    data class PrayerNow(val slot: PrayerSlot, override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        override val key get() = "now-${from.toLocalDate()}-$slot"
    }

    data class LockSoon(override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        override val key get() = "lock-soon-${until.toLocalDateTime()}"
        override val moving get() = true
    }

    data class LockOn(override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        override val key get() = "lock-on-${from.toLocalDateTime()}"
    }

    data class Challenge(override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        override val key get() = "challenge-${from.toInstant()}"
        override val moving get() = true
    }

    data class ChallengeOver(override val from: ZonedDateTime, override val until: ZonedDateTime) : Live {
        override val key get() = "challenge-over-${from.toInstant()}"
    }
}

/** What to [show] now (never more than one), and the [next] moment that answer can change by itself. */
data class LivePlan(val show: Live?, val next: ZonedDateTime?)

object LiveCountdown {
    const val PRAYER_NOW_MINUTES = 5L
    const val LOCK_SOON_MINUTES = 15L
    const val CHALLENGE_OVER_MINUTES = 3L

    /**
     * [days]: the prayer days around [now], today's and tomorrow's at least. [reminderMinutes] is the user's own setting; 0
     * (off) means no prayer countdown. [lock] is null when the night lock is off or cannot work. [challenge]: start and end
     * of the running challenge, null when there is none or it is done. Order: challenge, then prayer, then night lock.
     */
    fun plan(
        now: ZonedDateTime,
        days: List<PrayerDay>,
        reminderMinutes: Int,
        prayed: Set<Pair<java.time.LocalDate, PrayerSlot>>,
        lock: NightLockSettings?,
        challenge: Pair<ZonedDateTime, ZonedDateTime>?,
        dismissed: Set<String> = emptySet(),
    ): LivePlan {
        val all = buildList {
            if (challenge != null) {
                val (start, end) = challenge
                add(Live.Challenge(start, end))
                add(Live.ChallengeOver(end, end.plusMinutes(CHALLENGE_OVER_MINUTES)))
            }
            if (reminderMinutes > 0) for (day in days) for (s in day.slots) {
                if (day.date to s.slot in prayed) continue
                add(Live.PrayerSoon(s.slot, s.start.minusMinutes(reminderMinutes.toLong()), s.start))
                add(Live.PrayerNow(s.slot, s.start, s.start.plusMinutes(PRAYER_NOW_MINUTES)))
            }
            if (lock != null && lock.bedtime != lock.wake) for (offset in -1L..1L) {
                val date = now.toLocalDate().plusDays(offset)
                val start = date.atTime(lock.bedtime).atZone(now.zone)
                val end = (if (lock.wake > lock.bedtime) date else date.plusDays(1)).atTime(lock.wake).atZone(now.zone)
                add(Live.LockSoon(start.minusMinutes(LOCK_SOON_MINUTES), start))
                add(Live.LockOn(start, end))
            }
        }
        val show = all.firstOrNull { !now.isBefore(it.from) && now.isBefore(it.until) && it.key !in dismissed }
        val next = all.flatMap { listOf(it.from, it.until) }.filter { it.isAfter(now) }.minByOrNull { it.toInstant() }
        return LivePlan(show, next)
    }
}
