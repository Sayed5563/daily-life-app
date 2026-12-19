package app.dailylife.programme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.StartCheck
import app.dailylife.core.programme.Text
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One day on the calendar. */
data class CalendarCell(val day: Int, val state: DotState, val record: RunDay?)

/** Today's task, why and tip. */
data class TodayContent(val task: Text, val why: Text, val tip: Text)

/** [run] is null until the run has loaded (or if the id is unknown). */
data class ProgrammeUi(
    val run: Run? = null,
    val progress: ProgrammeRules.Progress? = null,
    val today: TodayContent? = null,
    val cells: List<CalendarCell> = emptyList(),
    /** Days with a tick, a note or a photo, in day order. */
    val notes: List<RunDay> = emptyList(),
    val doneCount: Int = 0,
    val noteCount: Int = 0,
    val earned: Boolean = false,
) {
    val loaded get() = run != null
}

class ProgrammeViewModel(
    private val runId: String,
    private val repo: ProgrammeRepository,
    private val library: LibraryStore,
    val photos: PhotoStore,
    private val clock: Clock,
) : ViewModel() {
    private val tick = MutableStateFlow(0)

    /** Recomputes the day from the clock and finishes the run if its last day has passed; call on resume. */
    fun refresh() {
        tick.value++
        viewModelScope.launch { repo.finishDue() }
    }

    init {
        viewModelScope.launch { repo.finishDue() }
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

    val ui: StateFlow<ProgrammeUi> = combine(repo.runs().map { list -> list.firstOrNull { it.id == runId } }, tick) { run, _ ->
        if (run == null) ProgrammeUi() else build(run)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProgrammeUi())

    private fun build(run: Run): ProgrammeUi {
        val p = run.programme
        val today = ProgrammeRules.programmeDate(ZonedDateTime.now(clock))
        val doneDays = run.days.values.filter { it.done }.map { it.day }.toSet()
        val progress = ProgrammeRules.progress(p.days, run.start, doneDays, today)
        // The last day a run counts: today while active, the day it was stopped, or the end once finished.
        val reached = when (run.state) {
            RunState.ACTIVE -> progress.day
            RunState.STOPPED -> run.stoppedDay ?: 0
            RunState.FINISHED -> p.days + 1
        }
        val cells = (1..p.days).map { d ->
            val state = when {
                d in doneDays -> DotState.DONE
                run.state == RunState.ACTIVE && d == progress.day -> DotState.TODAY
                d <= reached && run.state != RunState.ACTIVE || d < reached -> DotState.MISSED
                else -> DotState.FUTURE
            }
            CalendarCell(d, state, run.days[d])
        }
        val showToday = run.state == RunState.ACTIVE && !progress.notStarted && !progress.over
        val t = if (showToday) ProgrammeRules.task(p, run.level, progress.day) else null
        val notes = run.days.values.filter { it.done || it.note != null || it.photo != null }.sortedBy { it.day }
        val done = doneDays.count { it in 1..p.days }
        return ProgrammeUi(
            run = run,
            progress = progress,
            today = t?.let { TodayContent(it.first, it.second, it.third) },
            cells = cells,
            notes = notes,
            doneCount = done,
            noteCount = run.days.values.count { it.note != null || it.photo != null },
            earned = done >= ProgrammeRules.badgeNeeded(p.days),
        )
    }

    fun setDone(done: Boolean) {
        viewModelScope.launch { repo.setDone(runId, done) }
    }

    /** Saves today's note and photo, deleting a photo that was replaced or removed. */
    fun saveNote(note: String?, photo: String?) {
        val old = ui.value.run?.let { r ->
            ui.value.progress?.day?.let { r.days[it]?.photo }
        }
        viewModelScope.launch {
            repo.saveNote(runId, note?.trim()?.ifEmpty { null }, photo)
            if (old != null && old != photo) photos.delete(old)
        }
    }

    /** Ends the run early. A run already past its last day is finished first, so it is not recorded as stopped. */
    fun stop() {
        viewModelScope.launch {
            repo.finishDue()
            repo.stop(runId)
        }
    }

    fun markFinishSeen() {
        viewModelScope.launch { repo.markFinishSeen(runId) }
    }

    /** Saves a new reminder time for this run, or turns the reminder off with null. */
    fun setReminder(time: LocalTime?) {
        viewModelScope.launch { repo.setReminder(runId, time) }
    }

    /**
     * Starts the same programme again at the next level (or the same one after Hard), beginning today or tomorrow by the
     * usual rule, from the newest library version. If the programme is already running, answers
     * [StartOutcome.ALREADY_ACTIVE] with that run's id; on success the id is the new run's. Otherwise the id is null.
     */
    suspend fun startNext(): Pair<StartOutcome, String?> {
        val run = ui.value.run ?: return StartOutcome.LIMIT_REACHED to null
        val level: Level = ProgrammeRules.nextLevel(run.level) ?: run.level
        val startsToday = ProgrammeRules.defaultStartsToday(ZonedDateTime.now(clock), run.programme.nightly)
        val programme = library.programme(run.programme.id) ?: run.programme
        return try {
            withContext(NonCancellable) { repo.start(programme, level, startsToday, run.reminder) }.fold(
                { StartOutcome.OK to it.id },
                {
                    when ((it as? StartRefused)?.check) {
                        null -> StartOutcome.FAILED to null
                        StartCheck.ALREADY_ACTIVE ->
                            StartOutcome.ALREADY_ACTIVE to repo.active().first().firstOrNull { r -> r.programme.id == programme.id }?.id
                        else -> StartOutcome.LIMIT_REACHED to null
                    }
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ProgrammeViewModel", "Starting the next level failed", e)
            StartOutcome.FAILED to null
        }
    }
}
