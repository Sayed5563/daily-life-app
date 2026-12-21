package app.dailylife.setup

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LearnRules
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Goal
import app.dailylife.core.plan.MakeItMine
import app.dailylife.core.plan.PathPick
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.StartCheck
import app.dailylife.data.SettingsStore
import app.dailylife.learn.LearnLibrary
import app.dailylife.learn.LearnRepository
import app.dailylife.programme.LibraryStore
import app.dailylife.programme.ProgrammeRepository
import app.dailylife.programme.RunState
import app.dailylife.programme.StartRefused
import java.time.Clock
import java.time.DayOfWeek
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The "Make it mine" answers and the plan they lead to, shared by first setup and the page in Me. Nothing is saved
 * before [save], so leaving half way changes nothing.
 */
class PlanMaker(
    private val settings: SettingsStore,
    private val runs: ProgrammeRepository,
    private val programmeLibrary: LibraryStore,
    private val learnLibrary: LearnLibrary,
    private val learn: LearnRepository,
    private val clock: Clock,
) {
    /** False until what is saved has been read; the page in Me waits for it. */
    var ready by mutableStateOf(false); private set

    var goals by mutableStateOf<List<Goal>>(emptyList()); private set
    var level by mutableStateOf<Level?>(null); private set
    var day by mutableStateOf(DayTemplate.STUDENT); private set
    var busy by mutableStateOf(MakeItMine.WORK_WEEK); private set
    /** The night lock the plan screen shows: the saved one, or the one just picked in setup. */
    var shownLock by mutableStateOf(NightLockSettings())

    /** The programme could not be started; the plan screen says so and Start can be pressed again. */
    var failed by mutableStateOf(false); private set

    private var savedWeek by mutableStateOf(MakeItMine.week(DayTemplate.STUDENT, MakeItMine.WORK_WEEK))
    private var weekChanged by mutableStateOf(false)
    private var active by mutableStateOf<Set<String>>(emptySet())
    private var finishedPaths by mutableStateOf<Set<String>>(emptySet())

    /** A choice made by hand on the plan screen; [id] null means "Not now". */
    private data class Choice(val id: String?)

    private var programmeChoice by mutableStateOf<Choice?>(null)
    private var pathChoice by mutableStateOf<Choice?>(null)

    suspend fun load() {
        val s = settings.settings.first()
        active = runs.runs().first().filter { it.state == RunState.ACTIVE }.map { it.programme.id }.toSet()
        val progress = learn.progress.first()
        finishedPaths = learnLibrary.paths.value.filter { LearnRules.isFinished(it, progress[it.id].orEmpty()) }.map { it.id }.toSet()
        // An answer tapped while this was loading stays.
        if (goals.isEmpty()) goals = s.goals
        if (level == null) level = s.level
        savedWeek = s.week
        if (!weekChanged) MakeItMine.answersFor(s.week).let { (d, b) -> day = d; busy = b }
        shownLock = s.lock
        ready = true
    }

    fun tapGoal(g: Goal) {
        goals = MakeItMine.toggle(goals, g)
        clearChoices()
    }

    fun skipGoals() {
        goals = emptyList()
        clearChoices()
    }

    private fun clearChoices() {
        programmeChoice = null
        pathChoice = null
        failed = false
    }

    fun chooseDay(t: DayTemplate) {
        day = t
        weekChanged = true
    }

    fun tapBusy(d: DayOfWeek) {
        busy = if (d in busy) busy - d else busy + d
        weekChanged = true
    }

    /** Skipping keeps the week that is saved. */
    fun skipWeek() {
        weekChanged = false
        MakeItMine.answersFor(savedWeek).let { (d, b) -> day = d; busy = b }
    }

    fun chooseLevel(l: Level) {
        level = l
    }

    fun skipLevel() {
        level = null
    }

    val levelOrEasy: Level get() = level ?: Level.EASY

    /** What the week will be. A week nobody touched stays exactly as saved, also one this page could not have made. */
    val week: Map<DayOfWeek, DayTemplate> get() = if (weekChanged) MakeItMine.week(day, busy) else savedWeek

    /** Three programmes are going already, so a new one cannot start. */
    val full: Boolean get() = ProgrammeRules.canStart("", active.toList()) == StartCheck.LIMIT_REACHED

    val programmeOptions: List<Programme> get() = programmeLibrary.programmes.value.filter { it.id !in active }
    val pathOptions: List<LearnPath> get() = LearnRules.sortPaths(learnLibrary.paths.value.filter { it.id !in finishedPaths })

    private val suggestion get() = MakeItMine.suggest(goals, active, finishedPaths)

    val programme: Programme? get() {
        if (full) return null
        val choice = programmeChoice
        val id = if (choice != null) choice.id else suggestion.programmeId
        return programmeOptions.firstOrNull { it.id == id }
    }

    val path: LearnPath? get() {
        val choice = pathChoice
        val id = if (choice != null) choice.id else suggestion.pathId
        return pathOptions.firstOrNull { it.id == id }
    }

    fun pickProgramme(id: String?) {
        programmeChoice = Choice(id)
        failed = false
    }

    fun pickPath(id: String?) {
        pathChoice = Choice(id)
    }

    /**
     * Saves the answers and the week; with [start] also starts the programme and puts the path first in Learn.
     * False when the programme could not start: then nothing is saved. A started save finishes even if the screen is left.
     */
    suspend fun save(start: Boolean): Boolean = withContext(NonCancellable) {
        failed = false
        val p = if (start) programme else null
        if (p != null && !begin(p)) {
            failed = true
            return@withContext false
        }
        val newWeek = week
        val pick = if (start) path?.let { PathPick(it.id, ProgrammeRules.programmeDate(ZonedDateTime.now(clock))) } else null
        settings.update { it.copy(goals = goals, level = level, week = newWeek, pathPick = pick ?: it.pathPick) }
        true
    }

    private suspend fun begin(p: Programme): Boolean = try {
        val today = ProgrammeRules.defaultStartsToday(ZonedDateTime.now(clock), p.nightly)
        runs.start(p, levelOrEasy, today, p.reminder).fold(
            { true },
            // Already going is what was asked for.
            { (it as? StartRefused)?.check == StartCheck.ALREADY_ACTIVE },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("PlanMaker", "Starting programme ${p.id} failed", e)
        false
    }
}
