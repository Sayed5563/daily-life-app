package app.dailylife.core.meals

import app.dailylife.core.settings.Lang
import java.time.LocalDate
import java.time.LocalTime

/** A name in both languages of the app. The food itself has one text, shown as it was written. */
data class Words(val ar: String, val en: String) {
    fun of(lang: Lang): String = if (lang == Lang.AR) ar else en
}

data class Meal(val id: String, val name: Words, val time: LocalTime, val options: List<String>)

/** A point of the plan to ask about: [where] it is, the [text] as written, and what is unclear. */
data class PlanNote(val where: Words, val text: String, val note: Words)

/** The user's own meal plan, read from a file. [meals] are in the order of the day; [picture] is an image in base64. */
data class MealPlan(
    val meals: List<Meal>, val advice: List<String>, val notes: List<PlanNote>, val picture: String? = null, val pictureText: Words? = null,
)

/** A plan as it is kept: [id] comes from its content, so the same plan always has the same one. It counts from [from] on. */
data class KeptPlan(val id: String, val addedAt: Long, val from: LocalDate, val plan: MealPlan)

/**
 * One day. [chosen]: the option of each meal, counted from 0; [ticked]: the advice followed. All of them are places in the plan
 * [planId], so a day keeps showing what was chosen then, whatever plan comes later.
 */
data class MealDay(
    val date: LocalDate, val planId: String, val chosen: Map<String, Int> = emptyMap(), val eaten: Set<String> = emptySet(),
    val ticked: Set<Int> = emptySet(), val changedAt: Long = 0,
) {
    val isEmpty: Boolean get() = chosen.isEmpty() && eaten.isEmpty() && ticked.isEmpty()

    /** Choosing the same option again takes the choice back, unless the meal was eaten. */
    fun choose(meal: String, option: Int): MealDay = when {
        chosen[meal] != option -> copy(chosen = chosen + (meal to option))
        meal in eaten -> this
        else -> copy(chosen = chosen - meal)
    }

    /** What was eaten is only known once an option is chosen. */
    fun toggleEaten(meal: String): MealDay = when {
        meal in eaten -> copy(eaten = eaten - meal)
        meal in chosen -> copy(eaten = eaten + meal)
        else -> this
    }

    fun toggleAdvice(index: Int): MealDay = copy(ticked = if (index in ticked) ticked - index else ticked + index)
}

/** Every plan and every day that is kept. */
class MealBook(plans: List<KeptPlan>, days: List<MealDay>) {
    private val plans = plans.sortedBy { it.addedAt }
    private val byId = this.plans.associateBy { it.id }
    val days: Map<LocalDate, MealDay> = days.associateBy { it.date }

    val hasPlan: Boolean get() = plans.isNotEmpty()

    /** The plan in use now, or from tomorrow. */
    val newest: KeptPlan? get() = plans.lastOrNull()

    val firstDay: LocalDate? = days.minOfOrNull { it.date }

    /** A day with something on it stays with its own plan; an empty one has the plan that counted then. */
    fun planFor(date: LocalDate): KeptPlan? =
        days[date]?.takeUnless { it.isEmpty }?.let { byId[it.planId] } ?: plans.lastOrNull { it.from <= date } ?: plans.firstOrNull()

    /** The day as it is, or a new empty one. Null while there is no plan. */
    fun day(date: LocalDate): MealDay? {
        val plan = planFor(date) ?: return null
        val kept = days[date] ?: return MealDay(date, plan.id)
        return if (kept.planId == plan.id) kept else kept.copy(planId = plan.id)
    }

    fun eaten(date: LocalDate): Int {
        val eaten = days[date]?.eaten ?: return 0
        return planFor(date)?.plan?.meals.orEmpty().count { it.id in eaten }
    }

    fun isFull(date: LocalDate): Boolean = planFor(date)?.plan?.meals?.size?.let { it > 0 && eaten(date) == it } == true

    /** Full days in a row up to [today]; today only counts once it is full, and does not break the row before that. */
    fun fullDaysInRow(today: LocalDate): Int {
        val last = if (isFull(today)) today else today.minusDays(1)
        return generateSequence(last) { it.minusDays(1) }.takeWhile { isFull(it) }.count()
    }

    /** The seven days up to [today], oldest first. */
    fun lastSeven(today: LocalDate): List<LocalDate> = (6L downTo 0L).map { today.minusDays(it) }

    /** What to eat next: the meal of this time of day or a later one, or else one that was missed. Null when all are eaten. */
    fun next(date: LocalDate, now: LocalTime): Meal? {
        val meals = planFor(date)?.plan?.meals.orEmpty()
        val eaten = days[date]?.eaten.orEmpty()
        val current = meals.indexOfLast { it.time <= now }.coerceAtLeast(0)
        return meals.drop(current).firstOrNull { it.id !in eaten } ?: meals.firstOrNull { it.id !in eaten }
    }
}

/** An option as a list: the name of the [dish], if it starts with one, then its foods, each with what can replace it. */
data class Foods(val dish: String?, val items: List<List<String>>) {
    companion object {
        private const val AND = " + "
        const val OR = " أو "

        /** Only cuts the text at its plus and "or" signs, never inside brackets: joined again it is the same text. */
        fun of(option: String): Foods {
            val dish = Regex("^([^:+]{2,12}):\\s").find(option)
            val rest = option.substring(dish?.range?.last?.plus(1) ?: 0)
            return Foods(dish?.groupValues?.get(1), cut(rest, AND).map { cut(it, OR) })
        }

        private fun cut(text: String, sign: String): List<String> {
            val parts = mutableListOf<String>()
            var depth = 0
            var start = 0
            var i = 0
            while (i < text.length) {
                when {
                    text[i] == '(' -> depth++
                    text[i] == ')' -> depth = maxOf(0, depth - 1)
                    depth == 0 && text.startsWith(sign, i) -> {
                        parts += text.substring(start, i)
                        start = i + sign.length
                        i = start - 1
                    }
                }
                i++
            }
            return parts + text.substring(start)
        }
    }
}
