package app.dailylife.grow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.grow.ChallengeIdea
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.PracticeEntry
import app.dailylife.data.LibraryRepository
import app.dailylife.data.LogRepository
import app.dailylife.data.SettingsStore
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val CHALLENGE_MINUTES = 15L
const val MAX_SKILL_STEPS = 20
private const val RECENT_DAYS = 30L
private const val HISTORY_DAYS = 60L

/** What the Grow screens show. [idea] is the suggestion; it is null once today has a saved [entry]. */
data class GrowUi(
    val date: LocalDate,
    val lang: Lang,
    val now: Instant,
    val idea: ChallengeIdea?,
    val entry: ChallengeEntry?,
    val startedAt: Instant?,
    val doneThisMonth: Int,
    val skills: List<Skill>,
    /** Newest first, the last 60 days only. */
    val history: List<ChallengeEntry>,
) {
    val todayDone: Boolean get() = entry?.done == true

    /** Time left on the 15-minute countdown; null until it is started. */
    val remaining: Duration?
        get() = startedAt?.let {
            (Duration.ofMinutes(CHALLENGE_MINUTES) - Duration.between(it, now)).coerceAtLeast(Duration.ZERO)
        }
}

class GrowViewModel(
    private val library: LibraryRepository,
    private val logs: LogRepository,
    settings: SettingsStore,
    private val clock: Clock,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    // The skip count and the start instant belong to one day; they live in the saved state, not the database.
    private val skipState = MutableStateFlow(Pair(saved.get<String>(SKIP_DATE), saved.get<Int>(SKIP) ?: 0))
    private val startedMillis = MutableStateFlow(saved.get<Long>(STARTED))
    private val instant = MutableStateFlow(clock.instant())

    /** Called by the screen about once a second so the countdown follows the clock. */
    fun tick() { instant.value = clock.instant() }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<GrowUi?> = settings.settings.flatMapLatest { s ->
        val zone = s.place?.zone ?: clock.zone
        instant.map { ZonedDateTime.ofInstant(it, zone).toLocalDate() }.distinctUntilChanged().flatMapLatest { date ->
            val log = logs.logs(date.minusDays(HISTORY_DAYS - 1), date)
            combine(log, library.skills, skipState, startedMillis, instant) { l, skills, skip, started, now ->
                val today = l.challenges.firstOrNull { it.date == date }
                val recent = l.challenges
                    .filter { it.done && !it.date.isBefore(date.minusDays(RECENT_DAYS)) }
                    .mapNotNull { it.ideaId }.toSet()
                val skipped = if (skip.first == date.toString()) skip.second else 0
                val startedAt = started?.let(Instant::ofEpochMilli)
                    ?.takeIf { ZonedDateTime.ofInstant(it, zone).toLocalDate() == date }
                GrowUi(
                    date = date, lang = s.lang, now = now,
                    idea = if (today == null) ChallengePicker.forDate(date, recent, skipped) else null,
                    entry = today, startedAt = startedAt,
                    doneThisMonth = l.challenges.count { it.done && it.date.year == date.year && it.date.month == date.month },
                    skills = skills,
                    history = l.challenges.sortedByDescending { it.date },
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val ui: GrowUi? get() = state.value

    /** "Another idea": the next suggestion for today. */
    fun anotherIdea() {
        val u = ui ?: return
        if (u.entry != null) return
        val next = (if (skipState.value.first == u.date.toString()) skipState.value.second else 0) + 1
        saved[SKIP_DATE] = u.date.toString()
        saved[SKIP] = next
        skipState.value = u.date.toString() to next
    }

    /** Starts the 15:00 countdown from now; the start instant is kept, so the countdown does not drift. */
    fun startChallenge() {
        val now = clock.instant()
        saved[STARTED] = now.toEpochMilli()
        startedMillis.value = now.toEpochMilli()
        instant.value = now
    }

    /** Marks today's challenge done with [note]; works for the suggestion and for an entry saved earlier. */
    fun finishChallenge(note: String) {
        val u = ui ?: return
        val base = u.entry ?: u.idea?.let { ChallengeEntry(u.date, it.id, null, ideaText(it, u.lang), done = false) } ?: return
        viewModelScope.launch { logs.saveChallenge(base.copy(done = true, note = note.trim())) }
    }

    /** "Write my own": typed text becomes today's challenge. Blank text is ignored. */
    fun saveOwnChallenge(text: String) {
        val u = ui ?: return
        val t = text.trim()
        if (t.isEmpty() || u.todayDone) return
        viewModelScope.launch { logs.saveChallenge(ChallengeEntry(u.date, null, null, t, done = false)) }
    }

    fun addSkill(name: String, steps: List<String>) {
        val n = name.trim()
        val titles = steps.map { it.trim() }.filter { it.isNotEmpty() }
        if (n.isEmpty() || titles.isEmpty() || titles.size > MAX_SKILL_STEPS) return
        viewModelScope.launch {
            library.saveSkill(Skill(newId(), n, titles.map { SkillStep(newId(), it) }))
        }
    }

    /** Logs practice for today; minutes must be positive. */
    fun practise(skill: Skill, step: SkillStep, minutes: Int, note: String) {
        val u = ui ?: return
        if (minutes <= 0) return
        viewModelScope.launch { logs.addPractice(PracticeEntry(u.date, skill.id, step.id, minutes, note.trim())) }
    }

    fun completeStep(skill: Skill, step: SkillStep) {
        viewModelScope.launch { library.saveSkill(skill.complete(step.id)) }
    }

    /** Makes the step today's challenge, unless today already has a done one. */
    fun useStepAsChallenge(step: SkillStep) {
        val u = ui ?: return
        if (u.todayDone) return
        viewModelScope.launch { logs.saveChallenge(ChallengeEntry(u.date, null, step.id, step.title, done = false)) }
    }

    private fun ideaText(i: ChallengeIdea, lang: Lang) = if (lang == Lang.AR) i.ar else i.en

    private companion object {
        const val SKIP_DATE = "skip_date"
        const val SKIP = "skip"
        const val STARTED = "started_at"
    }
}
