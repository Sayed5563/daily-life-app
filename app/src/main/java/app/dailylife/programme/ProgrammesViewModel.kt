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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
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
    /** Today's saved note and photo, for the note prompt; null before or after the run's days. */
    val todayNote: String? = null,
    val todayPhoto: String? = null,
)

/** One finished or stopped run, for the badges card and the history list. */
data class HistoryItem(
    val run: Run,
    val doneCount: Int,
    val earned: Boolean,
    /** The last day the run counted: its final day when finished, the stop day when stopped. */
    val endDate: LocalDate,
)

data class ProgrammesUi(
    val active: List<ActiveCard>,
    val library: List<Programme>,
    /** Topics present in the library, in the fixed order. */
    val topics: List<Topic>,
)

/** The answer to a start request. [FAILED] is neither a refusal nor a success: something went wrong, nothing was started. */
enum class StartOutcome { OK, LIMIT_REACHED, ALREADY_ACTIVE, FAILED }

internal fun StartCheck.toOutcome(): StartOutcome = when (this) {
    StartCheck.OK -> StartOutcome.OK
    StartCheck.LIMIT_REACHED -> StartOutcome.LIMIT_REACHED
    StartCheck.ALREADY_ACTIVE -> StartOutcome.ALREADY_ACTIVE
}

class ProgrammesViewModel(
    private val repo: ProgrammeRepository,
    private val library: LibraryStore,
    private val clock: Clock,
    val photos: PhotoStore,
) : ViewModel() {
    private val tick = MutableStateFlow(0)

    /**
     * Recomputes day numbers from the clock and finishes every run whose last day has passed; call when the app or a
     * screen comes back to the front. Finished runs then show up in [pendingFinish].
     */
    fun refresh() {
        tick.value++
        finishDue()
    }

    /**
     * Finishes due runs, then re-reads the runs from the database. The re-read matters: a change made before a flow's
     * first read has settled can be missed by it, and the finish screen must not depend on that timing.
     */
    private fun finishDue() {
        viewModelScope.launch {
            repo.finishDue()
            tick.value++
        }
    }

    /** Every run, read afresh each time [tick] changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val runs: Flow<List<Run>> = tick.flatMapLatest { repo.runs() }

    init {
        finishDue()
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

    val ui: StateFlow<ProgrammesUi> = combine(runs.map { list -> list.filter { it.state == RunState.ACTIVE } }, library.programmes, tick) { runs, programmes, _ ->
        val today = ProgrammeRules.programmeDate(ZonedDateTime.now(clock))
        val cards = runs.sortedBy { it.start }.map { run ->
            val p = run.programme
            val doneDays = run.days.values.filter { it.done }.map { it.day }.toSet()
            val progress = ProgrammeRules.progress(p.days, run.start, doneDays, today)
            val showTask = !progress.notStarted && !progress.over
            val record = if (showTask) run.days[progress.day] else null
            ActiveCard(
                runId = run.id,
                programme = p,
                level = run.level,
                progress = progress,
                task = if (showTask) ProgrammeRules.task(p, run.level, progress.day).first else null,
                dots = dots(p.days, doneDays, progress),
                todayNote = record?.note,
                todayPhoto = record?.photo,
            )
        }
        ProgrammesUi(cards, programmes, Topic.values().filter { t -> programmes.any { it.topic == t } })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgrammesUi(emptyList(), library.programmes.value, emptyList()))

    /** Finished and stopped runs, newest first. Runs are never deleted, so this only grows. */
    val history: StateFlow<List<HistoryItem>> = runs.map { runs ->
        runs.filter { it.state != RunState.ACTIVE }.sortedWith(compareByDescending<Run> { it.start }.thenByDescending { it.id }).map { r ->
            val p = r.programme
            val done = r.days.values.count { it.done && it.day in 1..p.days }
            val last = if (r.state == RunState.FINISHED) p.days else (r.stoppedDay ?: 0).coerceAtLeast(1)
            HistoryItem(r, done, r.state == RunState.FINISHED && done >= ProgrammeRules.badgeNeeded(p.days), r.start.plusDays((last - 1).toLong()))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * The run whose Finished screen should open next: any finished run not yet seen, oldest first (not only the ones
     * the latest [refresh] just finished). Null when there is none. The Finished screen marks a run seen.
     */
    val pendingFinish: StateFlow<String?> = runs.map { runs ->
        runs.filter { it.state == RunState.FINISHED && !it.finishSeen }.minWithOrNull(compareBy<Run> { it.start }.thenBy { it.id })?.id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Starts a run and waits for the repository's answer: [StartOutcome.OK] only if the run now exists. The repository
     * checks the limit and duplicates inside its transaction, so this never trusts the screen's older state.
     * An id the library does not know starts nothing and answers [StartOutcome.LIMIT_REACHED]. Any other failure
     * answers [StartOutcome.FAILED]. Once begun, the start and its reminder planning finish even if the screen is left.
     */
    suspend fun start(id: String, level: Level, today: Boolean, reminder: LocalTime?): StartOutcome {
        val p = library.programme(id) ?: return StartOutcome.LIMIT_REACHED
        return try {
            withContext(NonCancellable) { repo.start(p, level, today, reminder) }.fold(
                { StartOutcome.OK },
                { (it as? StartRefused)?.check?.toOutcome() ?: StartOutcome.FAILED },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ProgrammesViewModel", "Starting programme $id failed", e)
            StartOutcome.FAILED
        }
    }

    fun setDone(runId: String, done: Boolean) {
        viewModelScope.launch { repo.setDone(runId, done) }
    }

    /** Saves today's note and photo, deleting a photo that was replaced or removed. */
    fun saveNote(runId: String, note: String?, photo: String?) {
        val old = ui.value.active.firstOrNull { it.runId == runId }?.todayPhoto
        viewModelScope.launch {
            repo.saveNote(runId, note?.trim()?.ifEmpty { null }, photo)
            if (old != null && old != photo) photos.delete(old)
        }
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
