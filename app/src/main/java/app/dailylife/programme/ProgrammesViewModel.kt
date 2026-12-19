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
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val tick = MutableStateFlow(0)

    /** Recomputes day numbers from the clock; call when the screen comes back to the front. */
    fun refresh() { tick.value++ }

    init {
        // Also recompute when the programme day turns over (04:00) while the screen is open.
        viewModelScope.launch {
            while (true) {
                val now = ZonedDateTime.now(clock)
                var next = now.toLocalDate().atTime(ProgrammeRules.DAY_CUTOFF_HOUR, 0).atZone(now.zone)
                if (!next.isAfter(now)) next = next.plusDays(1)
                delay(Duration.between(now, next).toMillis() + 1000)
                refresh()
            }
        }
    }

    val ui: StateFlow<ProgrammesUi> = combine(repo.active(), library.programmes, tick) { runs, programmes, _ ->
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
     * Starts a run and waits for the repository's answer: [StartCheck.OK] only if the run now exists. The repository
     * checks the limit and duplicates inside its transaction, so this never trusts the screen's older state.
     * An id the library does not know starts nothing and answers [StartCheck.LIMIT_REACHED].
     */
    suspend fun start(id: String, level: Level, today: Boolean, reminder: LocalTime?): StartCheck {
        val p = library.programme(id) ?: return StartCheck.LIMIT_REACHED
        return repo.start(p, level, today, reminder).fold({ StartCheck.OK }, { (it as? StartRefused)?.check ?: throw it })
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
