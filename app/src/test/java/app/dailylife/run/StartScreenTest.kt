package app.dailylife.run

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunRecord
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.me.settings.FeatureSwitch
import app.dailylife.stopForTest
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.MessageHostView
import app.dailylife.ui.motion.rememberMessageHost
import app.dailylife.ui.theme.DailyLifeTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Today is Saturday 20 March 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2600dp", application = TodayTestApp::class)
class StartScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private enum class On { HOME, START, SETTINGS }

    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val repo get() = app.container.runs
    private val vm by lazy { RunViewModel(repo, app.container.live, app.container.settings, app.container.clock, training = app.container.training) }
    private var page by mutableStateOf(On.HOME)

    @After fun tearDown() { vm.stopForTest(); app.container.db.close() }

    private fun show(on: On = On.HOME) {
        page = on
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                val host = rememberMessageHost()
                CompositionLocalProvider(LocalMessages provides host) {
                    Box {
                        when (page) {
                            On.HOME -> RunScreen(vm, {}, {}, {}, { page = On.SETTINGS }, onFindStart = { page = On.START })
                            On.START -> StartScreen(vm) { page = On.HOME }
                            On.SETTINGS -> RunSettingsScreen(vm, { page = On.START }) { page = On.HOME }
                        }
                        MessageHostView(host)
                    }
                }
            }
        }
    }

    private fun choices() = runBlocking { repo.state.first().choices }
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun until(ok: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); ok() }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = until { there(tag) }
    private fun says(tag: String, text: String) = until { runCatching { node(tag).assertTextContains(text, substring = true) }.isSuccess }
    private fun tap(tag: String) { waitFor(tag); rule.onNodeWithTag(tag).performScrollTo().performClick() }
    private fun ran(n: Int, effort: Int, day: LocalDate = LocalDate.of(2027, 3, 10 + n)) = runBlocking {
        repo.restore(RunRecord("r$n", n.toLong(), day, "w1-E", RunKind.EASY, 1, 1200, 1800, effort = effort))
    }

    @Test fun fiveAnswersSetThePlanAndTheExercises() {
        show()
        says("run_week", "Week 1 of 12")
        tap("start_open")
        says("start_step", "Question 1 of 5")
        tap("start_RUN_3")
        tap("start_LATELY_2")
        tap("start_PUSH_0")
        tap("start_before")
        says("start_question", "push-ups")
        tap("start_PUSH_2")
        tap("start_HOLD_1")
        tap("start_PAIN_0")
        says("start_week", "Week 5")
        says("start_now_at", "week 1")
        tap("start_harder")
        says("start_week", "Week 6")
        tap("start_easier")
        says("start_week", "Week 5")
        tap("start_here")
        says("run_week", "Week 5 of 12")
        says("run_what", "Easy run")
        until { !there("start_card") }
        assertEquals(SavedPlace(1, 8), choices().train.places["PUSH"])
        assertEquals("2027-03-20", choices().start.day)
        waitFor("message_action")
        rule.onNodeWithTag("message_action").performClick()
        says("run_week", "Week 1 of 12")
        waitFor("start_card")
        assertEquals(emptyMap<String, SavedPlace>(), choices().train.places)
    }

    @Test fun painBeginsSoftlyAndSaysSo() {
        show(On.START)
        listOf("start_RUN_4", "start_LATELY_3", "start_PUSH_3", "start_HOLD_3", "start_PAIN_1").forEach(::tap)
        says("start_week", "Week 1")
        waitFor("start_note_pain")
        node("start_easier").assertIsNotEnabled()
    }

    @Test fun notNowIsRespectedAndTheSettingsStillAsk() {
        show()
        tap("start_later")
        until { !there("start_card") }
        page = On.SETTINGS
        tap("settings_find_start")
        waitFor("start_question")
        assertTrue(choices().start.later)
    }

    @Test fun onlyWhatIsShownIsAskedAbout() {
        runBlocking { FeatureSwitch(app, app.container).hide(Feature.WORKOUTS) }
        show(On.START)
        says("start_step", "of 3")
        listOf("start_RUN_2", "start_LATELY_3", "start_PAIN_0").forEach(::tap)
        says("start_week", "Week 3")
        tap("start_here")
        until { choices().starterAt == 6 }
        assertEquals(emptyMap<String, SavedPlace>(), choices().train.places)
    }

    @Test fun twoVeryEasyRunsOfferToJumpAhead() {
        ran(1, 1); ran(2, 1)
        show()
        says("run_jump_text", "Jump ahead to week 2?")
        tap("run_jump")
        says("run_week", "Week 2 of 12")
        until { !there("run_jump") }
        ran(3, 1)
        rule.waitForIdle()
        assertFalse("one more is not two", there("run_jump"))
    }

    @Test fun twoVeryHardRunsOfferToGoBackAndStayingIsRemembered() {
        runBlocking { repo.move { it.toWeek(3) } }
        ran(1, 5); ran(2, 5)
        show()
        waitFor("run_ease_text")
        tap("run_stay")
        until { !there("run_ease_text") }
        says("run_week", "Week 3 of 12")
        assertEquals(2L, choices().start.seen)
    }

    @Test fun theStartIsInTheCopyAndOldCopiesStillRead() = runBlocking {
        vm.ui.first { it != null }
        repo.change { it.choices.copy(start = StartChoice("2027-03-01", false, 7), starterAt = 12) }
        val copy = repo.save()
        withContext(Dispatchers.IO) { app.container.db.clearAllTables() }
        repo.add(copy)
        assertEquals(StartChoice("2027-03-01", false, 7), choices().start)
        assertEquals(StartChoice(), RunJson.decodeFromString(RunChoices.serializer(), """{"starterAt":3}""").start)
    }
}
