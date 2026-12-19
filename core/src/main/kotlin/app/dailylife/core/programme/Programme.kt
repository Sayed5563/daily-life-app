package app.dailylife.core.programme

import java.time.LocalTime

enum class Topic { SLEEP, SCREENS, BODY, MIND, SKILLS, PEOPLE }

enum class Level { EASY, MEDIUM, HARD }

data class Text(val en: String, val ar: String) {
    fun of(arabic: Boolean): String = if (arabic) ar else en
}

/** Optional per-level overrides for a day; null fields fall back to the day's own text. */
data class DayText(val task: Text?, val why: Text?, val tip: Text?)

data class ProgrammeDay(
    val task: Text,
    val why: Text,
    val tip: Text,
    val levels: Map<Level, DayText> = emptyMap(),
)

data class LevelDef(val target: Text)

/** [topic] is null when the content names a topic this app version does not know. */
data class Programme(
    val id: String,
    val version: Int,
    val topic: Topic?,
    val area: String?,
    val icon: String?,
    val days: Int,
    val nightly: Boolean,
    val reminder: LocalTime?,
    val title: Text,
    val why: Text,
    val badgeName: Text,
    val levels: Map<Level, LevelDef>,
    val dayList: List<ProgrammeDay>,
)
