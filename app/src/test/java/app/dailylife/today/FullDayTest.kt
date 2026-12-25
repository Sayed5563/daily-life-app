package app.dailylife.today

import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.PrayerMark
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val FullDay = LocalDate.of(2027, 3, 20)

/** The timeline tests that used to run on Today, now on the Full day screen. Assertions are unchanged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = TodayTestApp::class)
class FullDayTest {
    @get:Rule
    val rule = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<DailyLifeApp>().container

    private lateinit var shown: TodayViewModel

    private fun show(onStartLimit: (app.dailylife.core.plan.Block) -> Unit = {}) {
        val c = container
        val vm = TodayViewModel(
            c.settings, c.plan, c.logs, c.clock, c.challengeSession, SystemChecks({ true }, { true }, { true }), newId = { "new-block" },
        )
        shown = vm
        rule.setContent {
            DailyLifeTheme(Lang.EN) { FullDayScreen(vm, onBack = {}, onStartLimit = onStartLimit) }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("now_marker")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun sheetClick(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    private fun student(kind: BlockKind) = Templates.blocks(DayTemplate.STUDENT).first { it.kind == kind }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean): T {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
        return read()
    }

    private fun prayers() = runBlocking { container.logs.logs(FullDay, FullDay).first().prayers }

    @Test
    fun itemsInTimelineOrder() {
        show()
        val blocks = Templates.blocks(DayTemplate.STUDENT)
        fun block(k: BlockKind) = "block_${blocks.first { it.kind == k }.id}"
        val order = listOf(
            "prayer_FAJR", block(BlockKind.RUN), block(BlockKind.SHOWER), block(BlockKind.STUDY), "prayer_DHUHR_ASR",
            block(BlockKind.READING), "now_marker", block(BlockKind.GAMING), "prayer_MAGHRIB_ISHA", block(BlockKind.COOKING),
            block(BlockKind.FRIENDS), block(BlockKind.NIGHT_READING), "day_ends",
        )
        val tops = order.map { top(it) }
        assertEquals("tops $tops", tops.sorted(), tops)
        assertEquals(tops.distinct(), tops)
        rule.onNodeWithText("Day ends · 23:00").assertExists()
    }

    @Test
    fun tapPrayerInsideSlotMarksOnTime() {
        show()
        rule.onNodeWithTag("prayer_DHUHR_ASR").performClick()
        val marks = eventually(::prayers) { it.isNotEmpty() }
        assertEquals(listOf(PrayerMark(FullDay, PrayerSlot.DHUHR_ASR, true)), marks)
    }

    @Test
    fun tapFuturePrayerDoesNothing() {
        show()
        rule.onNodeWithTag("prayer_MAGHRIB_ISHA").performClick()
        rule.waitForIdle()
        Thread.sleep(300)
        rule.waitForIdle()
        rule.onAllNodesWithText("Did you pray it on time?").assertCountEquals(0)
        assertTrue(prayers().isEmpty())
    }

    @Test
    fun everyDayBlockAlsoShowsTodayWhenTodayHasAnOverride() {
        val reading = student(BlockKind.READING)
        runBlocking { container.plan.saveOverride(FullDay, Templates.blocks(DayTemplate.STUDENT).filterNot { it.id == reading.id }) }
        show()
        rule.onNodeWithTag("add_block").performScrollTo().performClick()
        sheetClick("kind_RUN")
        sheetClick("when_after")
        sheetClick("scope_every")
        sheetClick("add_save")
        val today = eventually({ runBlocking { container.plan.overrides(FullDay, FullDay).first()[FullDay] } }) { it?.any { b -> b.id == "new-block" } == true }!!
        assertEquals(Templates.blocks(DayTemplate.STUDENT).size, today.size)
        val template = runBlocking { container.plan.templateBlocks().first().getValue(DayTemplate.STUDENT) }
        assertTrue(template.any { it.id == "new-block" })
    }

    @Test
    @Config(application = EveningTodayTestApp::class)
    fun tapPrayerAfterSlotAsks() {
        show()
        rule.onNodeWithTag("prayer_DHUHR_ASR").performClick()
        rule.onNodeWithText("Did you pray it on time?").assertExists()
        rule.onNodeWithTag("prayer_no").performClick()
        val marks = eventually(::prayers) { it.isNotEmpty() }
        assertEquals(listOf(PrayerMark(FullDay, PrayerSlot.DHUHR_ASR, false)), marks)
    }

    @Test
    fun checkBlockTogglesDone() {
        show()
        val reading = student(BlockKind.READING)
        rule.onNodeWithTag("check_${reading.id}").performClick()
        eventually({ runBlocking { container.plan.doneBlockIds(FullDay).first() } }) { reading.id in it }
        // A tap turns round what the screen shows, so the screen has to show it first.
        eventually({ (shown.state.value as? TodayState.Ready)?.ui?.done.orEmpty() }) { reading.id in it }
        rule.onNodeWithTag("check_${reading.id}").performClick()
        eventually({ runBlocking { container.plan.doneBlockIds(FullDay).first() } }) { reading.id !in it }
    }

    @Test
    fun addBlockOnlyToday() {
        show()
        rule.onNodeWithTag("add_block").performScrollTo().performClick()
        rule.onNodeWithTag("add_save").assertIsNotEnabled()
        rule.onNodeWithTag("add_name").performTextInput("Visit grandma")
        rule.onNodeWithTag("add_time").performTextInput("16:00")
        rule.onNodeWithTag("add_duration").performTextClearance()
        rule.onNodeWithTag("add_duration").performTextInput("0")
        rule.onNodeWithTag("add_save").assertIsNotEnabled()
        rule.onNodeWithTag("add_duration").performTextClearance()
        rule.onNodeWithTag("add_duration").performTextInput("60")
        rule.onNodeWithTag("add_save").assertIsEnabled()
        sheetClick("add_save")

        val saved = eventually({ runBlocking { container.plan.overrides(FullDay, FullDay).first()[FullDay] } }) { it != null }!!
        val expected = Templates.blocks(DayTemplate.STUDENT)
        assertEquals(expected, saved.take(expected.size))
        val added = saved.last()
        assertEquals("new-block", added.id)
        assertEquals("Visit grandma", added.customTitle)
        assertEquals(Anchor.Clock(LocalTime.of(16, 0)), added.anchor)
        assertEquals(60, added.durationMinutes)
        assertEquals(expected.size + 1, saved.size)
    }

    @Test
    fun addBlockEveryDayAppendsToTemplate() {
        show()
        rule.onNodeWithTag("add_block").performScrollTo().performClick()
        sheetClick("kind_RUN")
        sheetClick("when_after")
        sheetClick("scope_every")
        sheetClick("add_save")
        val saved = eventually({ runBlocking { container.plan.templateBlocks().first().getValue(DayTemplate.STUDENT) } }) {
            it.size == Templates.blocks(DayTemplate.STUDENT).size + 1
        }
        assertEquals(Anchor.AfterPrayer(PrayerSlot.DHUHR_ASR, 30), saved.last().anchor)
        assertEquals(BlockKind.RUN, saved.last().kind)
    }

    @Test
    fun removeForTodayStoresOverrideWithoutBlock() {
        show()
        val reading = student(BlockKind.READING)
        rule.onNodeWithTag("block_${reading.id}").performScrollTo().performClick()
        sheetClick("sheet_remove")
        val saved = eventually({ runBlocking { container.plan.overrides(FullDay, FullDay).first()[FullDay] } }) { it != null }!!
        assertEquals(Templates.blocks(DayTemplate.STUDENT).filterNot { it.id == reading.id }, saved)
    }

    @Test
    fun blockSheetStartLimitOnlyForLimitedBlocks() {
        var started: String? = null
        show(onStartLimit = { started = it.id })
        val reading = student(BlockKind.READING)
        rule.onNodeWithTag("block_${reading.id}").performScrollTo().performClick()
        rule.onAllNodes(hasTestTag("sheet_start_limit")).assertCountEquals(0)
        sheetClick("sheet_toggle_done")
        val gaming = student(BlockKind.GAMING)
        rule.onNodeWithTag("block_${gaming.id}").performScrollTo().performClick()
        sheetClick("sheet_start_limit")
        assertEquals(gaming.id, started)
    }

}
