package app.dailylife.meals

import androidx.room.withTransaction
import app.dailylife.core.meals.KeptPlan
import app.dailylife.core.meals.MealBook
import app.dailylife.core.meals.MealDay
import app.dailylife.core.meals.MealPlan
import app.dailylife.data.AppDatabase
import app.dailylife.data.MealDayEntity
import app.dailylife.data.MealPlanEntity
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** What adding a file did. */
sealed interface MealsAdded {
    /** Not a file this app can use. */
    data object Wrong : MealsAdded

    /** Days of the old app, before the plan they point at is here. */
    data object NeedsPlan : MealsAdded
    data object PlanAlready : MealsAdded

    /** [tomorrow]: today already has something on it, so it keeps its plan. */
    data class Plan(val tomorrow: Boolean) : MealsAdded

    /**
     * [file] and [app] are the same dates, counted in the file and read back from the app. [kept]: days that were already here with
     * something else on them, left as they were. [unread]: dates with something in the file that could not be used.
     */
    data class Days(val file: MealTotals, val app: MealTotals, val added: Int, val kept: List<LocalDate>, val unread: List<String>) : MealsAdded {
        val matches: Boolean get() = file == app && kept.isEmpty() && unread.isEmpty()
    }
}

/** The user's meal plans and days, on this phone only. */
class MealRepository(private val db: AppDatabase, private val clock: Clock) {
    private val dao = db.mealDao()
    private val plans: Flow<List<KeptPlan>> = dao.plans().map { rows -> rows.mapNotNull { it.toPlan() } }
    val book: Flow<MealBook> = combine(plans, dao.days()) { p, d -> MealBook(p, d.map { it.toDay() }) }

    suspend fun change(date: LocalDate, change: (MealDay) -> MealDay) = db.withTransaction {
        val old = book.first().day(date) ?: return@withTransaction
        val new = change(old)
        if (new != old) dao.upsertDays(listOf(new.copy(changedAt = clock.millis()).toRow()))
    }

    /** Adds what is in a file: a plan, a copy of the old app's days, or a file of [save]. All of it or, when that fails, nothing. */
    suspend fun add(text: String, today: LocalDate): MealsAdded {
        val root = runCatching { MealJson.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject }.getOrNull() ?: return MealsAdded.Wrong
        return when {
            "dailyLifeMealPlan" in root -> addPlan(root, today)
            "dailyLifeMeals" in root -> addSaved(root)
            "oldAppCopy" in root -> addOld(root)
            else -> MealsAdded.Wrong
        }
    }

    suspend fun save(): String = db.withTransaction {
        val rows = dao.plans().first()
        val days = dao.days().first().map { it.toDay() }
        MealJson.encodeToString(
            SavedMeals.serializer(),
            SavedMeals(
                1, rows.map { SavedPlan(it.addedAt, LocalDate.ofEpochDay(it.fromDate).toString(), it.dto()) },
                days.map { SavedDay(it.date.toString(), it.planId, MealJson.encodeToJsonElement(it.marks()).jsonObject, it.changedAt) },
            ),
        )
    }

    private suspend fun addPlan(root: JsonObject, today: LocalDate): MealsAdded {
        val dto = planOf(root) ?: return MealsAdded.Wrong
        return db.withTransaction {
            val book = book.first()
            if (book.newest?.id == dto.id) return@withTransaction MealsAdded.PlanAlready
            // A day that has begun keeps its plan: its choices point at it.
            val tomorrow = book.days[today]?.isEmpty == false
            dao.insertPlan(dto.toRow(maxOf(clock.millis(), (book.newest?.addedAt ?: 0) + 1), if (tomorrow) today.plusDays(1) else today))
            MealsAdded.Plan(tomorrow)
        }
    }

    private suspend fun addOld(root: JsonObject): MealsAdded {
        // Each part of the copy is the text one key of the old app had. The meals are the part with days in it.
        val days = (root["data"] as? JsonObject)?.values
            ?.mapNotNull { part -> (part as? JsonPrimitive)?.contentOrNull?.let { runCatching { MealJson.parseToJsonElement(it) as? JsonObject }.getOrNull() } }
            ?.firstNotNullOfOrNull { it["days"] as? JsonObject } ?: return MealsAdded.Wrong
        return db.withTransaction {
            // Only the very plan the old app had: with another one, the same places would name other food.
            val row = dao.plans().first().firstOrNull { r -> r.dto().let { it.oldApp != null && it.oldApp == it.check } } ?: return@withTransaction MealsAdded.NeedsPlan
            val reader = DayReader(row.toPlan()!!.plan, row.id)
            days.forEach { (date, day) ->
                val o = day as? JsonObject
                fun on(key: String) = (o?.get(key) as? JsonObject).orEmpty().filterValues { (it as? JsonPrimitive)?.booleanOrNull != false }.keys
                reader.add(
                    date, o != null, (o?.get("sel") as? JsonObject).orEmpty(), on("done"), on("ins").toList(), (o?.get("t") as? JsonPrimitive)?.longOrNull ?: 0,
                )
            }
            addDays(listOf(reader))
        }
    }

    private suspend fun addSaved(root: JsonObject): MealsAdded {
        val saved = runCatching { MealJson.decodeFromJsonElement<SavedMeals>(root) }.getOrNull() ?: return MealsAdded.Wrong
        if (saved.dailyLifeMeals != 1) return MealsAdded.Wrong
        val plans = saved.plans.map { p ->
            val from = runCatching { LocalDate.parse(p.from) }.getOrNull()
            Triple(p, from ?: return MealsAdded.Wrong, p.plan.takeIf { it.fits }?.toPlan() ?: return MealsAdded.Wrong)
        }
        return db.withTransaction {
            val rows = dao.plans().first()
            val taken = rows.associate { it.addedAt to it.id }.toMutableMap()
            plans.forEach { (p, from, _) ->
                val id = p.plan.id
                var at = p.addedAt
                while (taken[at] != null && taken[at] != id) at++
                if (taken.put(at, id) == null) dao.insertPlan(p.plan.toRow(at, from))
            }
            val readers = plans.associate { (p, _, plan) -> p.plan.id to DayReader(plan, p.plan.id) }
            val lost = DayReader(MealPlan(emptyList(), emptyList(), emptyList()), "")
            saved.days.forEach { d ->
                (readers[d.plan] ?: lost).add(
                    d.date, true, (d.marks["chosen"] as? JsonObject).orEmpty(), d.marks.texts("eaten").toSet(), d.marks.texts("ticked"), d.changedAt,
                )
            }
            addDays(readers.values + lost)
        }
    }

    private fun JsonObject.texts(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    /** Only adds: a day that is here already is never changed. Then reads every date back. */
    private suspend fun addDays(readers: List<DayReader>): MealsAdded.Days {
        val fromFile = readers.flatMap { it.days }.associateBy { it.date }
        val here = dao.days().first().map { it.toDay() }.filterNot { it.isEmpty }.associateBy { it.date }
        val new = fromFile.values.filter { it.date !in here }
        dao.upsertDays(new.map { it.toRow() })
        val after = dao.days().first().map { it.toDay() }.filter { it.date in fromFile }.associateBy { it.date }
        check(new.all { after[it.date] == it }) { "A day was not saved as it is in the file" }
        val counts = readers.map { it.counted() }
        return MealsAdded.Days(
            MealTotals(
                counts.sumOf { it.days }, counts.sumOf { it.eaten }, counts.sumOf { it.chosen }, counts.sumOf { it.ticked },
                counts.mapNotNull { it.first }.minOrNull(), counts.mapNotNull { it.last }.maxOrNull(),
            ),
            totals(after.values), new.size,
            fromFile.values.filter { f -> here[f.date]?.let { it.planId != f.planId || it.marks() != f.marks() } == true }.map { it.date }.sorted(),
            readers.flatMap { it.unread }.distinct().sorted(),
        )
    }

    /** Checks the days of a file against the plan they point at, and counts everything the file holds, usable or not. */
    private class DayReader(private val plan: MealPlan, private val planId: String) {
        val days = mutableListOf<MealDay>()
        val unread = mutableListOf<String>()
        private var count = MealTotals(0, 0, 0, 0, null, null)

        fun counted() = count.copy(first = days.minOfOrNull { it.date }, last = days.maxOfOrNull { it.date })

        fun add(date: String, readable: Boolean, chosen: Map<String, JsonElement>, eaten: Set<String>, ticked: List<String>, changedAt: Long) {
            count = count.copy(count.days + 1, count.eaten + eaten.size, count.chosen + chosen.size, count.ticked + ticked.size)
            val meals = plan.meals.associateBy { it.id }
            val at = runCatching { LocalDate.parse(date) }.getOrNull()?.takeIf { planId.isNotEmpty() }
            val good = chosen.mapNotNull { (meal, option) ->
                (option as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in meals[meal]?.options.orEmpty().indices }?.let { meal to it }
            }.toMap()
            val ate = eaten.filter { it in meals }.toSet()
            val follows = ticked.mapNotNull { t -> t.toIntOrNull()?.takeIf { it in plan.advice.indices } }.toSet()
            if (at == null || !readable || good.size != chosen.size || ate.size != eaten.size || follows.size != ticked.size) unread += date
            if (at != null) days += MealDay(at, planId, good, ate, follows, changedAt)
        }
    }

    private fun planOf(root: JsonObject): PlanDto? =
        runCatching { MealJson.decodeFromJsonElement<PlanDto>(root) }.getOrNull()?.takeIf { it.fits && it.toPlan() != null }

    private companion object {
        /** A database row larger than about 2 MB could be written but never read again. */
        const val MAX_PLAN = 900_000

        val PlanDto.fits: Boolean get() = MealJson.encodeToString(PlanDto.serializer(), this).toByteArray().size <= MAX_PLAN

        fun PlanDto.toRow(addedAt: Long, from: LocalDate) =
            MealPlanEntity(addedAt, id, from.toEpochDay(), MealJson.encodeToString(PlanDto.serializer(), this))

        fun MealPlanEntity.dto(): PlanDto = MealJson.decodeFromString(PlanDto.serializer(), json)

        fun MealPlanEntity.toPlan(): KeptPlan? = dto().toPlan()?.let { KeptPlan(id, addedAt, LocalDate.ofEpochDay(fromDate), it) }

        fun MealDay.toRow() = MealDayEntity(date.toEpochDay(), planId, MealJson.encodeToString(MarksDto.serializer(), marks()), changedAt)

        fun MealDayEntity.toDay(): MealDay = MealJson.decodeFromString(MarksDto.serializer(), json).let {
            MealDay(LocalDate.ofEpochDay(date), planId, it.chosen, it.eaten.toSet(), it.ticked.toSet(), changedAt)
        }
    }
}
