package app.dailylife.grow

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.Lang
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class GrowProgrammesTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    @Before fun noFreeRunningTicker() { GrowTicker.auto = false }
    @After fun restore() { GrowTicker.auto = true }

    private fun start(id: String, today: Boolean = true) = runBlocking {
        container.programmes.start(container.programmeLibrary.programme(id)!!, Level.MEDIUM, today, null).getOrThrow()
    }

    private lateinit var programmesVm: ProgrammesViewModel

    private fun show(lang: Lang = Lang.EN, waitFor: String = "grow_screen") {
        val grow = GrowViewModel(container.library, container.logs, container.settings, app.clock, container.challengeSession, newId = { "id" })
        val programmes = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos).also { programmesVm = it }
        rule.setContent { DailyLifeTheme(lang) { GrowScreen(grow, programmes = programmes, onOpenSkill = {}) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(waitFor), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun activeShowsHeroAndRows() {
        val first = start("wake-early")
        val second = start("read-daily", today = false)
        show(waitFor = "programme_card_${second.id}")
        rule.onNodeWithTag("programmes_active").assertExists()
        rule.onNodeWithTag("programmes_count").assertTextContains("2 of 3")
        // The first run is the hero (it has a dot strip); the other is a plain row.
        rule.onNodeWithTag("programme_card_${first.id}").assertExists()
        rule.onNodeWithTag("programme_dots_${first.id}", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithTag("programme_dots_${second.id}", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("programme_task_${first.id}", useUnmergedTree = true).assertTextContains("Today:", substring = true)
    }

    @Test
    fun dotStripShowsDoneMissedToday() {
        val run = start("wake-early")
        runBlocking { container.programmes.setDone(run.id, true) }
        app.clock.advance(Duration.ofDays(2)) // day 3: day 1 done, day 2 missed, day 3 is today
        show(waitFor = "programme_dots_${run.id}")
        rule.onAllNodesWithTag("dot_done", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("dot_missed", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("dot_today", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("dot_future", useUnmergedTree = true).assertCountEquals(run.programme.days - 3)
        rule.onNodeWithTag("programme_chip_${run.id}", useUnmergedTree = true).assertTextContains("Day 3 of ${run.programme.days}")
    }

    @Test
    fun refreshRecomputesTheDayAfterDaysAway() {
        val run = start("wake-early")
        show(waitFor = "programme_dots_${run.id}")
        rule.onNodeWithTag("programme_chip_${run.id}", useUnmergedTree = true).assertTextContains("Day 1 of ${run.programme.days}")
        app.clock.advance(Duration.ofDays(2))
        rule.runOnIdle { programmesVm.refresh() }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodesWithTag("dot_missed", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        rule.onNodeWithTag("programme_chip_${run.id}", useUnmergedTree = true).assertTextContains("Day 3 of ${run.programme.days}")
        rule.onAllNodesWithTag("dot_today", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun topicFilterNarrowsLibrary() {
        // The view model's initial state already lists the library but has no topics yet: wait for the pills.
        show(waitFor = "topic_SLEEP")
        rule.onNodeWithTag("library_row_wake-early").assertExists()
        rule.onNodeWithTag("library_row_read-daily").assertExists()
        rule.onNodeWithTag("topic_SLEEP").performScrollTo().performClick()
        rule.onNodeWithTag("library_row_wake-early").assertExists()
        rule.onAllNodesWithTag("library_row_read-daily").assertCountEquals(0)
        rule.onNodeWithTag("topic_ALL").performScrollTo().performClick()
        rule.onNodeWithTag("library_row_read-daily").assertExists()
    }

    @Test
    fun startsTomorrowCardSaysSo() {
        val run = start("wake-early", today = false)
        show(waitFor = "programme_card_${run.id}")
        rule.onNodeWithTag("programme_chip_${run.id}", useUnmergedTree = true).assertTextContains("Starts tomorrow")
        rule.onAllNodesWithTag("programme_task_${run.id}", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithTag("dot_done", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithTag("dot_future", useUnmergedTree = true).assertCountEquals(run.programme.days)
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp")
    fun arabicGrowMirrors() {
        val run = start("wake-early")
        runBlocking { container.programmes.setDone(run.id, true) }
        show(Lang.AR, waitFor = "programme_dots_${run.id}")
        rule.onNodeWithText("برامجي").assertExists()
        // Day 1 (done) sits at the right of the strip and the last day at the left.
        val done = rule.onNodeWithTag("dot_done", useUnmergedTree = true).getBoundsInRoot()
        val last = rule.onAllNodesWithTag("dot_future", useUnmergedTree = true)[run.programme.days - 2].getBoundsInRoot()
        assertTrue("done ${done.left} should be right of future ${last.left}", done.left > last.left)
    }
}
