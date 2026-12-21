package app.dailylife.me

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.programme.Level
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.learn.LearnBadge
import app.dailylife.learn.LearnFixture
import app.dailylife.lock.MutableClock
import app.dailylife.data.LearnPathDoneEntity
import java.time.LocalDate
import org.junit.After
import app.dailylife.programme.HistoryScreen
import app.dailylife.programme.Run
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.setup.FakeLocationFinder
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")

class BadgesTestApp : DailyLifeApp() {
    val clock = MutableClock(Instant.parse("2027-10-14T10:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true, place = Place("Leeds", Coordinates(53.8008, -1.5491), London)) } }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = BadgesTestApp::class)
class BadgesTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<BadgesTestApp>()
    private val container get() = app.container
    private var opened: Pair<String, Boolean>? = null

    /** Runs a programme to its end, ticking the first [doneDays] days, and finishes it. */
    private fun complete(id: String, level: Level, doneDays: Int): Run = runBlocking {
        val run = container.programmes.start(container.programmeLibrary.programme(id)!!, level, true, null).getOrThrow()
        for (d in 1..run.programme.days) {
            if (d <= doneDays) container.programmes.setDone(run.id, true)
            app.clock.advance(Duration.ofHours(24))
        }
        container.programmes.finishDue()
        run
    }

    private fun programmesVm() = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos)

    private fun showMe(programmes: ProgrammesViewModel, learnBadges: List<LearnBadge> = emptyList(), onOpen: (String) -> Unit = {}) {
        val vm = MeViewModel(
            container.settings, container.logs, container.plan, FakeLocationFinder(), { emptyList() }, { }, app.clock,
        )
        rule.setContent { DailyLifeTheme(Lang.EN) { MeScreen(vm, onOpen = onOpen, programmes = programmes, learnBadges = learnBadges) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("badges")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun earnedRunShowsMedal() {
        val run = complete("wake-early", Level.MEDIUM, doneDays = 12)
        showMe(programmesVm())
        waitFor("badge_${run.id}")
        rule.onNodeWithTag("badge_name_${run.id}", useUnmergedTree = true).assertTextContains(run.programme.badgeName.en, substring = true)
        // Medium, and the run's last day (14 days from 14 October).
        rule.onNodeWithTag("badge_meta_${run.id}", useUnmergedTree = true).assertTextContains("Medium · 27 Oct 2027", substring = true)
        rule.onAllNodesWithTag("badges_empty").assertCountEquals(0)
    }

    @Test
    fun unearnedFinishedHasNoMedal() {
        val run = complete("wake-early", Level.EASY, doneDays = 11) // 12 needed
        showMe(programmesVm())
        waitFor("badges_empty")
        rule.onAllNodesWithTag("badge_${run.id}", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun emptyState() {
        showMe(programmesVm())
        rule.onNodeWithTag("badges_empty", useUnmergedTree = true).assertTextContains("Finish a programme", substring = true)
    }

    @Test
    fun allProgrammesLinkOpensHistory() {
        showMe(programmesVm()) { opened = it to true }
        rule.onNodeWithTag("badges_all").performScrollTo().performClick()
        assertEquals(Routes.PROGRAMME_HISTORY, opened?.first)
    }

    @Test
    fun historyListsFinishedAndStopped() {
        val finished = complete("wake-early", Level.MEDIUM, doneDays = 12)
        val stopped = runBlocking {
            val r = container.programmes.start(container.programmeLibrary.programme("read-daily")!!, Level.EASY, true, null).getOrThrow()
            app.clock.advance(Duration.ofHours(48)) // day 3
            container.programmes.stop(r.id)
            r
        }
        val vm = programmesVm()
        rule.setContent { DailyLifeTheme(Lang.EN) { HistoryScreen(vm, onBack = {}, onOpen = { id, fin -> opened = id to fin }) } }
        waitFor("history_row_${finished.id}")
        rule.onNodeWithTag("history_row_${stopped.id}").assertExists()
        rule.onNodeWithTag("history_summary_${stopped.id}", useUnmergedTree = true).assertTextContains("Stopped on day 3", substring = true)
        rule.onNodeWithTag("history_summary_${finished.id}", useUnmergedTree = true).assertTextContains("Finished", substring = true)
        rule.onNodeWithTag("history_row_${finished.id}").performClick()
        assertEquals(finished.id to true, opened)
        rule.onNodeWithTag("history_row_${stopped.id}").performClick()
        assertEquals(stopped.id to false, opened)
    }

    @Test
    fun historyEmpty() {
        val vm = programmesVm()
        rule.setContent { DailyLifeTheme(Lang.EN) { HistoryScreen(vm, onBack = {}, onOpen = { _, _ -> }) } }
        waitFor("history_empty")
    }

    private val fixtures = mutableListOf<LearnFixture>()

    @After
    fun closeFixtures() = fixtures.forEach { it.close() }

    private fun badges(f: LearnFixture): List<LearnBadge> {
        fixtures += f
        f.await("learn ui") { f.learn.ui.value != null }
        return f.learn.badges.value
    }

    @Test
    fun learnMedalShownByPathName() {
        val f = LearnFixture()
        runBlocking { f.db.learnDao().insertPathDone(LearnPathDoneEntity(f.path.id, LocalDate.of(2027, 1, 12).toEpochDay())) }
        f.await("badge") { f.learn.badges.value.isNotEmpty() }
        val list = badges(f)
        showMe(programmesVm(), learnBadges = list)
        rule.onNodeWithTag("learn_badge_name_${f.path.id}", useUnmergedTree = true).assertTextContains(f.path.title.en)
        rule.onNodeWithTag("learn_badge_meta_${f.path.id}", useUnmergedTree = true).assertTextContains("12 Jan 2027", substring = true)
        rule.onAllNodesWithTag("badges_empty").assertCountEquals(0)
    }

    @Test
    fun badgeKeptWhenPathRemoved() {
        val f = LearnFixture()
        runBlocking { f.db.learnDao().insertPathDone(LearnPathDoneEntity("gone-path", LocalDate.of(2027, 1, 5).toEpochDay())) }
        f.await("badge") { f.learn.badges.value.isNotEmpty() }
        showMe(programmesVm(), learnBadges = badges(f))
        rule.onNodeWithTag("learn_badge_name_gone-path", useUnmergedTree = true).assertTextContains("gone-path")
    }

    @Test
    fun emptyLineOnlyWhenNoBadgesAtAll() {
        val f = LearnFixture()
        runBlocking { f.db.learnDao().insertPathDone(LearnPathDoneEntity(f.path.id, LocalDate.of(2027, 1, 12).toEpochDay())) }
        f.await("badge") { f.learn.badges.value.isNotEmpty() }
        val earned = badges(f)
        val shown = androidx.compose.runtime.mutableStateOf(emptyList<LearnBadge>())
        val meVm = MeViewModel(container.settings, container.logs, container.plan, FakeLocationFinder(), { emptyList() }, { }, app.clock)
        val programmes = programmesVm()
        rule.setContent { DailyLifeTheme(Lang.EN) { MeScreen(meVm, onOpen = {}, programmes = programmes, learnBadges = shown.value) } }
        waitFor("badges_empty")
        // A learn medal alone is enough to hide the line.
        shown.value = earned
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("badges_empty"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
    }
}
