package app.dailylife.core.learn

import app.dailylife.core.programme.Text
import java.time.LocalDate

enum class LearnTopic { MONEY, BODY, HOW, STUDY, HISTORY, LIFE }

data class NumberRow(val label: Text, val value: Text)

data class LearnCard(val title: Text?, val paragraphs: List<Text>, val numbers: List<NumberRow>, val tip: Text?)

data class Question(val id: String, val question: Text, val options: List<Text>, val correct: Int, val why: Text)

data class Lesson(
    val id: String,
    val minutes: Int,
    val title: Text,
    val summary: Text,
    val cards: List<LearnCard>,
    val quiz: List<Question>,
)

/** [topic] null = a topic this app version does not know. */
data class LearnPath(
    val id: String,
    val version: Int,
    val topic: LearnTopic?,
    val area: String?,
    val icon: String?,
    val title: Text,
    val description: Text,
    val lessons: List<Lesson>,
)

data class LessonProgress(val lessonId: String, val firstDone: LocalDate, val bestScore: Int, val lastDone: LocalDate)

data class ReviewItem(val questionId: String, val pathId: String, val lessonId: String, val due: LocalDate, val step: Int)

/** WAITING = the next lesson, which opens tomorrow. */
enum class LessonStatus { DONE, OPEN, WAITING, LOCKED }

sealed interface TodayPick {
    data class Open(val path: LearnPath, val lesson: Lesson, val index: Int) : TodayPick
    data object DoneForToday : TodayPick
    data object AllDone : TodayPick
}
