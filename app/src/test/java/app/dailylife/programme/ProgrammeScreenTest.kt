package app.dailylife.programme



import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Text
import app.dailylife.core.settings.Lang
import app.dailylife.grow.GrowTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class ProgrammeScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    private lateinit var vm: ProgrammeViewModel
    private var backs = 0
    private var finishedShown = 0
    private var openedRun: String? = null

    private fun startRun(id: String = "wake-early", level: Level = Level.MEDIUM): String = runBlocking {
        container.programmes.start(container.programmeLibrary.programme(id)!!, level, true, null).getOrThrow().id
    }

    private fun run(runId: String): Run = runBlocking { container.programmes.runs().first().first { it.id == runId } }

    private fun newVm(runId: String) = ProgrammeViewModel(runId, container.programmes, container.programmeLibrary, container.photos, app.clock).also { vm = it }

    private fun showPage(runId: String) {
        val v = newVm(runId)
        rule.setContent { DailyLifeTheme(Lang.EN) { ProgrammeScreen(v, { backs++ }, { finishedShown++ }) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("programme_calendar")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun showFinished(runId: String) {
        val v = newVm(runId)
        rule.setContent { DailyLifeTheme(Lang.EN) { FinishedScreen(v, { backs++ }, { openedRun = it }) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("finished_days")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Polls a database condition without blocking the UI thread's queue for long (the UI work must keep running). */
    private fun awaitDb(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "Timed out waiting for $what" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun nextDay() {
        app.clock.advance(Duration.ofHours(24))
    }

    private fun tickDone(runId: String) = runBlocking { container.programmes.setDone(runId, true) }

    private fun calendarState(day: Int): String? =
        rule.onNodeWithTag("calendar_day_$day", useUnmergedTree = false).fetchSemanticsNode().config.getOrNull(CalendarDayState)

    @Test
    fun doneMarksTodayAndShowsUndo() {
        val id = startRun()
        showPage(id)
        rule.onNodeWithTag("programme_done").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("note_skip")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("note_skip").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("programme_undo")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(run(id).days.getValue(1).done)
        rule.onNodeWithTag("programme_done").assertTextContains("Done ✓", substring = true)

        rule.onNodeWithTag("programme_undo").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("programme_undo")).fetchSemanticsNodes().isEmpty() }
        assertFalse(run(id).days.getValue(1).done)
    }

    @Test
    fun noteSavedForToday() {
        val id = startRun()
        showPage(id)
        rule.onNodeWithTag("programme_note").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("note_input")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("note_input").performTextInput("Up at 6:20")
        // The sheet's lower edge sits outside the small test window, so a touch would miss; invoke the click directly.
        rule.onNodeWithTag("note_save").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("note_row_1")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("Up at 6:20", run(id).days.getValue(1).note)
        rule.onNodeWithTag("note_text_1").performScrollTo().assertTextContains("Up at 6:20", substring = true)
    }

    @Test
    fun calendarStatesMatchProgress() {
        val id = startRun()
        tickDone(id)
        nextDay() // day 2: not ticked, becomes missed
        nextDay() // day 3 is today
        showPage(id)
        assertEquals("DONE", calendarState(1))
        assertEquals("MISSED", calendarState(2))
        assertEquals("TODAY", calendarState(3))
        assertEquals("FUTURE", calendarState(4))
        assertEquals("FUTURE", calendarState(14))
    }

    @Test
    fun dayTurnsOverWhenScreenRefreshes() {
        val id = startRun()
        showPage(id)
        rule.onNodeWithTag("programme_day_chip").assertTextContains("Day 1 of 14", substring = true)
        nextDay()
        rule.runOnIdle { vm.refresh() }
        rule.waitUntil(HANG_GUARD_MS) { runCatching { rule.onNodeWithTag("programme_day_chip").assertTextContains("Day 2 of 14", substring = true) }.isSuccess }
        assertEquals("MISSED", calendarState(1))
        assertEquals("TODAY", calendarState(2))
    }

    @Test
    fun stopConfirmsAndEnds() {
        val id = startRun()
        showPage(id)
        rule.onNodeWithTag("programme_stop").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("programme_stop_confirm")).fetchSemanticsNodes().isNotEmpty() }
        // Nothing happens until confirmed.
        assertEquals(RunState.ACTIVE, run(id).state)
        rule.onNodeWithTag("programme_stop_confirm").performClick()
        awaitDb("stopped") { run(id).state == RunState.STOPPED }
        awaitDb("back") { backs == 1 }
        assertEquals(1, run(id).stoppedDay)
    }

    @Test
    fun stopAfterLastDayRecordsFinishedNotStopped() {
        val id = startRun("wake-early")
        repeat(15) { nextDay() }
        showPage(id)
        awaitDb("finished") { finishedShown > 0 || run(id).state != RunState.ACTIVE }
        assertEquals(RunState.FINISHED, run(id).state)
    }

    @Test
    fun stopOnAPastLastDayRunFinishesItInstead() {
        val id = startRun("wake-early")
        repeat(15) { nextDay() }
        val v = newVm(id)
        runBlocking { container.programmes.runs().first() }
        v.stop()
        awaitDb("finished not stopped") { run(id).state != RunState.ACTIVE }
        assertEquals(RunState.FINISHED, run(id).state)
        assertNull(run(id).stoppedDay)
    }

    @Test
    fun finishedShowsBadgeWhenEarned() {
        val id = startRun()
        repeat(12) { tickDone(id); nextDay() }
        repeat(3) { nextDay() }
        runBlocking { container.programmes.finishDue() }
        showFinished(id)
        rule.onNodeWithTag("finished_badge").assertTextEquals(container.programmeLibrary.programme("wake-early")!!.badgeName.en)
        rule.onNodeWithTag("finished_days").assertTextContains("12 / 14", substring = true)
        awaitDb("seen") { run(id).finishSeen }
    }

    @Test
    fun finishedWithoutBadgeIsCalm() {
        val id = startRun()
        repeat(9) { tickDone(id); nextDay() }
        repeat(6) { nextDay() }
        runBlocking { container.programmes.finishDue() }
        showFinished(id)
        rule.onNodeWithTag("finished_badge", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("finished_no_badge").assertTextContains("9 of 14", substring = true)
        rule.onNodeWithTag("finished_no_badge").assertTextContains("12 earns the badge", substring = true)
    }

    @Test
    fun tryNextLevelStartsNewRun() {
        val id = startRun("wake-early", Level.EASY)
        repeat(14) { tickDone(id); nextDay() }
        nextDay()
        runBlocking { container.programmes.finishDue() }
        showFinished(id)
        rule.onNodeWithTag("finished_next_level").assertTextContains("Try Medium level", substring = true).performClick()
        awaitDb("next run") { openedRun != null }
        val fresh = run(openedRun!!)
        assertEquals(Level.MEDIUM, fresh.level)
        assertEquals(RunState.ACTIVE, fresh.state)
        assertEquals("wake-early", fresh.programme.id)
        assertNull(fresh.days.values.firstOrNull { it.done })
    }

    @Test
    fun hardLevelOffersDoItAgain() {
        val id = startRun("wake-early", Level.HARD)
        repeat(15) { nextDay() }
        runBlocking { container.programmes.finishDue() }
        showFinished(id)
        rule.onNodeWithTag("finished_next_level").assertTextContains("Do it again", substring = true)
    }

    @Test
    fun nextLevelUsesTheNewestLibraryVersion() {
        val bundled = container.programmeLibrary.programme("wake-early")!!
        val old = bundled.copy(version = bundled.version - 1, title = Text("Old title", "قديم"))
        val id = runBlocking { container.programmes.start(old, Level.EASY, true, null).getOrThrow().id }
        runBlocking { container.programmes.stop(id) }
        val v = newVm(id)
        awaitDb("run loaded") { v.ui.value.loaded }
        val (outcome, newId) = runBlocking { v.startNext() }
        assertEquals(StartOutcome.OK, outcome)
        assertEquals(bundled, run(newId!!).programme)
    }

    @Test
    fun alreadyRunningProgrammeOpensTheExistingRun() {
        val id = startRun("wake-early", Level.EASY)
        repeat(15) { nextDay() }
        runBlocking { container.programmes.finishDue() }
        // The same programme is started again elsewhere before "Try next level" is pressed.
        val other = startRun("wake-early", Level.HARD)
        showFinished(id)
        rule.onNodeWithTag("finished_next_level").performClick()
        awaitDb("existing run opened") { openedRun != null }
        assertEquals(other, openedRun)
        rule.onAllNodes(hasTestTag("finished_blocked")).assertCountEquals(0)
    }

    @Test
    fun reminderCanBeChangedAndTurnedOffOnTheProgrammePage() {
        val id = runBlocking {
            container.programmes.start(container.programmeLibrary.programme("wake-early")!!, Level.MEDIUM, true, java.time.LocalTime.of(21, 0)).getOrThrow().id
        }
        showPage(id)
        rule.onNodeWithTag("programme_reminder").performScrollTo().assertTextContains("21:00")
        rule.onNodeWithTag("programme_reminder_off").performScrollTo().performClick()
        awaitDb("reminder off") { run(id).reminder == null }
        assertNull(run(id).reminder)
        rule.onNodeWithTag("programme_reminder").performScrollTo().assertTextContains("Off")
        rule.onAllNodes(hasTestTag("programme_reminder_off")).assertCountEquals(0)
    }

    @Test
    fun noReminderRowOnAFinishedRun() {
        val id = startRun("wake-early", Level.EASY)
        runBlocking { container.programmes.stop(id) }
        showPage(id)
        rule.onAllNodes(hasTestTag("programme_reminder")).assertCountEquals(0)
    }
}
