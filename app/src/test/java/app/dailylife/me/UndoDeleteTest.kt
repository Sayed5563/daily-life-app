package app.dailylife.me

import app.dailylife.HANG_GUARD_MS
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.settings.Lang
import app.dailylife.lock.MutableClock
import app.dailylife.me.settings.DaysScreen
import app.dailylife.setup.FakeLocationFinder
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.MessageHostView
import app.dailylife.ui.motion.rememberMessageHost
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = MeTestApp::class)
class UndoDeleteTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<MeTestApp>()
    private val container get() = app.container
    private val blocks = listOf(
        Block("a", BlockKind.STUDY, null, Anchor.Clock(LocalTime.of(9, 0)), 60),
        Block("b", BlockKind.READING, null, Anchor.Clock(LocalTime.of(13, 0)), 30),
        Block("c", BlockKind.WORK, null, Anchor.Clock(LocalTime.of(15, 0)), 45),
    )

    private fun vm() = MeViewModel(
        container.settings, container.logs, container.plan, FakeLocationFinder(), { emptyList() }, { }, app.clock,
    )

    private fun templates() = runBlocking { container.plan.templateBlocks().first()[DayTemplate.STUDENT].orEmpty() }

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun showBlocks() {
        runBlocking { container.plan.saveTemplate(DayTemplate.STUDENT, blocks) }
        val vm = vm()
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                val host = rememberMessageHost()
                CompositionLocalProvider(LocalMessages provides host) {
                    Box {
                        DaysScreen(vm) {}
                        MessageHostView(host, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        waitFor("days_settings")
        rule.onNodeWithTag("template_STUDENT").performScrollTo().performClick()
        waitFor("block_b")
    }

    @Test
    fun deletingABlockShowsUndoAndUndoPutsItBackInTheSamePlace() {
        showBlocks()
        rule.onNodeWithTag("delete_b").performScrollTo().performClick()
        eventually(::templates) { it.map { b -> b.id } == listOf("a", "c") }

        // Gone at once, with no confirm popup; the message offers Undo.
        rule.onNodeWithText("Deleted").assertIsDisplayed()
        rule.onNodeWithTag("message_action").assertIsDisplayed()

        rule.onNodeWithTag("message_action").performClick()
        eventually(::templates) { it.map { b -> b.id } == listOf("a", "b", "c") }
        assertEquals(blocks, templates())
        waitFor("block_b")
    }

    @Test
    fun withoutUndoTheBlockStaysDeletedAfterTheMessageEnds() {
        showBlocks()
        rule.onNodeWithTag("delete_a").performScrollTo().performClick()
        eventually(::templates) { it.map { b -> b.id } == listOf("b", "c") }
        waitFor("message")

        rule.mainClock.advanceTimeBy(5_500)
        rule.waitForIdle()
        rule.onNodeWithTag("message").assertDoesNotExist()
        assertEquals(listOf("b", "c"), templates().map { it.id })
    }

    @Test
    fun deletingTheLastBlockAndUndoingRestoresItLast() {
        showBlocks()
        rule.onNodeWithTag("delete_c").performScrollTo().performClick()
        eventually(::templates) { it.size == 2 }
        rule.onNodeWithTag("message_action").performClick()
        eventually(::templates) { it.size == 3 }
        assertEquals(listOf("a", "b", "c"), templates().map { it.id })
    }

    @Test
    fun twoQuickDeletesAreBothUndoneInTheirOriginalPlaces() {
        showBlocks()
        rule.onNodeWithTag("delete_b").performScrollTo().performClick()
        // The next row moves under the finger at once; delete it straight away.
        rule.onNodeWithTag("delete_c").performScrollTo().performClick()
        eventually(::templates) { it.map { b -> b.id } == listOf("a") }
        rule.onNodeWithTag("message_action").performClick()
        eventually(::templates) { it.size == 3 }
        assertEquals(blocks, templates())
    }

    @Test
    fun undoStillWorksAfterTheScreenIsLeft() {
        showBlocks()
        rule.onNodeWithTag("delete_b").performScrollTo().performClick()
        eventually(::templates) { it.size == 2 }
        // Back to the list of days: the block list is gone, the message is not.
        rule.onNodeWithTag("back").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("message_action").performClick()
        eventually(::templates) { it.size == 3 }
        assertEquals(listOf("a", "b", "c"), templates().map { it.id })
    }
}
