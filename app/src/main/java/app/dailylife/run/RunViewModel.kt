package app.dailylife.run

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.Flow
import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.run.RunAdvice
import app.dailylife.core.run.RunProgress
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.RunStats
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.run.runStats
import app.dailylife.core.settings.Feature
import app.dailylife.core.train.Felt
import app.dailylife.core.train.RunFeel
import app.dailylife.core.train.StartPoint
import app.dailylife.core.train.TrainLog
import app.dailylife.core.train.Workout
import app.dailylife.core.train.beforeLong
import app.dailylife.core.train.runFeel
import app.dailylife.core.train.trainDay
import app.dailylife.data.SettingsStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RunsFile {
    data object Busy : RunsFile
    data object Saved : RunsFile
    data object Failed : RunsFile
    data class Added(val what: RunsAdded) : RunsFile
}

/** Everything the running pages show. */
data class RunUi(val state: RunState, val runs: List<RunRecord>, val today: LocalDate, val workouts: Boolean = true) {
    val progress: RunProgress = state.progress
    val lastRun: LocalDate? = runs.filter { it.isRun }.maxOfOrNull { it.day }
    val lastAt: Long get() = runs.filter { it.isRun }.maxOfOrNull { it.at } ?: 0
    val next: RunSession? get() = progress.next
    val nextDate: LocalDate = progress.nextDate(today, lastRun)
    val advice: RunAdvice = progress.advice(runs, today, state.choices.start.date)
    val strength: RunSession? = progress.strength(runs, today)
    val stats: RunStats = runStats(runs, today)
    private val ahead = progress.ahead(today, lastRun).take(20).toList()
    val workout: Workout = if (state.choices.train.gym) Workout.GYM else TrainLog.next(runs)
    /** Few exercises at the gym, so always three. */
    val rounds: Int = if (workout == Workout.GYM) 3 else TrainLog.rounds(runs, today)
    val trainDate: LocalDate = trainDay(today, ahead, runs)
    val longTomorrow: Boolean = beforeLong(today, ahead)
    val trainedToday: Boolean get() = today in TrainLog.days(runs)
    /** Whether there is anything to ask about where to begin. */
    val asksStart: Boolean get() = !state.usesMarathon || workouts
    /** The week to go on with, when the last runs were too easy; only in the starter plan. */
    val jumpTo: Int?
    /** The last runs were too hard, and there is a week to go back to. */
    val tooHard: Boolean
    init {
        val week = next?.week
        val feel = if (week == null || advice == RunAdvice.BACK_ONE || advice == RunAdvice.BACK_TWO) null else runFeel(runs, state.choices.start.seen)
        jumpTo = if (feel == RunFeel.TOO_EASY && !state.usesMarathon) StarterPlan.harder(week!!) else null
        tooHard = feel == RunFeel.TOO_HARD && week!! > state.plan.weeks.first().number
    }
    val doneToday: RunRecord? get() = runs.firstOrNull { it.isRun && it.day == today }
}

class RunViewModel(private val repo: RunRepository, private val live: RunLive, settings: SettingsStore, private val clock: Clock, around: Flow<RunAround?> = flowOf(null), private val training: TrainLive) : ViewModel() {
    private val instant = MutableStateFlow(clock.instant())

    /** Null until it is read. */
    val ui: StateFlow<RunUi?> = combine(repo.state, repo.runs, instant, settings.settings) { state, runs, at, s ->
        RunUi(state, runs, at.atZone(s.place?.zone ?: clock.zone).toLocalDate(), s.shows(Feature.WORKOUTS))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Today's run beside today's prayers and meals. */
    val fit: StateFlow<RunFit?> = combine(ui, around, instant) { ui, around, at -> ui?.let { around?.fit(it, at) } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val active: StateFlow<ActiveRun?> = live.state

    /** The workout that is going on. */
    val workout: StateFlow<ActiveWorkout?> = training.state

    fun startWorkout() {
        val u = ui.value ?: return
        val t = u.state.choices.train
        if (live.state.value == null) training.start(u.workout, u.rounds, t.known, t.noRow)
    }

    fun train(what: TrainLive.() -> Unit) = training.what()

    fun saveWorkout(felt: Felt, onSaved: () -> Unit) = viewModelScope.launch {
        val w = training.state.value?.takeIf { it.ended }?.workout ?: return@launch
        val u = ui.first { it != null }!!
        repo.finish(w, felt, u.today, u.strength)
        training.clear()
        onSaved()
    }

    fun gym(onDone: (RunRecord) -> Unit) = viewModelScope.launch { ui.value?.let { onDone(repo.gym(it.today, it.strength)) } }

    private val _file = MutableStateFlow<RunsFile?>(null)
    val file: StateFlow<RunsFile?> = _file

    fun tick() { instant.value = clock.instant() }

    fun start(session: RunSession) {
        val state = ui.value?.state ?: return
        live.start(session, session.steps.map { state.plan.pace(state.goal, it.kind) })
    }

    fun pause() = live.pause()
    fun resume() = live.resume()
    fun nextStep() = live.nextStep()
    fun end() = live.end()
    fun goOn() = live.goOn()
    fun throwAway() = live.clear()

    /** The run leaves its own file only once it is in the list. */
    fun save(km: Double?, effort: Int?, onSaved: () -> Unit) = viewModelScope.launch {
        val run = live.state.value?.takeIf { it.ended }?.run ?: return@launch
        repo.finish(run, km, effort, ui.first { it != null }!!.today)
        live.clear()
        onSaved()
    }

    fun move(change: (RunProgress) -> RunProgress) = viewModelScope.launch { repo.move(change) }
    suspend fun back(to: RunChoices) = repo.change { it.choices.copy(starterAt = to.starterAt, marathonAt = to.marathonAt, date = to.date) }

    /** The plan and the exercises go on from [point]; what was done stays in the log. */
    fun beginAt(point: StartPoint) = viewModelScope.launch {
        val u = ui.first { it != null }!!
        repo.change { s ->
            s.choices.copy(
                starterAt = point.position ?: s.choices.starterAt, date = if (point.week == null) s.choices.date else null, train = s.choices.train.with(point.places),
                start = StartChoice(u.today.toString(), seen = u.lastAt),
            )
        }
    }
    fun startLater() = choose { it.copy(start = it.start.copy(later = true)) }
    fun undoStart(to: RunChoices) = choose { it.copy(starterAt = to.starterAt, marathonAt = to.marathonAt, date = to.date, train = to.train, start = to.start) }

    /** The answer to a plan that is too easy or too hard: to another place in it, or to stay. The same runs do not ask again. */
    fun settle(change: (RunProgress) -> RunProgress = { it }) = viewModelScope.launch {
        val at = ui.first { it != null }!!.lastAt
        repo.change { s -> s.with(change(s.progress)).let { it.copy(start = it.start.copy(seen = at)) } }
    }

    fun skip() = ui.value?.let { u -> move { it.skip(u.today, u.lastRun) } }
    fun choose(change: (RunChoices) -> RunChoices) = viewModelScope.launch { repo.change { change(it.choices) } }
    fun strengthDone(session: RunSession, onDone: (RunRecord) -> Unit) = viewModelScope.launch { ui.value?.let { onDone(repo.strengthDone(session, it.today)) } }
    fun delete(run: RunRecord) = viewModelScope.launch { repo.delete(run.id) }
    suspend fun remove(run: RunRecord) = repo.delete(run.id)
    suspend fun restore(run: RunRecord) = repo.restore(run)

    fun add(files: ContentResolver, uri: Uri) = work {
        val text = files.openInputStream(uri)!!.use { it.textUpTo(MAX_FILE) }
        RunsFile.Added(if (text == null) RunsAdded.Wrong else repo.add(text))
    }

    /** Saved only once it can be read back the same. */
    fun save(files: ContentResolver, uri: Uri) = work {
        val text = repo.save()
        files.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
        check(files.openInputStream(uri)!!.use { it.textUpTo(MAX_FILE) } == text)
        RunsFile.Saved
    }

    private fun work(job: suspend () -> RunsFile) {
        if (_file.value == RunsFile.Busy) return
        _file.value = RunsFile.Busy
        viewModelScope.launch { _file.value = withContext(Dispatchers.IO) { runCatching { job() }.getOrDefault(RunsFile.Failed) } }
    }

    private companion object { const val MAX_FILE = 20 * 1024 * 1024 }
}

/** Null when it is longer than [max]. */
internal fun InputStream.textUpTo(max: Int): String? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray().decodeToString()
        out.write(buffer, 0, n)
        if (out.size() > max) return null
    }
}
