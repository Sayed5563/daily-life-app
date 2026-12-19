package app.dailylife.programme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.StartCheck
import app.dailylife.core.programme.Text
import app.dailylife.core.programme.Topic
import java.time.Clock
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How one day shows in the dot strip. */
enum class DotState { DONE, MISSED, TODAY, FUTURE }

/** One active run, ready to draw. [task] is null before the run begins and after its last day. */
data class ActiveCard(
    val runId: String,
    val programme: Programme,
    val level: Level,
    val progress: ProgrammeRules.Progress,
    val task: Text?,
    val dots: List<DotState>,
)

data class ProgrammesUi(
    val active: List<ActiveCard>,
    val library: List<Programme>,
    /** Topics present in the library, in the fixed order. */
    val topics: List<Topic>,
)

class ProgrammesViewModel(
    private val repo: ProgrammeRepository,
    private val library: LibraryStore,
    private val clock: Clock,
) : ViewModel() {
    val ui: StateFlow<ProgrammesUi> = combine(repo.active(), library.programmes) { runs, programmes ->
        val today = ProgrammeRules.programmeDate(ZonedDateTime.now(clock))
        val cards = runs.sortedBy { it.start }.map { run ->
            val p = run.programme
            val doneDays = run.days.values.filter { it.done }.map { it.day }.toSet()
            val progress = ProgrammeRules.progress(p.days, run.start, doneDays, today)
            val showTask = !progress.notStarted && !progress.over
            ActiveCard(
                runId = run.id,
                programme = p,
                level = run.level,
                progress = progress,
                task = if (showTask) ProgrammeRules.task(p, run.level, progress.day).first else null,
                dots = dots(p.days, doneDays, progress),
            )
        }
        ProgrammesUi(cards, programmes, Topic.values().filter { t -> programmes.any { it.topic == t } })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgrammesUi(emptyList(), library.programmes.value, emptyList()))

    /**
     * Starts a run and returns the pre-check; the repository repeats it inside its transaction, so a refusal
     * there is dropped. An id the library does not know starts nothing and answers [StartCheck.LIMIT_REACHED].
     */
    fun start(id: String, level: Level, today: Boolean, reminder: LocalTime?): StartCheck {
        val p = library.programme(id) ?: return StartCheck.LIMIT_REACHED
        val check = ProgrammeRules.canStart(id, ui.value.active.map { it.programme.id })
        if (check == StartCheck.OK) viewModelScope.launch { repo.start(p, level, today, reminder) }
        return check
    }

    fun setDone(runId: String, done: Boolean) {
        viewModelScope.launch { repo.setDone(runId, done) }
    }

    private fun dots(days: Int, doneDays: Set<Int>, p: ProgrammeRules.Progress): List<DotState> =
        (1..days).map { d ->
            when {
                d in doneDays -> DotState.DONE
                p.notStarted -> DotState.FUTURE
                d < p.day -> DotState.MISSED
                d == p.day -> DotState.TODAY
                else -> DotState.FUTURE
            }
        }
}
