package app.dailylife.core.lock

import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.settings.AppSettings
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GameLockTest {
    private val day = ZonedDateTime.parse("2027-03-20T15:00:00Z")
    private val on = AppSettings(gamingClosed = true, gamingApps = setOf("game"))
    private fun session(minutes: Int, id: String = "gaming") = TimeLimitSession(id, day.toInstant(), minutes)

    @Test
    fun onlyPickedAppsAndOnlyWhenOn() {
        assertTrue(GameLock.closes("game", day, on, null))
        assertFalse(GameLock.closes("maps", day, on, null))
        assertFalse(GameLock.closes("game", day, on.copy(gamingClosed = false), null))
    }

    @Test
    fun openWhileTimeRunsAndClosedTheMomentItEnds() {
        assertFalse(GameLock.closes("game", day.plusMinutes(29), on, session(30)))
        assertTrue(GameLock.closes("game", day.plusMinutes(30), on, session(30)))
        assertTrue(GameLock.closes("game", day, on, session(30, "reading")), "another timer opens nothing")
    }

    @Test
    fun theNightLockSpeaksForItsOwnAppsAtNight() {
        val s = on.copy(lock = NightLockSettings(LocalTime.of(23, 0), LocalTime.of(6, 0), setOf("game")))
        val night = day.withHour(23)
        assertFalse(GameLock.closes("game", night, s, null))
        assertTrue(GameLock.closes("game", day, s, null))
        assertTrue(GameLock.closes("game", night, s.copy(lock = s.lock.copy(enabled = false)), null))
        assertTrue(GameLock.closes("game", night, on, null), "not one of the night's apps")
    }

    @Test
    fun whatTheDoorSays() {
        val now = day.toInstant()
        assertEquals(GameDoor.WAITS, GameLock.door(null, now, 90, true))
        assertEquals(GameDoor.READY, GameLock.door(null, now, 90, false))
        assertEquals(GameDoor.NONE_LEFT, GameLock.door(null, now, 0, true))
        assertEquals(GameDoor.TIME_UP, GameLock.door(session(30), now.plusSeconds(1800), 60, false))
    }
}
