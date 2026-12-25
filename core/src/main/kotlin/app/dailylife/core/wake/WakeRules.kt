package app.dailylife.core.wake

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Hours in which alarms stay quiet. Off until the user turns it on. */
data class QuietHours(
    val on: Boolean = false,
    val from: LocalTime = LocalTime.of(22, 0),
    val to: LocalTime = LocalTime.of(7, 0),
    /** Important alarms still ring. */
    val importantRings: Boolean = true,
) {
    /** From [from] up to, but not at, [to]: it may run past midnight. The same time twice is no time at all. */
    fun covers(t: LocalTime): Boolean = on && if (from <= to) t >= from && t < to else t >= from || t < to
}

/** A named choice of alarms. While it is the active one, only [alarms] ring. */
data class WakeProfile(val id: String, val name: String, val alarms: Set<Int> = emptySet())

enum class WakeSkip { QUIET, PROFILE }

/** What may keep an alarm from ringing. The plain one keeps nothing from ringing. */
data class WakeRules(
    val quiet: QuietHours = QuietHours(),
    val profiles: List<WakeProfile> = emptyList(),
    val activeProfile: String? = null,
) {
    val profile: WakeProfile? get() = profiles.firstOrNull { it.id == activeProfile }

    /** Why [alarm] would not ring at [at], or null: then it rings. The quick timer always rings. */
    fun skip(alarm: WakeAlarm, at: Instant, zone: ZoneId): WakeSkip? {
        if (alarm.timer) return null
        val p = profile
        if (p != null && alarm.id !in p.alarms) return WakeSkip.PROFILE
        if (quiet.covers(at.atZone(zone).toLocalTime()) && !(alarm.important && quiet.importantRings)) return WakeSkip.QUIET
        return null
    }

    /** A new alarm belongs to the profile that is on: otherwise it would never ring. */
    fun with(id: Int) = copy(profiles = profiles.map { if (it.id == activeProfile) it.copy(alarms = it.alarms + id) else it })

    fun without(id: Int) = copy(profiles = profiles.map { it.copy(alarms = it.alarms - id) })
}
