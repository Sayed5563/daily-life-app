package app.dailylife.core.settings

import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.HighLatRule
import app.dailylife.core.prayer.PrayerSlot
import java.time.DayOfWeek
import java.time.ZoneId

enum class Lang { EN, AR }

data class Place(val name: String, val coordinates: Coordinates, val zone: ZoneId)

data class AppSettings(
    val lang: Lang = Lang.EN,
    val place: Place? = null,
    val nudges: Map<PrayerSlot, Int> = emptyMap(),
    val reminderMinutes: Int = 15,
    val highLat: HighLatRule = HighLatRule.ANGLE_BASED,
    val lock: NightLockSettings = NightLockSettings(),
    val week: Map<DayOfWeek, DayTemplate> = Templates.weekAssignment(DayTemplate.STUDENT),
    val setupDone: Boolean = false,
)
