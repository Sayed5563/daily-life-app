package app.dailylife.data

import app.dailylife.core.plan.Goal
import app.dailylife.core.plan.PathPick
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.things.Thing
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MineSettingsTest {
    private fun read(s: String) = json.decodeFromString(AppSettingsDto.serializer(), s).toSettings()

    @Test
    fun answersSurviveSaving() {
        val s = AppSettings(goals = listOf(Goal.FAMILY, Goal.GET_FIT), level = Level.HARD, pathPick = PathPick("life-skills", LocalDate.of(2027, 3, 20)))
        assertEquals(s, read(json.encodeToString(AppSettingsDto.serializer(), s.toDto())))
    }

    @Test
    fun timersAndGamingAppsSurviveSaving() {
        val s = AppSettings(things = listOf(Thing("a", "Read", minutes = 25), Thing("b", "Gym")), gamingClosed = true, gamingApps = setOf("x"))
        assertEquals(s, read(json.encodeToString(AppSettingsDto.serializer(), s.toDto())))
    }

    @Test
    fun aThingSavedBeforeTimersHasNone() {
        assertEquals(null, json.decodeFromString(ThingDto.serializer(), """{"id":"a","name":"Read","days":["MONDAY"]}""").minutes)
    }

    @Test
    fun settingsSavedByAnOlderVersionStillRead() {
        val old = """{"lang":"AR","nudges":{},"reminderMinutes":15,"highLat":"ANGLE_BASED",
            "lock":{"bedtime":"23:30","wake":"05:00","lockedPackages":[],"enabled":true},"week":{"MONDAY":"WORKER"},"setupDone":true}"""
        val s = read(old)
        assertTrue(s.setupDone && s.goals.isEmpty() && s.level == null && s.pathPick == null)
    }

    @Test
    fun anUnknownGoalIsDroppedNotFatal() {
        val dto = AppSettings(setupDone = true).toDto().copy(goals = listOf("FLY", "GET_FIT"), level = "EXTREME")
        val s = dto.toSettings()
        assertEquals(listOf(Goal.GET_FIT), s.goals)
        assertEquals(null, s.level)
    }
}
