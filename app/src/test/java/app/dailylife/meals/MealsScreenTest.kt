package app.dailylife.meals

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.settings.Lang
import app.dailylife.stopForTest
import app.dailylife.today.ArabicTodayTestApp
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp", application = TodayTestApp::class)
class MealsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private enum class On { CARD, SCREEN, ADVICE, FILES }

    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val repo get() = app.container.meals
    private val vm by lazy { MealsViewModel(repo, app.container.settings, app.container.clock) }
    private var page by mutableStateOf(On.SCREEN)
    private var opened = 0
    private val today = MadeUp.today

    @After fun tearDown() { vm.stopForTest(); app.container.db.close() }

    private fun show(on: On, lang: Lang = Lang.EN, time: LocalTime = LocalTime.of(13, 42)) {
        page = on
        rule.setContent {
            DailyLifeTheme(lang) {
                when (page) {
                    On.CARD -> MealsRow(vm, today.atTime(time)) { opened++ }
                    On.SCREEN -> MealsScreen(vm, { page = On.ADVICE }, { page = On.FILES })
                    On.ADVICE -> MealsAdviceScreen(vm) { page = On.SCREEN }
                    On.FILES -> MealsFilesScreen(vm) { page = On.SCREEN }
                }
            }
        }
    }

    private fun givePlan(plan: PlanDto = MadeUp.plan) = runBlocking { repo.add(MadeUp.text(plan), today) }
    private fun day(back: Long = 0) = runBlocking { repo.book.first().day(today.minusDays(back))!! }
    private fun file(text: String) = File(app.cacheDir, "file.json").apply { writeText(text) }.let(Uri::fromFile)
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    private fun until(ok: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); ok() }
    private fun tap(tag: String) { waitFor(tag); rule.onNodeWithTag(tag).performScrollTo().performClick() }

    @Test fun withoutAPlanThereIsOnlyTheButton() {
        show(On.SCREEN)
        waitFor("meals_add_plan")
        rule.onNodeWithTag("meals_week").assertDoesNotExist()
        vm.add(app.contentResolver, file("not a plan"))
        until { vm.file.value == MealsFile.Added(MealsAdded.Wrong) }
        rule.waitForIdle()
        node("meals_file_result").assertTextContains("no meals in that file", substring = true)
        vm.add(app.contentResolver, file(MadeUp.text(MadeUp.plan)))
        waitFor("meal_a")
        rule.onNodeWithTag("meals_add_plan").assertDoesNotExist()
    }

    @Test fun theCardAsksForAPlanFirst() {
        show(On.CARD)
        waitFor("meals_count")
        node("meals_count").assertTextEquals("Add your meal plan")
        rule.onNodeWithTag("meals_open").performClick()
        assertEquals(1, opened)
    }

    @Test fun chooseEatAndTakeBack() {
        givePlan()
        show(On.SCREEN)
        tap("meal_open_a")
        tap("option_a_1")
        until { day().chosen["a"] == 1 }
        tap("meal_eaten_a")
        until { "a" in day().eaten }
        rule.waitUntil(HANG_GUARD_MS) { runCatching { node("meals_day_count").assertTextEquals("1 of 2 eaten") }.isSuccess }
        tap("meal_eaten_a")
        until { day().eaten.isEmpty() }
        tap("option_a_0")
        until { day().chosen["a"] == 0 }
    }

    @Test fun theCircleTicksAMealOnceSomethingIsChosen() {
        givePlan()
        show(On.SCREEN)
        until { runCatching { node("meals_next_line").assertTextContains("Not ticked yet: Meal a") }.isSuccess }
        tap("meal_check_a")
        waitFor("option_a_0")
        assertTrue(day().eaten.isEmpty())
        tap("option_a_0")
        until { day().chosen["a"] == 0 }
        // Saved is a moment before shown; until then the circle still asks for a choice.
        until { runCatching { rule.onNodeWithTag("option_a_0").assertIsSelected() }.isSuccess }
        tap("meal_check_a")
        until { "a" in day().eaten }
        until { runCatching { node("meals_next_line").assertTextContains("Next: Meal b in", substring = true) }.isSuccess }
        tap("meal_check_a")
        until { day().eaten.isEmpty() }
    }

    @Test fun anEarlierDayCanBeChangedAndTomorrowCannotBeOpened() {
        givePlan()
        show(On.SCREEN)
        waitFor("meals_after")
        rule.onNodeWithTag("meals_after").assertIsNotEnabled()
        tap("meals_before")
        tap("meal_open_b")
        tap("option_b_2")
        until { day(1).chosen["b"] == 2 }
        assertTrue(day().isEmpty)
        tap("week_$today")
        rule.waitUntil(HANG_GUARD_MS) { runCatching { node("meals_date").assertTextContains("Today", substring = true) }.isSuccess }
    }

    @Test fun theCardShowsTheNextMealAndTicksIt() {
        givePlan()
        runBlocking { repo.change(today) { it.choose("a", 0) } }
        show(On.CARD)
        waitFor("meals_eat")
        node("meals_next").assertTextEquals("Meal a · 08:00 · Option 1")
        node("meals_next_food").assertTextEquals("red soup + (x + y)")
        rule.onNodeWithTag("meals_eat").performClick()
        waitFor("meals_choose")
        node("meals_next").assertTextEquals("Meal b · 14:00")
        node("meals_count").assertTextEquals("1 of 2 eaten")
        runBlocking { vm.notEaten(today, "a") }
        waitFor("meals_eat")
    }

    @Test fun theCardSaysWhenAllIsEaten() {
        givePlan()
        runBlocking { repo.change(today) { it.copy(chosen = mapOf("a" to 0, "b" to 0), eaten = setOf("a", "b")) } }
        show(On.CARD)
        waitFor("meals_all_eaten")
    }

    @Test fun instructionsAreTickedForTheDayShown() {
        givePlan()
        show(On.SCREEN)
        tap("meals_before")
        tap("meals_advice")
        tap("advice_1")
        until { day(1).ticked == setOf(1) }
        assertTrue(day().ticked.isEmpty())
        waitFor("meals_notes")
    }

    @Test fun oldDaysShowTheirNumbers() {
        givePlan()
        show(On.FILES)
        vm.add(app.contentResolver, file(MadeUp.oldCopy(MadeUp.OLD_DAYS)))
        waitFor("meals_result")
        node("meals_file_result").assertTextEquals("Everything matches.")
        // A copy with a mistake in it says so.
        vm.add(app.contentResolver, file(MadeUp.oldCopy("""{"2027-02-01":{"sel":{"a":9}}}""")))
        waitFor("meals_unread")
        node("meals_unread").assertTextContains("2027-02-01", substring = true)
    }

    @Test fun savingWritesAFileThatCanBeAdded() {
        givePlan()
        runBlocking { repo.change(today) { it.choose("a", 0) } }
        show(On.FILES)
        val to = File(app.cacheDir, "saved.json").apply { writeText("an older and much longer text".repeat(500)) }
        vm.save(app.contentResolver, Uri.fromFile(to))
        until { vm.file.value == MealsFile.Saved }
        assertEquals(runBlocking { repo.save() }, to.readText())
        // Nothing is written there, so it must not say it was saved.
        vm.save(app.contentResolver, Uri.fromFile(File("/nowhere/at/all.json")))
        until { vm.file.value == MealsFile.Failed }
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h2400dp", application = ArabicTodayTestApp::class)
    fun arabicNamesTheMealsInArabic() {
        givePlan()
        show(On.CARD, Lang.AR)
        waitFor("meals_next")
        node("meals_next").assertTextContains("وجبة a", substring = true)
    }
}
