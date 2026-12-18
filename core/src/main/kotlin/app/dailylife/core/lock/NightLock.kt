package app.dailylife.core.lock

import app.dailylife.core.settings.Lang
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

data class NightLockSettings(
    val bedtime: LocalTime = LocalTime.of(23, 0),
    val wake: LocalTime = LocalTime.of(6, 0),
    val lockedPackages: Set<String> = setOf("com.google.android.youtube"),
    val enabled: Boolean = true,
)

data class ActiveUnlock(val pkg: String, val until: Instant)

data class WaitState(val pkg: String, val since: Instant)

data class LockState(
    val unlocksUsed: Map<LocalDate, Int> = emptyMap(),
    val active: ActiveUnlock? = null,
    val wait: WaitState? = null,
)

sealed interface LockDecision {
    data object Allow : LockDecision
    data class Block(val unlocksLeft: Int) : LockDecision
}

object NightLock {
    const val WAIT_SECONDS = 60L
    const val UNLOCK_MINUTES = 10L
    const val UNLOCKS_PER_NIGHT = 1

    fun inWindow(t: LocalTime, s: NightLockSettings): Boolean =
        if (s.bedtime > s.wake) t >= s.bedtime || t < s.wake
        else t >= s.bedtime && t < s.wake

    /** The first bedtime strictly after [now], on [now]'s wall clock (that day's offset). */
    fun nextBedtime(now: ZonedDateTime, s: NightLockSettings): ZonedDateTime {
        val today = now.toLocalDate().atTime(s.bedtime).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(s.bedtime).atZone(now.zone)
    }

    /** The night a moment belongs to: times before wake count towards the previous date. */
    fun nightKey(t: LocalDateTime, s: NightLockSettings): LocalDate =
        if (t.toLocalTime() < s.wake) t.toLocalDate().minusDays(1) else t.toLocalDate()

    private fun unlocksLeft(now: ZonedDateTime, s: NightLockSettings, state: LockState): Int =
        maxOf(0, UNLOCKS_PER_NIGHT - (state.unlocksUsed[nightKey(now.toLocalDateTime(), s)] ?: 0))

    fun decide(pkg: String, now: ZonedDateTime, s: NightLockSettings, state: LockState): LockDecision {
        if (!s.enabled || pkg !in s.lockedPackages || !inWindow(now.toLocalTime(), s)) return LockDecision.Allow
        val active = state.active
        if (active != null && active.pkg == pkg && now.toInstant() < active.until) return LockDecision.Allow
        return LockDecision.Block(unlocksLeft(now, s, state))
    }

    /** Starts (or restarts) the wait; null when no unlock is left tonight. */
    fun startWait(pkg: String, now: ZonedDateTime, s: NightLockSettings, state: LockState): LockState? {
        if (unlocksLeft(now, s, state) == 0) return null
        return state.copy(wait = WaitState(pkg, now.toInstant()))
    }

    fun cancelWait(state: LockState): LockState = state.copy(wait = null)

    fun canSubmit(now: Instant, state: LockState): Boolean {
        val wait = state.wait ?: return false
        return now >= wait.since.plusSeconds(WAIT_SECONDS)
    }

    fun sentence(appLabel: String, lang: Lang): String = when (lang) {
        Lang.EN -> "I choose to open $appLabel now"
        Lang.AR -> "أختار أن أفتح $appLabel الآن"
    }

    private fun normalize(text: String): String =
        text.trim().replace(Regex("[\\p{Z}\\s]+"), " ").lowercase(Locale.ROOT)

    /** Returns the new state, or null when the attempt is rejected. */
    fun submit(
        typed: String,
        appLabel: String,
        lang: Lang,
        now: ZonedDateTime,
        s: NightLockSettings,
        state: LockState,
    ): LockState? {
        val wait = state.wait ?: return null
        if (!canSubmit(now.toInstant(), state)) return null
        if (normalize(typed) != normalize(sentence(appLabel, lang))) return null
        if (unlocksLeft(now, s, state) == 0) return null
        val key = nightKey(now.toLocalDateTime(), s)
        return state.copy(
            active = ActiveUnlock(wait.pkg, now.toInstant().plusSeconds(UNLOCK_MINUTES * 60)),
            wait = null,
            unlocksUsed = state.unlocksUsed + (key to (state.unlocksUsed[key] ?: 0) + 1),
        )
    }
}
