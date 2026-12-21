package app.dailylife.grow

import app.dailylife.core.grow.ChallengeIdea
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.data.LogRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Today's challenge: the saved [entry] when there is one, otherwise the picked [idea]. */
data class TodayChallenge(val entry: ChallengeEntry?, val idea: ChallengeIdea?) {
    val done: Boolean get() = entry?.done == true

    /** Tells one challenge from another, whatever language it is shown in. */
    val key: Any? get() = entry?.let { it.ideaId ?: it.text } ?: idea?.id

    fun text(lang: Lang): String = entry?.text ?: idea?.let { if (lang == Lang.AR) it.ar else it.en }.orEmpty()

    /** The idea behind the challenge, for its type label; null for an own or skill-step challenge. */
    val type get() = (entry?.ideaId?.let { id -> app.dailylife.core.grow.ChallengeIdeas.all.firstOrNull { it.id == id } } ?: idea)?.type
}

private const val RECENT_DAYS = 30L

/** The one place both tabs derive the challenge from, so they cannot drift apart. */
fun resolveChallenge(date: LocalDate, challenges: List<ChallengeEntry>, skip: Int): TodayChallenge {
    val entry = challenges.firstOrNull { it.date == date }
    if (entry != null) return TodayChallenge(entry, null)
    val recent = challenges
        .filter { it.done && !it.date.isBefore(date.minusDays(RECENT_DAYS)) }
        .mapNotNull { it.ideaId }.toSet()
    return TodayChallenge(null, ChallengePicker.forDate(date, recent, skip))
}

/** Finishes today's challenge: a saved entry is copied with done=true, otherwise the picked idea is saved. */
suspend fun markChallengeDone(logs: LogRepository, date: LocalDate, lang: Lang, c: TodayChallenge, note: String?) {
    val base = c.entry ?: c.idea?.let { ChallengeEntry(date, it.id, null, c.text(lang), done = false) } ?: return
    logs.saveChallenge(base.copy(done = true, note = note?.trim() ?: base.note))
}

fun formatCountdown(d: Duration): String = String.format(Locale.getDefault(), "%d:%02d", d.toMinutes(), d.seconds % 60)

/** Time left of the 15 minutes, or null when it has not been started. */
fun challengeRemaining(startedAt: Instant?, now: Instant): Duration? = startedAt?.let {
    (Duration.ofMinutes(CHALLENGE_MINUTES) - Duration.between(it, now)).coerceAtLeast(Duration.ZERO)
}

/**
 * The skip count and the start instant of today's challenge, shared by Today and Grow. Not persisted.
 * Both belong to one date: asking about another date sees nothing, and the first change on a new date starts clean.
 */
class ChallengeSession(private val clock: Clock) {
    data class State(val date: LocalDate? = null, val skip: Int = 0, val startedAt: Instant? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun skip(date: LocalDate): Int = _state.value.takeIf { it.date == date }?.skip ?: 0

    fun startedAt(date: LocalDate): Instant? = _state.value.takeIf { it.date == date }?.startedAt

    fun another(date: LocalDate) = update(date) { it.copy(skip = it.skip + 1) }

    /** Starts the countdown from the injected clock. */
    fun start(date: LocalDate) = update(date) { it.copy(startedAt = clock.instant()) }

    /** The challenge was swapped: the countdown stops. */
    fun resetStart(date: LocalDate) = update(date) { it.copy(startedAt = null) }

    private fun update(date: LocalDate, change: (State) -> State) {
        _state.value = change(_state.value.takeIf { it.date == date } ?: State(date))
    }
}
