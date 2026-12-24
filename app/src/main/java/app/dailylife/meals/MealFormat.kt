package app.dailylife.meals

import app.dailylife.core.meals.Meal
import app.dailylife.core.meals.MealDay
import app.dailylife.core.meals.MealPlan
import app.dailylife.core.meals.PlanNote
import app.dailylife.core.meals.Words
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val MAX_MEALS = 12
private const val MAX_OPTIONS = 30

internal val MealJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

/** A plan as it is in a file. The plan is the user's own: none is part of the app. */
@Serializable
internal data class PlanDto(
    val dailyLifeMealPlan: Int, val meals: List<MealDto>, val instructions: List<String> = emptyList(), val notes: List<NoteDto> = emptyList(),
    val picture: String? = null, val pictureText: WordsDto? = null,
    /** Set by whoever made the file from the old meal app: [check] of this plan. The old app only kept places in its plan. */
    val oldApp: String? = null,
) {
    /** Changes with anything in the plan. */
    val id: String get() = sha256(MealJson.encodeToString(serializer(), copy(oldApp = null)))

    /** Changes with the order or the text of anything a saved day points at. */
    val check: String get() = sha256((meals.map { m -> (listOf(m.id) + m.options).joinToString("\t") } + instructions).joinToString("\n"))

    /** Null when something in it cannot be right. */
    fun toPlan(): MealPlan? = runCatching {
        require(dailyLifeMealPlan == 1 && meals.size in 1..MAX_MEALS && meals.distinctBy { it.id }.size == meals.size)
        require(meals.all { m -> m.id.isNotBlank() && m.options.size in 1..MAX_OPTIONS && m.options.all { it.isNotBlank() } })
        MealPlan(
            meals.map { Meal(it.id, it.name.toWords(), LocalTime.parse(it.time), it.options) }, instructions,
            notes.map { PlanNote(it.where.toWords(), it.text, it.note.toWords()) }, picture, pictureText?.toWords(),
        )
    }.getOrNull()
}

@Serializable
internal data class WordsDto(val ar: String, val en: String) {
    fun toWords() = Words(ar, en)
}

@Serializable
internal data class MealDto(val id: String, val name: WordsDto, val time: String, val options: List<String>)

@Serializable
internal data class NoteDto(val where: WordsDto, val text: String, val note: WordsDto)

/** What is on one day, without its date and plan. */
@Serializable
internal data class MarksDto(val chosen: Map<String, Int> = emptyMap(), val eaten: List<String> = emptyList(), val ticked: List<Int> = emptyList())

internal fun MealDay.marks() = MarksDto(chosen.toSortedMap(), eaten.sorted(), ticked.sorted())

/** Everything about meals in one file: every plan and every day. */
@Serializable
internal data class SavedMeals(val dailyLifeMeals: Int, val plans: List<SavedPlan>, val days: List<SavedDay>)

@Serializable
internal data class SavedPlan(val addedAt: Long, val from: String, val plan: PlanDto)

@Serializable
internal data class SavedDay(val date: String, val plan: String, val marks: JsonObject, val changedAt: Long = 0)

/** The numbers to compare between a file and the app. */
data class MealTotals(val days: Int, val eaten: Int, val chosen: Int, val ticked: Int, val first: LocalDate?, val last: LocalDate?)

internal fun totals(days: Collection<MealDay>) = MealTotals(
    days.size, days.sumOf { it.eaten.size }, days.sumOf { it.chosen.size }, days.sumOf { it.ticked.size },
    days.minOfOrNull { it.date }, days.maxOfOrNull { it.date },
)

private fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
