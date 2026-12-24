package app.dailylife.core.lock

import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.things.GamingBudget
import java.time.Instant
import java.time.ZonedDateTime

/** What a closed gaming app says. */
enum class GameDoor {
    /** One thing on the list has to be done first. */
    WAITS,

    /** There is time left: Play opens it. */
    READY,

    /** The time being played has just run out. */
    TIME_UP,

    /** Today's time is used. */
    NONE_LEFT,
}

/** The apps the user picked for gaming stay closed except while gaming time runs. */
object GameLock {
    fun playing(session: TimeLimitSession?, now: Instant): Boolean =
        session != null && session.blockId == GamingBudget.ID && now < session.endsAt

    fun isGame(pkg: String, s: AppSettings): Boolean = s.gamingClosed && pkg in s.gamingApps

    /** The night lock speaks for its own apps in its own hours, unlocks included. */
    private fun isNights(pkg: String, now: ZonedDateTime, lock: NightLockSettings): Boolean =
        pkg in lock.lockedPackages && NightLock.changesGuarded(now, lock)

    fun closes(pkg: String, now: ZonedDateTime, s: AppSettings, session: TimeLimitSession?): Boolean =
        isGame(pkg, s) && !isNights(pkg, now, s.lock) && !playing(session, now.toInstant())

    /** [left]: minutes of today not used yet; [locked]: nothing on the list is done yet. */
    fun door(session: TimeLimitSession?, now: Instant, left: Int, locked: Boolean): GameDoor = when {
        session != null && session.blockId == GamingBudget.ID && now >= session.endsAt -> GameDoor.TIME_UP
        left <= 0 -> GameDoor.NONE_LEFT
        locked -> GameDoor.WAITS
        else -> GameDoor.READY
    }
}
