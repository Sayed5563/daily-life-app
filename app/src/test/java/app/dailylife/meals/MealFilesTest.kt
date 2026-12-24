package app.dailylife.meals

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.meals.MealBook
import app.dailylife.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** All plans here are made up. The user's own plan is never in the code. */
internal object MadeUp {
    val today: LocalDate = LocalDate.of(2027, 3, 20)
    private fun meal(id: String, time: String, vararg options: String) = MealDto(id, WordsDto("وجبة $id", "Meal $id"), time, options.toList())

    val plan = PlanDto(
        1, listOf(meal("a", "08:00", "red soup + (x + y)", "blue soup أو green soup"), meal("b", "14:00", "pink cake", "grey cake", "gold cake")),
        listOf("Sing a song", "Count to ten"), listOf(NoteDto(WordsDto("هنا", "Here"), "pink", WordsDto("لماذا؟", "Why?"))), picture = "AAAA",
    ).let { it.copy(oldApp = it.check) }

    /** The same plan after a change: the options stand in another order. */
    val changed = plan.copy(meals = plan.meals.map { it.copy(options = it.options.reversed() + "new pie") })

    fun text(plan: PlanDto): String = MealJson.encodeToString(PlanDto.serializer(), plan)

    /** A copy of the old app's data as the saving page makes it: every part is a text of its own. */
    fun oldCopy(days: String): String = buildJsonObject {
        put("oldAppCopy", 1)
        put("from", "example.org/old")
        putJsonObject("data") {
            put("some-runs", """{"pos":3,"log":[]}""")
            put("some-meals", """{"lang":"ar","theme":"forest","days":$days}""")
        }
    }.toString()

    const val OLD_DAYS = """{
        "2027-03-01": {"sel":{"a":1,"b":2},"done":{"a":true,"b":true},"ins":{"0":true,"1":true},"t":5},
        "2027-03-02": {"sel":{"a":0},"done":{},"ins":{},"t":6},
        "2027-03-03": {"sel":{},"done":{},"ins":{},"t":7}}"""
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MealFilesTest {
    private val clock = Clock.fixed(Instant.parse("2027-03-20T12:00:00Z"), ZoneOffset.UTC)
    private val dbs = mutableListOf<AppDatabase>()
    private lateinit var repo: MealRepository
    private val today = MadeUp.today

    private fun fresh() = MealRepository(
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build().also { dbs += it }, clock,
    )

    @Before fun setUp() { repo = fresh() }

    @After fun tearDown() = dbs.forEach { it.close() }

    private fun add(text: String, to: MealRepository = repo) = runBlocking { to.add(text, today) }
    private fun book(of: MealRepository = repo): MealBook = runBlocking { of.book.first() }
    private fun chosen(date: LocalDate, meal: String, of: MealRepository = repo): String? = book(of).let { b ->
        b.day(date)!!.chosen[meal]?.let { i -> b.planFor(date)!!.plan.meals.first { it.id == meal }.options[i] }
    }

    @Test fun aPlanIsKeptWordForWord() {
        assertEquals(MealsAdded.Plan(tomorrow = false), add("\uFEFF" + MadeUp.text(MadeUp.plan)))
        val plan = book().planFor(today)!!.plan
        assertEquals(MadeUp.plan.meals.map { it.options }, plan.meals.map { it.options })
        assertEquals(MadeUp.plan.instructions, plan.advice)
        assertEquals("AAAA", plan.picture)
        assertEquals(MealsAdded.PlanAlready, add(MadeUp.text(MadeUp.plan)))
    }

    @Test fun wrongFilesChangeNothing() {
        val p = MadeUp.plan
        val wrong = listOf(
            "", "hello", "[]", "{}", """{"dailyLifeMealPlan":1}""", """{"dailyLifeMealPlan":2,"meals":[]}""", """{"dailyLifeAlarms":1,"alarms":[]}""",
            """{"oldAppCopy":1,"from":"x","data":{"alarms":"{\"state\":{}}"}}""", """{"oldAppCopy":1}""", """{"dailyLifeMeals":1}""",
            MadeUp.text(p.copy(meals = emptyList())), MadeUp.text(p.copy(meals = p.meals + p.meals)),
            MadeUp.text(p.copy(meals = p.meals.map { it.copy(options = emptyList()) })), MadeUp.text(p.copy(meals = p.meals.map { it.copy(time = "8") })),
            MadeUp.text(p.copy(picture = "A".repeat(2_000_000))), MadeUp.text(p).dropLast(5),
        )
        wrong.forEach { assertEquals(it.take(80), MealsAdded.Wrong, add(it)) }
        assertFalse(book().hasPlan)
    }

    @Test fun oldDaysNeedTheOldPlan() {
        assertEquals(MealsAdded.NeedsPlan, add(MadeUp.oldCopy(MadeUp.OLD_DAYS)))
        // Made from the old plan's file, but changed since: the same places would name other food.
        add(MadeUp.text(MadeUp.changed))
        assertEquals(MealsAdded.NeedsPlan, add(MadeUp.oldCopy(MadeUp.OLD_DAYS)))
        assertTrue(book().days.isEmpty())
        // The old plan still works when it is no longer the newest one.
        add(MadeUp.text(MadeUp.plan))
        add(MadeUp.text(MadeUp.changed))
        assertTrue((add(MadeUp.oldCopy(MadeUp.OLD_DAYS)) as MealsAdded.Days).matches)
        assertEquals("gold cake", chosen(LocalDate.of(2027, 3, 1), "b"))
    }

    @Test fun oldDaysAreAllThereAndCanBeAddedAgain() {
        add(MadeUp.text(MadeUp.plan))
        val r = add(MadeUp.oldCopy(MadeUp.OLD_DAYS)) as MealsAdded.Days
        val all = MealTotals(3, 2, 3, 2, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 3))
        assertEquals(MealsAdded.Days(all, all, 3, emptyList(), emptyList()), r)
        assertTrue(r.matches)
        assertEquals("blue soup أو green soup", chosen(LocalDate.of(2027, 3, 1), "a"))
        val again = add(MadeUp.oldCopy(MadeUp.OLD_DAYS)) as MealsAdded.Days
        assertTrue(again.matches)
        assertEquals(3, book().days.size)
        assertEquals("only the empty day can be written again", 1, again.added)
    }

    /** An Arabic phone writes numbers with other digits; ids, checks and dates in files must not change with it. */
    @Test @Config(qualifiers = "ar") fun filesWorkTheSameInArabic() {
        val before = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
        try {
            assertTrue(MadeUp.plan.check.all { it in "0123456789abcdef" })
            add(MadeUp.text(MadeUp.plan))
            assertTrue((add(MadeUp.oldCopy(MadeUp.OLD_DAYS)) as MealsAdded.Days).matches)
            assertTrue((add(runBlocking { repo.save() }, fresh()) as MealsAdded.Days).matches)
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test fun aDayThatIsHereIsNeverChanged() {
        add(MadeUp.text(MadeUp.plan))
        val day = LocalDate.of(2027, 3, 1)
        runBlocking { repo.change(day) { it.choose("a", 0) } }
        val r = add(MadeUp.oldCopy(MadeUp.OLD_DAYS)) as MealsAdded.Days
        assertEquals(listOf(day), r.kept)
        assertFalse(r.matches)
        assertEquals(2, r.added)
        assertEquals("red soup + (x + y)", chosen(day, "a"))
        assertTrue(book().day(day)!!.eaten.isEmpty())
    }

    @Test fun whatCannotBeReadIsNamedAndTheRestIsAdded() {
        add(MadeUp.text(MadeUp.plan))
        val r = add(
            MadeUp.oldCopy(
                """{"2027-03-01":{"sel":{"a":9,"b":0},"done":{"b":true},"ins":{}},"2027-03-02":{"sel":{},"done":{"gone":true},"ins":{"77":true}},
                "yesterday":{"sel":{"a":0}},"2027-03-04":"?","2027-03-05":{"sel":{"a":0}}}""",
            ),
        ) as MealsAdded.Days
        assertEquals(listOf("2027-03-01", "2027-03-02", "2027-03-04", "yesterday"), r.unread)
        assertFalse(r.matches)
        assertEquals(MealTotals(5, 2, 4, 1, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 5)), r.file)
        assertEquals("pink cake", chosen(LocalDate.of(2027, 3, 1), "b"))
        assertEquals("red soup + (x + y)", chosen(LocalDate.of(2027, 3, 5), "a"))
    }

    @Test fun aNewPlanLeavesOldDaysAndABegunDayAlone() {
        add(MadeUp.text(MadeUp.plan))
        val yesterday = today.minusDays(1)
        runBlocking {
            repo.change(yesterday) { it.choose("b", 0).toggleEaten("b").toggleAdvice(1) }
            repo.change(today) { it.choose("a", 0) }
        }
        assertEquals(MealsAdded.Plan(tomorrow = true), add(MadeUp.text(MadeUp.changed)))
        assertEquals("pink cake", chosen(yesterday, "b"))
        assertEquals("red soup + (x + y)", chosen(today, "a"))
        assertEquals(listOf(2, 3), listOf(today, today.plusDays(1)).map { book().planFor(it)!!.plan.meals[0].options.size })
        // Editing an old day afterwards still works on its own plan.
        runBlocking { repo.change(yesterday) { it.choose("b", 1) } }
        assertEquals("grey cake", chosen(yesterday, "b"))
    }

    @Test fun oneFileHoldsThePlansAndTheDays() {
        add(MadeUp.text(MadeUp.plan))
        add(MadeUp.oldCopy(MadeUp.OLD_DAYS))
        runBlocking { repo.change(today) { it.choose("a", 1).toggleEaten("a") } }
        add(MadeUp.text(MadeUp.changed))
        runBlocking { repo.change(today.plusDays(1)) { it.choose("a", 2) } }
        val file = runBlocking { repo.save() }

        val other = fresh()
        val r = add(file, other) as MealsAdded.Days
        assertTrue(r.matches)
        assertEquals(5, r.added)
        assertEquals(book().days, book(other).days)
        assertEquals("AAAA", book(other).newest!!.plan.picture)
        for (d in listOf(LocalDate.of(2027, 3, 1), today, today.plusDays(1), today.plusDays(9))) assertEquals(book().planFor(d), book(other).planFor(d))
        assertEquals("new pie", chosen(today.plusDays(1), "a", other))
        assertEquals("a second time changes nothing", file, runBlocking { add(file, other); other.save() })
    }

    @Test fun aDayWhosePlanIsNotInTheFileIsNamed() {
        add(MadeUp.text(MadeUp.plan))
        runBlocking { repo.change(today) { it.choose("a", 1) } }
        val file = runBlocking { repo.save() }.replace("\"plan\":\"${MadeUp.plan.id}\"", "\"plan\":\"lost\"")
        val r = add(file, fresh()) as MealsAdded.Days
        assertEquals(listOf(today.toString()), r.unread)
        assertFalse(r.matches)
    }
}
