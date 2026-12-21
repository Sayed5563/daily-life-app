package app.dailylife.grow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.PracticeEntry
import app.dailylife.data.LibraryRepository
import app.dailylife.data.LogRepository
import app.dailylife.data.SettingsStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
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
private const val HISTORY_DAYS = 60L

/** What the Grow screens show. [idea] is the suggestion; it is null once today has a saved [entry]. */
data class GrowUi(
    val date: LocalDate,
    val lang: Lang,
    val now: Instant,
    val challenge: TodayChallenge,
    val startedAt: Instant?,
    /** Counted from the 60-day history window; fine for a month, but it would break if the window shrank below 31 days. */
    val doneThisMonth: Int,
    val skills: List<Skill>,
    /** Newest first, the last 60 days only. */
    val history: List<ChallengeEntry>,
) {
    val entry: ChallengeEntry? get() = challenge.entry
    val todayDone: Boolean get() = challenge.done

    /** Time left on the 15-minute countdown; null until it is started. */
    val remaining get() = challengeRemaining(startedAt, now)
}

class GrowViewModel(
    private val library: LibraryRepository,
    private val logs: LogRepository,
    settings: SettingsStore,
    private val clock: Clock,
    private val session: ChallengeSession,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val instant = MutableStateFlow(clock.instant())

    /** Called by the screen about once a second so the countdown follows the clock. */
    fun tick() { instant.value = clock.instant() }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<GrowUi?> = settings.settings.map { it.place?.zone ?: clock.zone }.distinctUntilChanged().flatMapLatest { zone ->
        instant.map { ZonedDateTime.ofInstant(it, zone).toLocalDate() }.distinctUntilChanged().flatMapLatest { date ->
            val log = logs.logs(date.minusDays(HISTORY_DAYS - 1), date)
            combine(log, library.skills, session.state, instant) { l, skills, _, now ->
                GrowUi(
                    date = date, lang = Lang.EN, now = now,
                    challenge = resolveChallenge(date, l.challenges, session.skip(date)),
                    startedAt = session.startedAt(date),
                    doneThisMonth = l.challenges.count { it.done && it.date.year == date.year && it.date.month == date.month },
                    skills = skills,
                    history = l.challenges.sortedByDescending { it.date },
                )
            }
        }
    // The language is applied last: a switch only re-labels what is already there.
    }.combine(settings.settings.map { it.lang }.distinctUntilChanged()) { u, lang -> u.copy(lang = lang) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val ui: GrowUi? get() = state.value

    /** "Another idea": the next suggestion for today. */
    fun anotherIdea() {
        val u = ui ?: return
        if (u.entry == null) session.another(u.date)
    }

    /** Starts the 15:00 countdown from now; the start instant is kept, so the countdown does not drift. */
    fun startChallenge() {
        val u = ui ?: return
        session.start(u.date)
        instant.value = clock.instant()
    }

    /** Marks today's challenge done with [note]; a saved entry is kept, only marked done. */
    fun finishChallenge(note: String) {
        val u = ui ?: return
        viewModelScope.launch { markChallengeDone(logs, u.date, u.lang, u.challenge, note) }
    }

    /** "Write my own": typed text becomes today's challenge. Blank text is ignored. */
    fun saveOwnChallenge(text: String) {
        val u = ui ?: return
        val t = text.trim()
        if (t.isEmpty() || u.todayDone) return
        viewModelScope.launch {
            logs.saveChallenge(ChallengeEntry(u.date, null, null, t, done = false))
            session.resetStart(u.date)
        }
    }

    /** A deleted skill and where it sat, enough to put it back exactly. */
    class DeletedSkill(val skill: Skill, val slot: Long?)

    /** Deletes a skill at once. The screen shows "Deleted · Undo"; [restoreSkill] is the Undo. */
    suspend fun deleteSkill(skill: Skill): DeletedSkill? {
        // Already gone (a second tap): nothing to delete, nothing to undo.
        val slot = library.slotOf(skill.id) ?: return null
        library.deleteSkill(skill.id)
        return DeletedSkill(skill, slot)
    }

    suspend fun restoreSkill(deleted: DeletedSkill) = library.restoreSkill(deleted.skill, deleted.slot)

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
        viewModelScope.launch {
            logs.saveChallenge(ChallengeEntry(u.date, null, step.id, step.title, done = false))
            session.resetStart(u.date)
        }
    }
}
