package app.dailylife.today

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.PrayerMark
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")
private val Day = LocalDate.of(2027, 3, 20)
private val LeedsLondon = Place("Leeds", Coordinates(53.8008, -1.5491), London)

/** Setup finished, in Leeds, on the Student day every day of the week, with the built-in blocks saved. */
open class TodayTestApp : DailyLifeApp() {
    protected open val clock: Clock = Clock.fixed(Instant.parse("2027-03-20T13:42:00Z"), London)
    protected open val withPlace = true
    override fun createContainer(): AppContainer = AppContainer(this, clock).also { c ->
        runBlocking {
            c.settings.update {
                it.copy(
                    setupDone = true,
                    place = if (withPlace) LeedsLondon else null,
                    week = DayOfWeek.entries.associateWith { DayTemplate.STUDENT },
                )
            }
            c.plan.seedIfEmpty()
        }
    }
    override val rescheduleOnStart = false
}

class EveningTodayTestApp : TodayTestApp() {
    override val clock: Clock = Clock.fixed(Instant.parse("2027-03-20T19:00:00Z"), London)
}

class NoPlaceTodayTestApp : TodayTestApp() {
    override val withPlace = false
}

private val AllOn = SystemChecks({ true }, { true }, { true })

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = TodayTestApp::class)
class TodayScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val container get() = ApplicationProvider.getApplicationContext<DailyLifeApp>().container

    private fun show(
        checks: SystemChecks = AllOn,
        onStartLimit: (app.dailylife.core.plan.Block) -> Unit = {},
        onOpenPrayerSettings: () -> Unit = {},
    ) {
        val c = container
        val vm = TodayViewModel(c.settings, c.plan, c.logs, c.clock, c.challengeSession, checks, newId = { "new-block" })
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                TodayScreen(vm, onSetCity = {}, onStartLimit = onStartLimit, onStopLimit = {}, onOpenPrayerSettings = onOpenPrayerSettings)
            }
        }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("countdown")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Touch events do not reach a bottom sheet's own window under Robolectric, so sheets are clicked semantically. */
    private fun sheetClick(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    private fun student(kind: BlockKind) = Templates.blocks(DayTemplate.STUDENT).first { it.kind == kind }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean): T {
        // Writes finish on other threads and resume on the main looper, so let it run between reads.
        val deadline = System.currentTimeMillis() + 5_000
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after 5000 ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
        return read()
    }

    private fun prayers() = runBlocking { container.logs.logs(Day, Day).first().prayers }

    @Test
    fun headerCountsDownToMaghrib() {
        show()
        rule.onAllNodesWithText("Next · Maghrib & Isha").assertCountAtLeastOne()
        rule.onAllNodesWithText("18:39", substring = true).assertCountAtLeastOne()
        val countdown = rule.onNodeWithTag("countdown").fetchSemanticsNode().config
        val text = countdown[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text }
        assertTrue("countdown was $text", text.startsWith("4:5"))
    }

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
        assertEquals(listOf(PrayerMark(Day, PrayerSlot.DHUHR_ASR, true)), marks)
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
        runBlocking { container.plan.saveOverride(Day, Templates.blocks(DayTemplate.STUDENT).filterNot { it.id == reading.id }) }
        show()
        rule.onNodeWithTag("add_block").performScrollTo().performClick()
        sheetClick("kind_RUN")
        sheetClick("when_after")
        sheetClick("scope_every")
        sheetClick("add_save")
        val today = eventually({ runBlocking { container.plan.overrides(Day, Day).first()[Day] } }) { it?.any { b -> b.id == "new-block" } == true }!!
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
        assertEquals(listOf(PrayerMark(Day, PrayerSlot.DHUHR_ASR, false)), marks)
    }

    @Test
    fun checkBlockTogglesDone() {
        show()
        val reading = student(BlockKind.READING)
        rule.onNodeWithTag("check_${reading.id}").performClick()
        eventually({ runBlocking { container.plan.doneBlockIds(Day).first() } }) { reading.id in it }
        rule.onNodeWithTag("check_${reading.id}").performClick()
        eventually({ runBlocking { container.plan.doneBlockIds(Day).first() } }) { reading.id !in it }
    }

    @Test
    fun challengeCardAnotherIdea() {
        show()
        val first = ChallengePicker.forDate(Day, emptySet(), 0)
        val second = ChallengePicker.forDate(Day, emptySet(), 1)
        rule.onNodeWithText(first.en).assertExists()
        rule.onNodeWithTag("challenge_another").performClick()
        rule.onNodeWithText(second.en).assertExists()
    }

    @Test
    fun anotherIdeaSurvivesSettingsChange() {
        show()
        val second = ChallengePicker.forDate(Day, emptySet(), 1)
        rule.onNodeWithTag("challenge_another").performClick()
        rule.onNodeWithText(second.en).assertExists()
        runBlocking { container.settings.update { it.copy(nudges = mapOf(PrayerSlot.FAJR to 5)) } }
        rule.waitForIdle()
        Thread.sleep(500)
        rule.waitForIdle()
        rule.onNodeWithText(second.en).assertExists()
    }

    @Test
    fun challengeStartThenDoneSavesEntryAndShrinksCard() {
        show()
        val idea = ChallengePicker.forDate(Day, emptySet(), 0)
        rule.onNodeWithTag("challenge_start").performClick()
        rule.onNodeWithTag("challenge_finish").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("challenge_done")).fetchSemanticsNodes().isNotEmpty() }
        val saved = runBlocking { container.logs.logs(Day, Day).first().challenges }.single()
        assertEquals(idea.id, saved.ideaId)
        assertEquals(idea.en, saved.text)
        assertTrue(saved.done)
    }

    @Test
    fun savedChallengeIsShownWithoutAnotherIdea() {
        runBlocking { container.logs.saveChallenge(app.dailylife.core.stats.ChallengeEntry(Day, null, null, "Call my uncle", false, "")) }
        show()
        rule.onNodeWithText("Call my uncle").assertExists()
        rule.onAllNodesWithTag("challenge_another").assertCountEquals(0)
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

        val saved = eventually({ runBlocking { container.plan.overrides(Day, Day).first()[Day] } }) { it != null }!!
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
        val saved = eventually({ runBlocking { container.plan.overrides(Day, Day).first()[Day] } }) { it != null }!!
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

    @Test
    fun lockOffBannerShown() {
        show(SystemChecks(lockServiceOn = { false }, notificationsOn = { true }, batteryOk = { true }))
        rule.onNodeWithText("Night lock is off").assertExists()
        rule.onNodeWithTag("banner_action_LOCK_OFF").assertExists()
        rule.onNodeWithText("Open settings").assertExists()
    }

    @Test
    fun missingPermissionsBannerOpensGuide() {
        container.let { c -> runBlocking { c.settings.update { it.copy(lock = it.lock.copy(enabled = false)) } } }
        show(SystemChecks(lockServiceOn = { false }, notificationsOn = { true }, batteryOk = { true }))
        rule.onNodeWithText("Some switches are off").assertExists()
        rule.onNodeWithTag("banner_action_PERMISSIONS_MISSING").performClick()
        rule.onNodeWithTag("perm_lock").assertExists()
    }

    @Test
    fun notificationsOffWarningIsShownAlongsideTheLockWarning() {
        show(SystemChecks(lockServiceOn = { false }, notificationsOn = { false }, batteryOk = { true }))
        rule.onNodeWithText("Night lock is off").assertExists()
        rule.onNodeWithText("Notifications are off").assertExists()
        val app = ApplicationProvider.getApplicationContext<DailyLifeApp>()
        org.robolectric.Shadows.shadowOf(app).clearNextStartedActivities()
        rule.onNodeWithTag("banner_action_NOTIFICATIONS_OFF").performScrollTo().performClick()
        val started = org.robolectric.Shadows.shadowOf(app).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, started?.action)
        assertEquals(app.packageName, started.getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun zoneChangedBannerOpensPrayerSettings() {
        runBlocking { container.settings.setZoneChangedNotice(true) }
        var opened = 0
        show(onOpenPrayerSettings = { opened++ })
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Your time zone changed — check your city")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("banner_action_ZONE_CHANGED").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun noBannerWhenEverythingIsOn() {
        show()
        rule.onAllNodes(hasTestTag("warning_banner")).assertCountEquals(0)
    }

    @Test
    @Config(application = NoPlaceTodayTestApp::class)
    fun noPlaceShowsMessage() {
        val c = container
        val vm = TodayViewModel(c.settings, c.plan, c.logs, c.clock, c.challengeSession, AllOn)
        rule.setContent { DailyLifeTheme(Lang.EN) { TodayScreen(vm, onSetCity = {}, onStopLimit = {}) } }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("today_set_city").assertExists()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountAtLeastOne() {
    assertTrue(fetchSemanticsNodes().isNotEmpty())
}
