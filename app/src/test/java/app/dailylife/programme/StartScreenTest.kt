package app.dailylife.programme

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.settings.Lang
import app.dailylife.grow.GrowTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class StartScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    private fun programme(id: String): Programme = container.programmeLibrary.programme(id)!!

    private var started = 0

    private fun show(p: Programme) {
        val vm = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { StartScreen(p, vm, app.clock, onBack = {}, onOpenRun = {}, onStarted = { started++ }) }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_go")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun startOthers(vararg ids: String) = runBlocking {
        ids.forEach { container.programmes.start(programme(it), Level.EASY, true, null).getOrThrow() }
    }

    @Test
    fun threeLevelsWithTargets() {
        val p = programme("wake-early")
        show(p)
        Level.values().forEach { l ->
            rule.onNodeWithTag("start_level_${l.name}").performScrollTo()
                .assertTextContains(p.levels.getValue(l).target.en, substring = true)
        }
    }

    @Test
    fun defaultLevelIsMedium() {
        show(programme("wake-early"))
        rule.onNodeWithTag("start_level_MEDIUM").assertIsSelected()
        rule.onNodeWithTag("start_level_EASY").performScrollTo().performClick()
        rule.onNodeWithTag("start_level_EASY").assertIsSelected()
    }

    @Test
    fun startCreatesRunAndReturns() {
        show(programme("wake-early"))
        rule.onNodeWithTag("start_go").performScrollTo().performClick()
        // The run is written first and onStarted fires after the write returns: wait for both.
        rule.waitUntil(HANG_GUARD_MS) { started == 1 && runBlocking { container.programmes.active().first().isNotEmpty() } }
        val run = runBlocking { container.programmes.active().first() }.single()
        assertEquals("wake-early", run.programme.id)
        assertEquals(Level.MEDIUM, run.level)
        assertEquals(1, started)
        assertEquals(LocalDate.of(2027, 3, 20), run.start)
    }

    @Test
    fun blockedWhenThreeActive() {
        startOthers("read-daily", "get-fit", "type-faster")
        show(programme("wake-early"))
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_blocked")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("start_blocked").performScrollTo()
        rule.onNodeWithTag("start_go").performScrollTo().assertIsNotEnabled()
        assertEquals(0, started)
    }

    @Test
    fun refusedStartStaysOnTheScreen() {
        val vm = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos)
        startOthers("read-daily", "get-fit", "type-faster")
        // The view model's own answer comes from the repository, not from older screen state.
        val check = runBlocking { vm.start("wake-early", Level.MEDIUM, true, null) }
        assertEquals(StartOutcome.LIMIT_REACHED, check)
        assertEquals(3, runBlocking { container.programmes.active().first() }.size)
        show(programme("wake-early"))
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_blocked")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, started)
    }

    @Test
    fun tomorrowDefaultAfter6pm() {
        app.clock.advance(Duration.ofHours(6)) // 19:00 in London
        show(programme("wake-early"))
        rule.onNodeWithTag("start_tomorrow").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("start_go").assertTextContains("Start tomorrow", substring = true).assertIsEnabled()
    }

    @Test
    fun todayByDefaultBefore6pm() {
        show(programme("wake-early"))
        rule.onNodeWithTag("start_today").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("start_go").assertTextContains("Start today", substring = true)
    }

    @Test
    fun nightlyProgrammeDefaultsToTonightEvenAfter6pm() {
        app.clock.advance(Duration.ofHours(6))
        show(programme("no-shorts-in-bed"))
        rule.onNodeWithTag("start_today").performScrollTo().assertIsSelected()
        rule.onNodeWithTag("start_go").assertTextContains("Start tonight", substring = true)
    }

    @Test
    fun startedRunHasItsReminderArmedAndTheScreenStaysPut() {
        val p = programme("wake-early")
        var opened = 0
        val vm = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { StartScreen(p, vm, app.clock, onBack = {}, onOpenRun = { opened++ }, onStarted = { started++ }) }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_go")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("start_go").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { started == 1 }
        rule.waitForIdle()
        assertEquals(0, opened)
        val alarms = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms
        assertEquals(1, alarms.count { org.robolectric.Shadows.shadowOf(it.operation).requestCode == 201 })
    }

    /** A repository whose start fails with a database-style error. */
    private class FailingRepo(db: app.dailylife.data.AppDatabase, clock: java.time.Clock) : ProgrammeRepository(db, clock, { "x" }) {
        override suspend fun start(p: Programme, level: Level, startsToday: Boolean, reminder: java.time.LocalTime?): Result<Run> =
            throw IllegalStateException("disk full")
    }

    @Test
    fun failedStartShowsAMessageAndCanBeRetried() {
        val vm = ProgrammesViewModel(FailingRepo(container.db, app.clock), container.programmeLibrary, app.clock, container.photos)
        rule.setContent {
            DailyLifeTheme(Lang.EN) { StartScreen(programme("wake-early"), vm, app.clock, onBack = {}, onOpenRun = {}, onStarted = { started++ }) }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_go")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("start_go").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("start_failed")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("start_failed").assertTextContains("Couldn't start", substring = true)
        rule.onNodeWithTag("start_go").performScrollTo().assertIsEnabled()
        assertEquals(0, started)
    }
}
