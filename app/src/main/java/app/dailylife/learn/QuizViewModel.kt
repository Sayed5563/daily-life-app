package app.dailylife.learn

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.learn.LearnRules
import app.dailylife.core.learn.Question
import app.dailylife.core.programme.ProgrammeRules
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface QuizMode {
    data class Lesson(val pathId: String, val lessonId: String) : QuizMode
    data object Review : QuizMode
}

/**
 * [picked] and [order] are display positions: option `order[i]` of the question is shown i-th.
 * [results] has one entry per answered question, in order.
 */
data class QuizUi(
    val index: Int,
    val total: Int,
    val question: Question,
    val order: List<Int>,
    val picked: Int?,
    val results: List<Boolean>,
    val finished: Boolean,
    val score: Int,
)

/**
 * One quiz: a lesson's three questions, or the due review questions. Everything that changes (index, answer,
 * results, finished, the day the order was drawn, the review question ids) lives in [saved], so a rotation or
 * process death resumes the same quiz. A lesson is saved once, when the last "next" is pressed; a review
 * answer is saved at once.
 */
class QuizViewModel(
    private val mode: QuizMode,
    private val learn: LearnViewModel,
    private val library: LearnLibrary,
    private val clock: Clock,
    private val saved: SavedStateHandle,
) : ViewModel() {
    /** The questions, with where each came from (a review needs its path and lesson). */
    private class Entry(val pathId: String, val lessonId: String, val question: Question)

    private val date: LocalDate = LocalDate.ofEpochDay(
        saved.get<Long>(DATE) ?: ProgrammeRules.programmeDate(ZonedDateTime.now(clock)).toEpochDay().also { saved[DATE] = it },
    )

    private val entries: List<Entry> = when (mode) {
        is QuizMode.Lesson -> library.path(mode.pathId)?.lessons?.firstOrNull { it.id == mode.lessonId }
            ?.quiz?.map { Entry(mode.pathId, mode.lessonId, it) }.orEmpty()
        QuizMode.Review -> {
            // Fixed at the start: answered items leave the due list, but the quiz keeps its questions.
            val ids = saved.get<ArrayList<String>>(IDS)
                ?: ArrayList(learn.ui.value?.dueReviews.orEmpty().map { it.questionId }).also { saved[IDS] = it }
            ids.mapNotNull { id -> findQuestion(id) }
        }
    }

    private fun findQuestion(id: String): Entry? {
        for (p in library.paths.value) for (l in p.lessons) {
            l.quiz.firstOrNull { it.id == id }?.let { return Entry(p.id, l.id, it) }
        }
        return null
    }

    /**
     * For a lesson: how many of its path's lessons are done once this one is saved, known before the save lands.
     * The count before is kept in [saved], so a rotation after the save does not add the lesson a second time.
     */
    val doneAfter: Int = (mode as? QuizMode.Lesson)?.let { lesson ->
        val path = library.path(lesson.pathId)
        val before = saved.get<Int>(DONE_BEFORE) ?: run {
            val home = learn.ui.value
            val row = home?.let { (it.started + it.notStarted + it.finished).firstOrNull { r -> r.path.id == lesson.pathId } }
            (row?.done ?: 0).also { saved[DONE_BEFORE] = it }
        }
        val index = path?.lessons?.indexOfFirst { it.id == lesson.lessonId } ?: -1
        if (index in 0 until before) before else before + 1
    } ?: 0

    private val _ui = MutableStateFlow(build())
    val ui: StateFlow<QuizUi?> = _ui

    private fun results(): List<Boolean> = saved.get<BooleanArray>(RESULTS)?.toList().orEmpty()

    private fun build(): QuizUi? {
        if (entries.isEmpty()) return null
        val finished = saved.get<Boolean>(FINISHED) ?: false
        val results = results()
        val index = (saved.get<Int>(INDEX) ?: 0).coerceIn(0, entries.size - 1)
        val q = entries[index]
        val order = LearnRules.optionOrder(q.lessonId, q.question.id, date, q.question.options.size)
        val picked = (saved.get<Int>(PICKED) ?: NONE).takeIf { it != NONE }
        return QuizUi(index, entries.size, q.question, order, picked, results, finished, results.count { it })
    }

    /** Locks the answer at display position [displayIndex]. A second pick, or a finished quiz, is ignored. */
    fun pick(displayIndex: Int) {
        val s = _ui.value ?: return
        if (s.finished || s.picked != null || displayIndex !in s.order.indices) return
        val right = s.order[displayIndex] == s.question.correct
        saved[PICKED] = displayIndex
        saved[RESULTS] = (s.results + right).toBooleanArray()
        _ui.value = build()
        if (mode == QuizMode.Review) {
            val item = learn.ui.value?.dueReviews?.firstOrNull { it.questionId == s.question.id }
            if (item != null) viewModelScope.launch { learn.answerReview(item, right) }
        }
    }

    /** After an answer: the next question, or at the last one the result (a lesson is saved here, once). */
    fun next() {
        val s = _ui.value ?: return
        if (s.finished || s.picked == null) return
        if (s.index < s.total - 1) {
            saved[INDEX] = s.index + 1
            saved[PICKED] = NONE
            _ui.value = build()
            return
        }
        // Set before the save starts, so a second tap on "See result" finds the quiz already finished.
        saved[FINISHED] = true
        _ui.value = build()
        if (mode is QuizMode.Lesson) {
            val wrong = entries.filterIndexed { i, _ -> !s.results[i] }.map { it.question.id }
            viewModelScope.launch { learn.finishLesson(mode.pathId, mode.lessonId, s.results.count { it }, wrong) }
        }
    }

    private companion object {
        const val DATE = "date"
        const val DONE_BEFORE = "doneBefore"
        const val IDS = "ids"
        const val INDEX = "index"
        const val PICKED = "picked"
        const val RESULTS = "results"
        const val FINISHED = "finished"
        const val NONE = -1
    }
}
