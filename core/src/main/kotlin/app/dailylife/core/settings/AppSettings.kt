package app.dailylife.core.settings

import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Goal
import app.dailylife.core.plan.PathPick
import app.dailylife.core.plan.Templates
import app.dailylife.core.programme.Level
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.HighLatRule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.things.Thing
import java.time.DayOfWeek
import java.time.ZoneId

enum class Lang { EN, AR }

/** [names] holds the city's name per language; [name] is what it was first found as, used when a language is missing. */
data class Place(
    val name: String, val coordinates: Coordinates, val zone: ZoneId, val names: Map<Lang, String> = emptyMap(),
) {
    fun nameIn(lang: Lang): String = names[lang] ?: name
}

data class AppSettings(
    val lang: Lang = Lang.EN,
    val place: Place? = null,
    val nudges: Map<PrayerSlot, Int> = emptyMap(),
    val reminderMinutes: Int = 15,
    val highLat: HighLatRule = HighLatRule.ANGLE_BASED,
    val lock: NightLockSettings = NightLockSettings(),
    val week: Map<DayOfWeek, DayTemplate> = Templates.weekAssignment(DayTemplate.STUDENT),
    val setupDone: Boolean = false,
    /** The "Make it mine" answers, in the order they were tapped; empty and null until answered. */
    val goals: List<Goal> = emptyList(),
    val level: Level? = null,
    val pathPick: PathPick? = null,
    /** The name of the adhan recording the user picked, and the prayers it plays for; the rest only notify. */
    val adhanName: String? = null,
    val adhanSlots: Set<PrayerSlot> = emptySet(),
    /** The user's own list on Today, in the order it was added. */
    val things: List<Thing> = emptyList(),
    /** Gaming time a day, and whether it waits until one thing is done. */
    val gamingMinutes: Int = 90,
    val gamingWaits: Boolean = true,
    /** Whether [gamingApps] stay closed except while gaming time runs. */
    val gamingClosed: Boolean = false,
    val gamingApps: Set<String> = emptySet(),
    /** What the user took off the screen. */
    val hidden: Set<Feature> = emptySet(),
) {
    fun shows(f: Feature): Boolean = f !in hidden
}
