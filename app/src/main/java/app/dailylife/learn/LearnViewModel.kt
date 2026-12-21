package app.dailylife.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.plan.PathPick
import app.dailylife.core.learn.LearnRules
import app.dailylife.core.learn.Lesson
import app.dailylife.core.learn.LessonProgress
import app.dailylife.core.learn.LessonStatus
import app.dailylife.core.learn.ReviewItem
import app.dailylife.core.learn.TodayPick
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.Text
import app.dailylife.ui.theme.Area
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One path on the home screen. [next] is its first lesson that is not done; [status] is that lesson's status. */
data class PathRow(val path: LearnPath, val done: Int, val next: Lesson?, val status: LessonStatus?, val finished: Boolean)

/** One path page: a status per lesson and the best score of each lesson done. */
data class PathDetail(val path: LearnPath, val statuses: List<LessonStatus>, val scores: Map<String, Int>)

/** A finished path's medal. A path that left the library keeps its medal, titled by its id. */
data class LearnBadge(val pathId: String, val title: Text, val date: LocalDate, val area: Area)

data class LessonDone(val path: LearnPath, val lesson: Lesson, val score: Int)

data class LearnHomeUi(
    val today: LocalDate,
    val streak: Int,
    val pick: TodayPick,
    /** The lesson finished today, for the "Done for today" state. */
    val lastDone: LessonDone?,
    /** Already limited to 5 and filtered to questions that still exist. */
    val dueReviews: List<ReviewItem>,
    val started: List<PathRow>,
    val notStarted: List<PathRow>,
    val finished: List<PathRow>,
)

/** One for the whole app, like the programmes view model. */
class LearnViewModel(
    private val library: LearnLibrary,
    private val repo: LearnRepository,
    private val clock: Clock,
    /** The path picked in "Make it mine". */
    pathPick: Flow<PathPick?> = flowOf(null),
) : ViewModel() {
    private val tick = MutableStateFlow(0)

    /** The lesson saved last in this session, so "Done for today" shows it rather than the last one in topic order. */
    @Volatile private var lastFinished: Pair<String, String>? = null

    /** Recomputes the day from the clock; call on resume and when the programme day turns over. */
    fun refreshDay() {
        tick.value++
    }

    private fun today(): LocalDate = ProgrammeRules.programmeDate(ZonedDateTime.now(clock))

    init {
        viewModelScope.launch {
            // Review items of questions that left the library are dropped. Never with an empty library:
            // that would wipe every review (the library may simply not have loaded).
            library.paths.collect { paths -> if (paths.isNotEmpty()) repo.dropMissing(paths) }
        }
        viewModelScope.launch {
            while (true) {
                val now = ZonedDateTime.now(clock)
                var next = now.toLocalDate().atTime(ProgrammeRules.DAY_CUTOFF_HOUR, 0).atZone(now.zone)
                if (!next.isAfter(now)) next = next.plusDays(1)
                delay(Duration.between(now, next).toMillis() + 1000)
                refreshDay()
            }
        }
    }

    val ui: StateFlow<LearnHomeUi?> = combine(
        library.paths, repo.progress, repo.reviews, repo.days, combine(pathPick, tick) { pick, _ -> pick },
    ) { paths, progress, reviews, days, pick ->
        build(paths, progress, reviews, days, today(), pick)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Newest first, like the programme badges. */
    val badges: StateFlow<List<LearnBadge>> = combine(library.paths, repo.pathsDone) { paths, done ->
        done.map { (id, date) ->
            val path = paths.firstOrNull { it.id == id }
            LearnBadge(id, path?.title ?: Text(id, id), date, path?.areaOf() ?: Area.CYAN)
        }.sortedWith(compareByDescending<LearnBadge> { it.date }.thenBy { it.pathId })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The path page's data; null when the path is not in the library. */
    fun detail(pathId: String): Flow<PathDetail?> = combine(library.paths, repo.progress, tick) { paths, progress, _ ->
        val path = paths.firstOrNull { it.id == pathId } ?: return@combine null
        val own = progress[pathId].orEmpty()
        PathDetail(path, LearnRules.statuses(path, own, today()), own.mapValues { it.value.bestScore })
    }

    private fun build(
        paths: List<LearnPath>,
        progress: Map<String, Map<String, LessonProgress>>,
        reviews: List<ReviewItem>,
        days: Set<LocalDate>,
        today: LocalDate,
        picked: PathPick?,
    ): LearnHomeUi {
        val rows = paths.map { p ->
            val own = progress[p.id].orEmpty()
            val statuses = LearnRules.statuses(p, own, today)
            val index = statuses.indexOfFirst { it == LessonStatus.OPEN || it == LessonStatus.WAITING }
            PathRow(p, LearnRules.doneCount(p, own), p.lessons.getOrNull(index), statuses.getOrNull(index), LearnRules.isFinished(p, own))
        }
        val known = paths.flatMap { p -> p.lessons.flatMap { l -> l.quiz.map { it.id } } }.toSet()
        val doneToday = paths.flatMap { p ->
            p.lessons.mapNotNull { l ->
                progress[p.id]?.get(l.id)?.takeIf { it.firstDone == today }?.let { LessonDone(p, l, it.bestScore) }
            }
        }
        // Progress keeps dates, not times: the lesson saved last in this session wins, else the last in topic order.
        val recent = lastFinished
        val lastDone = doneToday.firstOrNull { recent != null && it.path.id == recent.first && it.lesson.id == recent.second }
            ?: doneToday.lastOrNull()
        return LearnHomeUi(
            today = today,
            streak = LearnRules.streak(days, today),
            pick = LearnRules.todayPick(paths, progress, today, picked),
            lastDone = lastDone,
            dueReviews = LearnRules.due(reviews.filter { it.questionId in known }, today),
            started = rows.filter { it.done > 0 && !it.finished },
            notStarted = rows.filter { it.done == 0 },
            finished = rows.filter { it.finished },
        )
    }

    /** Saves the finish under the programme day (a finish at 02:30 counts for the day before). A path or lesson no longer in the library saves nothing. */
    suspend fun finishLesson(pathId: String, lessonId: String, score: Int, wrongIds: List<String>) {
        val path = library.path(pathId) ?: return
        if (path.lessons.none { it.id == lessonId }) return
        val date = today()
        withContext(NonCancellable) { repo.finishLesson(path, lessonId, score, wrongIds, date) }
        lastFinished = pathId to lessonId
        refreshDay()
    }

    suspend fun answerReview(item: ReviewItem, right: Boolean) {
        val date = today()
        withContext(NonCancellable) { repo.answerReview(item, right, date) }
    }
}
