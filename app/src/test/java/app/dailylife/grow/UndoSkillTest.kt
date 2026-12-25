package app.dailylife.grow

import app.dailylife.HANG_GUARD_MS
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.MessageHostView
import app.dailylife.ui.motion.rememberMessageHost
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = GrowTestApp::class)
class UndoSkillTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GrowTestApp>()
    private val container get() = app.container

    @Before fun noFreeRunningTicker() { GrowTicker.auto = false }
    @After fun restore() { GrowTicker.auto = true }

    private fun skill(id: String) = Skill(id, "Skill $id", listOf(SkillStep("${id}1", "First"), SkillStep("${id}2", "Second")))
    private val three = listOf(skill("s1"), skill("s2"), skill("s3"))

    private fun skills() = runBlocking { container.library.skills.first() }

    private fun vm() = GrowViewModel(container.library, container.logs, container.settings, app.clock, container.challengeSession)

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun showSkill(id: String) {
        runBlocking { three.forEach { container.library.saveSkill(it) } }
        val vm = vm()
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                val host = rememberMessageHost()
                CompositionLocalProvider(LocalMessages provides host) {
                    Box {
                        SkillScreen(vm, id) {}
                        MessageHostView(host, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        waitFor("skill_screen")
        waitFor("skill_delete")
    }

    @Test
    fun deletingASkillShowsUndoAndUndoPutsItBackInTheSamePlace() {
        showSkill("s2")
        rule.onNodeWithTag("skill_delete").performScrollTo().performClick()
        eventually(::skills) { it.map { s -> s.id } == listOf("s1", "s3") }
        rule.onNodeWithText("Deleted").assertIsDisplayed()

        rule.onNodeWithTag("message_action").performClick()
        eventually(::skills) { it.size == 3 }
        assertEquals(three, skills())
    }

    @Test
    fun withoutUndoTheSkillStaysDeletedAfterTheMessageEnds() {
        showSkill("s1")
        rule.onNodeWithTag("skill_delete").performScrollTo().performClick()
        eventually(::skills) { it.map { s -> s.id } == listOf("s2", "s3") }
        waitFor("message")
        rule.mainClock.advanceTimeBy(5_500)
        rule.waitForIdle()
        rule.onNodeWithTag("message").assertDoesNotExist()
        assertEquals(listOf("s2", "s3"), skills().map { it.id })
    }

    @Test
    fun doubleTappingDeleteGoesBackOnceAndUndoRestoresTheOriginalPlace() {
        runBlocking { three.forEach { container.library.saveSkill(it) } }
        val vm = vm()
        var backs = 0
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                val host = rememberMessageHost()
                CompositionLocalProvider(LocalMessages provides host) {
                    Box {
                        SkillScreen(vm, "s2") { backs++ }
                        MessageHostView(host, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        waitFor("skill_delete")
        // Both taps in one input so the second lands before the delete finishes and hides the icon,
        // as a real double tap does (two separate performClick calls wait for idle in between).
        rule.onNodeWithTag("skill_delete").performTouchInput { click(); advanceEventTime(100); click() }
        eventually(::skills) { it.map { s -> s.id } == listOf("s1", "s3") }
        rule.waitForIdle()
        assertEquals("back runs once", 1, backs)
        waitFor("message_action")
        rule.onNodeWithTag("message_action").performClick()
        eventually(::skills) { it.size == 3 }
        assertEquals(three, skills())
    }

    @Test
    fun deletingAnAlreadyDeletedSkillDoesNothing() {
        val vm = vm()
        runBlocking { three.forEach { container.library.saveSkill(it) } }
        runBlocking { vm.deleteSkill(three[1]) }
        assertEquals(null, runBlocking { vm.deleteSkill(three[1]) })
    }

    @Test
    fun undoNeverOverwritesASkillAddedInTheMeantime() {
        val vm = vm()
        runBlocking { three.forEach { container.library.saveSkill(it) } }
        // Delete the last one: its place is free again for the next skill added.
        val gone = runBlocking { vm.deleteSkill(three[2])!! }
        runBlocking { container.library.saveSkill(skill("s4")) }
        runBlocking { vm.restoreSkill(gone) }
        assertEquals(listOf("s1", "s2", "s4", "s3"), skills().map { it.id })
        // A second undo of the same skill does nothing.
        runBlocking { vm.restoreSkill(gone) }
        assertEquals(4, skills().size)
    }
}
