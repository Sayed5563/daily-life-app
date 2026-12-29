package app.dailylife.run

import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.settings.Lang
import app.dailylife.stopForTest
import app.dailylife.today.ArabicTodayTestApp
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Today is Saturday 20 March 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp", application = TodayTestApp::class)
class RunScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private enum class On { ROW, HOME, LIVE, PLAN, LOG, SETTINGS }

    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val repo get() = app.container.runs
    private val live get() = app.container.live
    private val vm by lazy { RunViewModel(repo, live, app.container.settings, app.container.clock, training = app.container.training) }
    private var page by mutableStateOf(On.HOME)

    @After fun tearDown() { vm.stopForTest(); live.clear(); live.flush(); app.container.db.close() }

    private fun show(on: On, lang: Lang = Lang.EN) {
        page = on
        rule.setContent {
            DailyLifeTheme(lang) {
                when (page) {
                    On.ROW -> RunRow(vm, { page = On.LIVE }) { page = On.HOME }
                    On.HOME -> RunScreen(vm, { page = On.LIVE }, { page = On.PLAN }, { page = On.LOG }, { page = On.SETTINGS })
                    On.LIVE -> RunLiveScreen(vm, { page = On.HOME }) { page = On.HOME }
                    On.PLAN -> RunPlanScreen(vm) { page = On.HOME }
                    On.LOG -> RunLogScreen(vm) { page = On.HOME }
                    On.SETTINGS -> RunSettingsScreen(vm) { page = On.HOME }
                }
            }
        }
    }

    private fun give(log: String = "[]", place: Int = 0) = runBlocking { repo.add(MadeUpRuns.oldCopy(log, MadeUpRuns.plan, place)) }
    private fun state() = runBlocking { repo.state.first() }
    private fun runs() = runBlocking { repo.runs.first() }
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun until(ok: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); ok() }
    private fun waitFor(tag: String) = until { rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(tag: String) = until { rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
    private fun says(tag: String, text: String) = until { runCatching { node(tag).assertTextContains(text, substring = true) }.isSuccess }
    private fun tap(tag: String) { waitFor(tag); rule.onNodeWithTag(tag).performScrollTo().performClick() }

    @Test fun theNextRunCanBeMovedAndSkipped() {
        give()
        show(On.HOME)
        // Monday, Wednesday and Saturday.
        says("run_when", "Today")
        says("run_what", "Easy run · 1.1 km")
        says("run_week", "Week 1 of 2 · Preparation · 7 km this week")
        says("run_advice", "Start with this one")
        tap("run_move")
        tap("run_move_2027-03-23")
        says("run_when", "Tue 23 Mar")
        tap("run_skip")
        // The strength session does not hold up the runs.
        says("run_what", "Speed session")
        // The one after it keeps to its own day.
        says("run_when", "Wed 24 Mar")
        assertEquals("m1c", state().progress.next!!.key)
    }

    @Test fun startPauseEndCorrectAndSave() {
        give()
        show(On.HOME)
        waitFor("run_problem")
        tap("run_start")
        waitFor("run_now")
        says("run_gps", "Looking for GPS")
        says("run_step_name", "Easy run")
        says("run_left", "1.10 km left")
        tap("run_pause")
        waitFor("run_resume")
        tap("run_end")
        waitFor("run_end_ask")
        assertFalse(live.state.value!!.ended)
        tap("run_end_yes")
        waitFor("run_finish")
        says("run_enough", "same run comes again")
        node("run_km").performTextReplacement("1,1")
        says("run_enough", "This counts")
        node("run_km").performTextReplacement("1..1")
        until { runCatching { rule.onNodeWithTag("run_save").assertIsNotEnabled() }.isSuccess }
        node("run_km").performTextReplacement("1.1")
        tap("run_effort_3")
        tap("run_save")
        waitFor("run_next")
        assertNull(live.state.value)
        val run = runs().single()
        assertEquals(1.1 to 3, run.km to run.effort)
        assertTrue(run.complete)
        says("run_what", "Speed session")
        says("run_advice", "You ran today")
        says("run_when", "Mon 22 Mar")
    }

    @Test fun lockedNothingWorksButAHoldAnywhereOnTheFieldEvenAShakyOne() {
        give()
        show(On.HOME)
        tap("run_start")
        tap("run_lock")
        waitFor("run_unlock")
        listOf("run_pause", "run_end", "back", "run_light", "run_next_part").forEach { rule.onNodeWithTag(it).assertDoesNotExist() }
        rule.onNodeWithTag("run_unlock").performClickBriefly()
        rule.onNodeWithTag("run_unlock").assertExists()
        // The finger slides, and loses the glass for a moment.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("run_unlock").performTouchInput { down(center) }
        frames(500)
        rule.onNodeWithTag("run_unlock").performTouchInput { moveBy(Offset(120f, 60f)); up() }
        frames(200)
        rule.onNodeWithTag("run_unlock").assertExists()
        rule.onNodeWithTag("run_unlock").performTouchInput { down(centerLeft + Offset(30f, 0f)) }
        frames(500)
        rule.onNodeWithTag("run_live").performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        waitFor("run_pause")
        // A screen reader opens it with one press.
        tap("run_lock")
        rule.onNodeWithTag("run_unlock").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("run_pause")
        assertFalse(live.state.value!!.ended)
    }

    @Test fun theLightVersionIsRemembered() {
        give()
        show(On.HOME)
        tap("run_start")
        waitFor("run_light")
        val prefs = app.getSharedPreferences("look", 0)
        rule.onNodeWithTag("run_light").performClick()
        rule.waitForIdle()
        assertFalse(prefs.getBoolean("run_light", true))
        rule.onNodeWithTag("run_light").performClick()
        rule.waitForIdle()
        assertTrue(prefs.getBoolean("run_light", false))
    }

    /** The clock by hand, with the main thread working in between, as on a phone. */
    private fun frames(ms: Long) = repeat((ms / 16).toInt()) { shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame() }

    private fun SemanticsNodeInteraction.performClickBriefly() = performTouchInput { down(center); advanceEventTime(80); up() }

    @Test fun endedByMistakeOrThrownAway() {
        show(On.HOME)
        tap("run_free_15")
        tap("run_end")
        tap("run_end_yes")
        tap("run_go_on")
        waitFor("run_pause")
        tap("run_end")
        tap("run_end_yes")
        tap("run_throw")
        assertTrue(live.state.value!!.ended)
        tap("run_throw_yes")
        waitFor("run_next")
        assertNull(live.state.value)
        assertTrue(runs().isEmpty())
    }

    @Test fun theLogDeletes() {
        give(MadeUpRuns.LOG)
        show(On.LOG)
        waitFor("run_c")
        waitFor("run_a")
        tap("run_delete_b")
        gone("run_b")
        assertEquals(listOf("c", "a"), runs().map { it.id })
    }

    @Test fun anySessionCanBeTheNext() {
        give()
        show(On.PLAN)
        tap("run_pick_m2c")
        until { state().progress.next!!.key == "m2c" }
    }

    @Test fun afterALongBreakItCanGoBack() {
        give("""[{"id":"o","at":"2027-03-08T18:00:00Z","day":"2027-03-08","session":"m1c","runSec":600,"totalSec":600,"km":2,"complete":true}]""", place = 3)
        show(On.HOME)
        says("run_advice", "a while ago")
        tap("run_back")
        until { state().progress.next!!.key == "m1a" }
    }

    @Test fun settingsAndFiles() {
        show(On.SETTINGS)
        waitFor("run_plan_starter")
        rule.onNodeWithTag("run_plan_mine").assertDoesNotExist()
        val file = File(app.cacheDir, "file.json")
        file.writeText(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, place = 3))
        vm.add(app.contentResolver, Uri.fromFile(file))
        waitFor("run_result")
        says("run_file_result", "Everything matches")
        waitFor("run_plan_mine")
        tap("run_goal_9h00")
        until { state().goal == "9h00" }
        tap("run_day_2")
        until { state().choices.days == listOf(1, 2, 3, 6) }
        listOf(1, 2, 3, 6).forEach { tap("run_day_$it"); rule.waitForIdle() }
        until { state().choices.days.size == 1 }
        tap("run_voice")
        until { !state().choices.voice }
        file.writeText("hello")
        vm.add(app.contentResolver, Uri.fromFile(file))
        says("run_file_result", "no running plan")
        val out = File(app.cacheDir, "out.json")
        out.writeText("")
        vm.save(app.contentResolver, Uri.fromFile(out))
        until { vm.file.value == RunsFile.Saved }
        assertTrue(out.readText().contains("dailyLifeRuns"))
    }

    @Test fun theRowOnToday() {
        give()
        show(On.ROW)
        says("run_row_text", "Today · Easy run · 1.1 km")
        vm.start(state().progress.next!!)
        says("run_row_text", "A run is going on")
        rule.onNodeWithTag("run_row").performClick()
        waitFor("run_now")
    }

    @Test @Config(qualifiers = "ar-w412dp-h2400dp", application = ArabicTodayTestApp::class) fun inArabic() {
        give(MadeUpRuns.LOG, place = 3)
        show(On.HOME, Lang.AR)
        says("run_what", "الجري الطويل · 3.3 كم")
        node("run_total_km").assertTextEquals("1.2 كم")
        tap("run_start")
        says("run_left", "بقي 1.30 كم")
    }
}
