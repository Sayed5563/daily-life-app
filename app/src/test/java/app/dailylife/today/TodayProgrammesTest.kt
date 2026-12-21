package app.dailylife.today

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.lock.MutableClock
import app.dailylife.programme.Run
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")

/** Setup done, in Leeds, Student day, on a clock the test can move. */
class TodayProgrammesTestApp : DailyLifeApp() {
    val clock = MutableClock(Instant.parse("2027-03-20T13:42:00Z"), London)
    override fun createContainer(): AppContainer = AppContainer(this, clock).also { c ->
        runBlocking {
            c.settings.update {
                it.copy(
                    setupDone = true, place = Place("Leeds", Coordinates(53.8008, -1.5491), London),
                    week = DayOfWeek.entries.associateWith { DayTemplate.STUDENT }, lang = Lang.EN,
                )
            }
            c.plan.seedIfEmpty()
        }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = TodayProgrammesTestApp::class)
class TodayProgrammesTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TodayProgrammesTestApp>()
    private val container get() = app.container
    private lateinit var programmes: ProgrammesViewModel
    private var opened: String? = null

    private fun start(id: String, today: Boolean = true): Run = runBlocking {
        container.programmes.start(container.programmeLibrary.programme(id)!!, Level.MEDIUM, today, null).getOrThrow()
    }

    private fun run(id: String): Run = runBlocking { container.programmes.runs().first().first { it.id == id } }

    private fun show() {
        val c = container
        val vm = TodayViewModel(c.settings, c.plan, c.logs, c.clock, c.challengeSession, SystemChecks({ true }, { true }, { true }), newId = { "new-block" })
        programmes = ProgrammesViewModel(c.programmes, c.programmeLibrary, c.clock, c.photos)
        rule.setContent { DailyLifeTheme(Lang.EN) { TodayScreen(vm, onSetCity = {}, programmes = programmes, onOpenRun = { opened = it }) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("countdown")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun cardPerActiveRun() {
        val a = start("wake-early")
        val b = start("read-daily")
        show()
        waitFor("today_programme_${b.id}")
        rule.onNodeWithTag("today_programme_${a.id}").assertExists()
        rule.onNodeWithTag("today_programme_${b.id}").assertExists()
        rule.onNodeWithTag("today_programme_day_${a.id}", useUnmergedTree = true).assertTextContains("Day 1 of ${a.programme.days}", substring = true)
    }

    @Test
    fun noRunsNoCards() {
        show()
        rule.onAllNodesWithTag("today_programmes").assertCountEquals(0)
    }

    @Test
    fun doneFromTodayMarksRun() {
        val r = start("wake-early")
        show()
        waitFor("today_programme_done_${r.id}")
        rule.onNodeWithTag("today_programme_done_${r.id}").performScrollTo().performClick()
        // The same note prompt as the programme page; skipping it keeps the tick.
        waitFor("note_skip")
        rule.onNodeWithTag("note_skip").performSemanticsAction(SemanticsActions.OnClick)
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (run(r.id).days[1]?.done != true) {
            check(System.currentTimeMillis() < end) { "Done was not saved" }
            rule.waitForIdle(); Thread.sleep(50)
        }
        rule.onNodeWithTag("today_programme_task_${r.id}", useUnmergedTree = true).assertExists()
        // A second tap un-ticks today.
        rule.onNodeWithTag("today_programme_done_${r.id}").performScrollTo().performClick()
        val end2 = System.currentTimeMillis() + HANG_GUARD_MS
        while (run(r.id).days[1]?.done == true) {
            check(System.currentTimeMillis() < end2) { "Undo was not saved" }
            rule.waitForIdle(); Thread.sleep(50)
        }
        assertFalse(run(r.id).days.getValue(1).done)
    }

    @Test
    fun notStartedCardSaysStartsTomorrow() {
        val r = start("wake-early", today = false)
        show()
        waitFor("today_programme_${r.id}")
        rule.onNodeWithTag("today_programme_task_${r.id}", useUnmergedTree = true).assertTextContains("Starts tomorrow", substring = true)
        rule.onAllNodesWithTag("today_programme_done_${r.id}", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithTag("today_programme_day_${r.id}", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun cardMovesToTheNextDayWhenTodayComesBackToTheFront() {
        val r = start("wake-early")
        show()
        waitFor("today_programme_day_${r.id}")
        rule.onNodeWithTag("today_programme_day_${r.id}", useUnmergedTree = true).assertTextContains("Day 1 of", substring = true)
        app.clock.advance(Duration.ofDays(2))
        rule.runOnIdle { programmes.refresh() }
        rule.waitUntil(HANG_GUARD_MS) {
            runCatching { rule.onNodeWithTag("today_programme_day_${r.id}", useUnmergedTree = true).assertTextContains("Day 3 of", substring = true) }.isSuccess
        }
    }

    @Test
    fun tappingTheCardOpensTheRun() {
        val r = start("wake-early")
        show()
        waitFor("today_programme_${r.id}")
        rule.onNodeWithTag("today_programme_task_${r.id}", useUnmergedTree = true).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(r.id, opened)
        assertTrue(run(r.id).days.values.none { it.done })
    }
}
