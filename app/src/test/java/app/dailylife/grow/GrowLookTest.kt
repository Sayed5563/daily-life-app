package app.dailylife.grow

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class GrowLookTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    @Before fun noFreeRunningTicker() { GrowTicker.auto = false }
    @After fun restore() { GrowTicker.auto = true }

    private fun showGrow() {
        val vm = GrowViewModel(container.library, container.logs, container.settings, app.clock, container.challengeSession, newId = { "id" })
        rule.setContent { DailyLifeTheme(Lang.EN) { GrowScreen(vm) {} } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("challenge_text")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun skillCardShowsDoneOverTotal() {
        runBlocking {
            container.library.saveSkill(
                Skill("cooking", "Cooking", listOf(true, true, false, false, false).mapIndexed { i, d -> SkillStep("s$i", "Step $i", d) }),
            )
        }
        showGrow()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("skill_row_cooking")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("skill_row_cooking").performScrollTo().assertTextContains("2/5", substring = true)
        rule.onNodeWithTag("skill_row_cooking").assertTextContains("Step 2", substring = true)
    }

    @Test
    fun pastChallengeRowShowsNote() {
        runBlocking {
            container.logs.saveChallenge(ChallengeEntry(LocalDate.of(2027, 3, 19), null, null, "Talk to a stranger", true, "It was easy"))
        }
        showGrow()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("history_item")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("history_item").performScrollTo()
        rule.onNode(hasTestTag("history_item") and hasAnyDescendant(hasText("Talk to a stranger"))).assertExists()
        rule.onNode(hasTestTag("history_item") and hasAnyDescendant(hasText("It was easy"))).assertExists()
    }
}
