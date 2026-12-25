package app.dailylife.grow

import app.dailylife.TestBase
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.PracticeEntry
import app.dailylife.lock.MutableClock
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")
private val Today = LocalDate.of(2027, 3, 20)

class GrowTestApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T13:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true) } }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class GrowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    @Before fun noFreeRunningTicker() { GrowTicker.auto = false }
    @After fun restore() { GrowTicker.auto = true }

    private var ids = 0
    private fun vm() = GrowViewModel(container.library, container.logs, container.settings, app.clock, container.challengeSession, newId = { "id${ids++}" })

    private lateinit var shown: GrowViewModel

    /** Moves the injected clock and lets the screen read it, as its one-second ticker would. */
    private fun advance(d: Duration) {
        app.clock.advance(d)
        rule.runOnIdle { shown.tick() }
        rule.waitForIdle()
    }

    private fun showGrow(vm: GrowViewModel = vm(), onOpen: (String) -> Unit = {}): GrowViewModel {
        shown = vm
        rule.setContent { DailyLifeTheme(Lang.EN) { GrowScreen(vm, onOpenSkill = onOpen) } }
        waitFor("challenge_text")
        return vm
    }

    private fun showSkill(id: String): GrowViewModel {
        val vm = vm()
        shown = vm
        rule.setContent { DailyLifeTheme(Lang.EN) { SkillScreen(vm, id) {} } }
        waitFor("skill_screen")
        return vm
    }

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun text(tag: String) =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    /** The state is worked out off the main thread, so it arrives a moment after the tap. */
    private fun waitForText(tag: String, expected: String) {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size == 1 && text(tag) == expected }
    }

    private fun click(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performClick() }
    private fun sheetClick(tag: String) { rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick) }

    private fun challenges(from: LocalDate = Today.minusDays(100), to: LocalDate = Today) =
        runBlocking { container.logs.logs(from, to).first().challenges }

    private fun practice() = runBlocking { container.logs.logs(Today, Today).first().practice }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean): T {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
        return read()
    }

    private fun seedSkill(vararg done: Boolean, id: String = "cooking") = runBlocking {
        container.library.saveSkill(
            Skill(id, "Cooking", done.mapIndexed { i, d -> SkillStep("s$i", "Step $i", d) }),
        )
    }

    private val todaysIdea get() = ChallengePicker.forDate(Today, emptySet(), 0)

    @Test
    fun challengeStartRunsFifteenMinutes() {
        showGrow()
        assertEquals(todaysIdea.en, text("challenge_text"))
        click("challenge_start")
        rule.waitForIdle()
        waitForText("challenge_countdown", "15:00")
        // Time passes on the injected clock; the start instant is kept, so it does not drift.
        advance(Duration.ofSeconds(75))
        waitForText("challenge_countdown", "13:45")
        // Done is available before 0:00 and opens a note field.
        waitFor("challenge_finish")
        click("challenge_finish")
        rule.onNodeWithTag("challenge_note").performTextInput("Went well")
        click("challenge_save")
        val saved = eventually({ challenges() }) { it.isNotEmpty() }.single()
        assertEquals(ChallengeEntry(Today, todaysIdea.id, null, todaysIdea.en, true, "Went well"), saved)
        waitFor("challenge_done_card")
        rule.onAllNodesWithTag("challenge_start").assertCountEquals(0)
        rule.onAllNodesWithTag("challenge_another").assertCountEquals(0)
        assertEquals("Went well", text("challenge_done_note"))
    }

    @Test
    fun countdownEndsOnTimeUpAndStaysOnDone() {
        showGrow()
        click("challenge_start")
        waitForText("challenge_countdown", "15:00")
        advance(Duration.ofMinutes(16))
        waitForText("challenge_countdown", "Time — how did it go?")
        rule.onNodeWithTag("challenge_finish").assertExists()
    }

    @Test
    fun anotherIdeaChangesSuggestionAndStaysForTheDay() {
        showGrow()
        click("challenge_another")
        rule.waitUntil(HANG_GUARD_MS) { text("challenge_text") == ChallengePicker.forDate(Today, emptySet(), 1).en }
        assertTrue(challenges().isEmpty())
    }

    @Test
    fun ownChallenge() {
        showGrow()
        click("challenge_own")
        rule.onNodeWithTag("challenge_own_field").performTextInput("  Call my uncle  ")
        click("challenge_own_save")
        val saved = eventually({ challenges() }) { it.isNotEmpty() }.single()
        assertEquals(ChallengeEntry(Today, null, null, "Call my uncle", false, ""), saved)
        rule.waitUntil(HANG_GUARD_MS) { text("challenge_text") == "Call my uncle" }
    }

    @Test
    fun skillPathShowsNextStep() {
        seedSkill(true, true, true, false)
        showSkill("cooking")
        rule.onNodeWithTag("step_next_s3").assertExists()
        rule.onNodeWithTag("step_practise").assertExists()
        rule.onAllNodesWithTag("step_done_s0").assertCountEquals(1)
        rule.onAllNodesWithTag("step_done_s2").assertCountEquals(1)
    }

    @Test
    fun practiseLogsAndCanComplete() {
        seedSkill(true, false)
        showSkill("cooking")
        click("step_practise")
        rule.onNodeWithTag("practise_minutes").performTextInput("25")
        rule.onNodeWithTag("practise_note").performTextInput("Burnt the onions")
        click("practise_save")
        assertEquals(
            listOf(PracticeEntry(Today, "cooking", "s1", 25, "Burnt the onions")),
            eventually({ practice() }) { it.isNotEmpty() },
        )
        click("step_finish")
        val skill = eventually({ runBlocking { container.library.skills.first() }.single() }) { it.nextStep() == null }
        assertEquals(2 to 2, skill.progress())
        waitFor("skill_all_done")
    }

    @Test
    fun practiseNeedsPositiveMinutes() {
        seedSkill(false)
        showSkill("cooking")
        click("step_practise")
        rule.onNodeWithTag("practise_minutes").performTextInput("0")
        click("practise_save")
        rule.waitForIdle()
        assertTrue(practice().isEmpty())
    }

    @Test
    fun useStepAsChallenge() {
        seedSkill(true, false)
        showSkill("cooking")
        click("step_use")
        val saved = eventually({ challenges() }) { it.isNotEmpty() }.single()
        assertEquals(ChallengeEntry(Today, null, "s1", "Step 1", false, ""), saved)
    }

    @Test
    fun useStepHiddenWhenTodayIsDone() {
        seedSkill(false)
        runBlocking { container.logs.saveChallenge(ChallengeEntry(Today, "new-route", null, "x", true, "")) }
        showSkill("cooking")
        rule.onNodeWithTag("step_next_s0").assertExists()
        rule.onAllNodesWithTag("step_use").assertCountEquals(0)
    }

    @Test
    fun savingAChallengeReplacesTheDaysEntry() {
        runBlocking {
            container.logs.saveChallenge(ChallengeEntry(Today, "new-route", null, "a", false, ""))
            container.logs.saveChallenge(ChallengeEntry(Today, null, null, "b", true, "n"))
        }
        assertEquals(listOf(ChallengeEntry(Today, null, null, "b", true, "n")), challenges())
    }

    @Test
    fun addSkillWithSteps() {
        showGrow()
        click("add_skill")
        rule.onNodeWithTag("skill_name").performTextInput("  Swimming ")
        rule.onNodeWithTag("skill_steps").performTextInput("Float\n\n Kick \nBreathe")
        sheetClick("skill_save")
        val skill = eventually({ runBlocking { container.library.skills.first() } }) { it.isNotEmpty() }.single()
        assertEquals("Swimming", skill.name)
        assertEquals(listOf("Float", "Kick", "Breathe"), skill.steps.map { it.title })
        assertEquals(0 to 3, skill.progress())
        assertEquals(4, (listOf(skill.id) + skill.steps.map { it.id }).distinct().size)
    }

    @Test
    fun parseNewSkillRules() {
        assertNull(parseNewSkill("  ", "a"))
        assertNull(parseNewSkill("x", " \n "))
        assertNull(parseNewSkill("x", (1..21).joinToString("\n") { "s$it" }))
        assertEquals(20, parseNewSkill("x", (1..20).joinToString("\n") { "s$it" })!!.steps.size)
    }

    @Test
    fun historyListsPastChallenges() {
        runBlocking {
            val l = container.logs
            l.saveChallenge(ChallengeEntry(Today.minusDays(70), null, null, "too old", true, ""))
            l.saveChallenge(ChallengeEntry(Today.minusDays(59), null, null, "oldest kept", true, ""))
            l.saveChallenge(ChallengeEntry(Today.minusDays(3), null, null, "middle", false, ""))
            l.saveChallenge(ChallengeEntry(Today.minusDays(1), null, null, "newest", true, ""))
        }
        val vm = showGrow()
        rule.waitUntil(HANG_GUARD_MS) { vm.state.value?.history?.size == 3 }
        assertEquals(listOf("newest", "middle", "oldest kept"), vm.state.value!!.history.map { it.text })
        rule.onNodeWithTag("history").performScrollTo()
        rule.onAllNodesWithTag("history_item").assertCountEquals(3)
    }

    @Test
    fun recentlyDoneIdeasAreSkippedInThePick() {
        val first = todaysIdea
        runBlocking { container.logs.saveChallenge(ChallengeEntry(Today.minusDays(2), first.id, null, "x", true, "")) }
        showGrow()
        val expected = ChallengePicker.forDate(Today, setOf(first.id), 0)
        rule.waitUntil(HANG_GUARD_MS) { text("challenge_text") == expected.en }
        assertTrue(expected.id != first.id)
    }

    @Test
    fun openingASkillReportsItsId() {
        seedSkill(false)
        var opened: String? = null
        showGrow(onOpen = { opened = it })
        waitFor("skill_row_cooking")
        click("skill_row_cooking")
        assertEquals("cooking", opened)
    }

    /** A thumb that lands 22 dp above or below the middle still counts: the touch area is 48 dp whatever is drawn. */
    private fun tapNear(tag: String, down: Int) {
        rule.onNodeWithTag(tag).performScrollTo().performTouchInput { click(Offset(center.x, center.y + down.dp.toPx())) }
    }

    @Test
    fun theChallengeButtonsTakeAThumb() {
        showGrow()
        tapNear("challenge_another", 22)
        rule.waitUntil(HANG_GUARD_MS) { text("challenge_text") == ChallengePicker.forDate(Today, emptySet(), 1).en }
        tapNear("challenge_own", 22)
        waitFor("challenge_own_field")
    }

    @Test
    fun theBackArrowOfASkillTakesAThumb() {
        seedSkill(false)
        var back = 0
        val vm = vm()
        rule.setContent { DailyLifeTheme(Lang.EN) { SkillScreen(vm, "cooking") { back++ } } }
        waitFor("skill_back")
        rule.onNodeWithTag("skill_back").performTouchInput { click(Offset(center.x, center.y + 22.dp.toPx())) }
        assertEquals(1, back)
    }
}
