package app.dailylife.today

import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import app.dailylife.HANG_GUARD_MS
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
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
import app.dailylife.core.limit.TimeLimitRecord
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
    protected open val template = DayTemplate.STUDENT
    protected open val lang = Lang.EN
    override fun createContainer(): AppContainer = AppContainer(this, clock).also { c ->
        runBlocking {
            c.settings.update {
                it.copy(
                    setupDone = true,
                    place = if (withPlace) LeedsLondon else null,
                    week = DayOfWeek.entries.associateWith { template },
                    lang = lang,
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

class EmptyDayTodayTestApp : TodayTestApp() {
    override val template = DayTemplate.EMPTY
}

class ArabicTodayTestApp : TodayTestApp() {
    override val lang = Lang.AR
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
        onOpenPrayerSettings: () -> Unit = {},
        lang: Lang = Lang.EN,
        onDirection: (LayoutDirection) -> Unit = {},
    ) {
        val c = container
        val vm = TodayViewModel(c.settings, c.plan, c.logs, c.clock, c.challengeSession, checks, newId = { "new-block" })
        rule.setContent {
            DailyLifeTheme(lang) {
                onDirection(LocalLayoutDirection.current)
                TodayScreen(vm, onSetCity = {}, onOpenPrayerSettings = onOpenPrayerSettings)
            }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("countdown")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** Touch events do not reach a bottom sheet's own window under Robolectric, so sheets are clicked semantically. */
    private fun sheetClick(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun top(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    private fun student(kind: BlockKind) = Templates.blocks(DayTemplate.STUDENT).first { it.kind == kind }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean): T {
        // Writes finish on other threads and resume on the main looper, so let it run between reads.
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
        return read()
    }

    private fun prayers() = runBlocking { container.logs.logs(Day, Day).first().prayers }

    /** A thumb that lands 22 dp above or below the middle still counts: the touch area is 48 dp whatever is drawn. */
    private fun tapNear(tag: String, down: Int) {
        rule.onNodeWithTag(tag).performScrollTo().performTouchInput { click(Offset(center.x, center.y + down.dp.toPx())) }
    }

    /** Saving starts on the main thread, so it needs its turn between looks. */
    private fun until(what: () -> Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!what()) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied" }
            rule.waitForIdle()
            Thread.sleep(20)
        }
    }

    @Test
    fun theSmallCirclesAndTheLanguagePillTakeAThumb() {
        show()
        tapNear("lang_ar", 22)
        until { runBlocking { container.settings.settings.first().lang } == Lang.AR }
        rule.onNodeWithTag("up_next").performScrollTo()
        val circle = tags("check_").fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
        tapNear(circle, 21)
        until { runBlocking { container.plan.doneBlockIds(Day).first() } == setOf(circle.removePrefix("check_")) }
    }

    @Test
    fun headerCountsDownToMaghrib() {
        show()
        rule.onAllNodesWithText("Next prayer · Maghrib & Isha").assertCountAtLeastOne()
        rule.onAllNodesWithText("18:39", substring = true).assertCountAtLeastOne()
        val countdown = rule.onNodeWithTag("countdown").fetchSemanticsNode().config
        val text = countdown[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text }
        assertTrue("countdown was $text", text.startsWith("4:5"))
    }

    private fun tags(prefix: String, exclude: String? = null) =
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("tag starts with $prefix") {
            val t = it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
            t != null && t.startsWith(prefix) && (exclude == null || !t.startsWith(exclude))
        })

    @Test
    fun dashboardShowsHeroAndFourTiles() {
        show()
        for (tag in listOf("today_hero", "tile_prayers", "tile_focus", "tile_gaming", "tile_reading")) {
            rule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        rule.onNodeWithTag("tile_prayers").assertTextContains("0 / 3")
        rule.onNodeWithTag("tile_reading").assertTextContains("0 pages")
    }

    @Test
    fun prayersTileCountsMarks() {
        show()
        rule.onNodeWithTag("prayer_DHUHR_ASR").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) {
            runCatching { rule.onNodeWithTag("tile_prayers").assertTextContains("1 / 3") }.isSuccess
        }
    }

    @Test
    fun upNextShowsAtMostThreeRows() {
        // Student day at 13:42: Dhuhr/Asr is under way, then reading, gaming, Maghrib/Isha, cooking ... are still ahead.
        show()
        rule.onNodeWithTag("up_next").performScrollTo().assertExists()
        val rows = tags("block_").fetchSemanticsNodes().size + tags("prayer_", exclude = "prayer_check_").fetchSemanticsNodes().size
        assertEquals(3, rows)
    }

    @Test
    @Config(application = EmptyDayTodayTestApp::class)
    fun emptyDayShowsNoGamingAndNoFocusBar() {
        show()
        rule.onNodeWithTag("tile_gaming").performScrollTo().assertTextContains("No gaming planned", substring = true)
        rule.onAllNodes(hasTestTag("tile_gaming_bar"), useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("tile_focus").assertTextContains("0 min", substring = true)
        rule.onAllNodes(hasTestTag("tile_focus_bar"), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun gamingOverTheAllowanceShowsZeroLeftAndTheExcess() {
        // Used already includes the overtime: 130 of the 120 allowed minutes.
        runBlocking {
            container.logs.addLimit(Day, TimeLimitRecord(student(BlockKind.GAMING).id, Instant.parse("2027-03-20T14:00:00Z"), 120, 130, 10))
        }
        show()
        rule.onNodeWithTag("tile_gaming").performScrollTo()
        eventually({ runCatching { rule.onNodeWithTag("tile_gaming").assertTextContains("+10 over", substring = true) }.isSuccess }) { it }
        rule.onNodeWithTag("tile_gaming").assertTextContains("0 min left", substring = true)
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp", application = ArabicTodayTestApp::class)
    fun arabicDashboardUsesArabicLabelsRightToLeft() {
        var direction: LayoutDirection? = null
        show(lang = Lang.AR, onDirection = { direction = it })
        rule.onNodeWithTag("tile_focus").performScrollTo().assertTextContains("التركيز", substring = true)
        rule.onNodeWithTag("tile_gaming").performScrollTo().assertTextContains("الألعاب", substring = true)
        assertEquals(LayoutDirection.Rtl, direction)
        // Right to left: the first tile of a row (prayers) sits to the right of the second (focus).
        assertTrue(rule.onNodeWithTag("tile_prayers").getUnclippedBoundsInRoot().left > rule.onNodeWithTag("tile_focus").getUnclippedBoundsInRoot().left)
    }

    @Test
    fun upNextDoneCircleTogglesBlock() {
        show()
        val check = tags("check_").fetchSemanticsNodes().first().config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
        val id = check.removePrefix("check_")
        rule.onNodeWithTag(check).performScrollTo().performClick()
        eventually({ runBlocking { container.plan.doneBlockIds(Day).first() } }) { id in it }
    }

    @Test
    @Config(application = EveningTodayTestApp::class)
    fun eveningShowsDayDone() {
        runBlocking { container.plan.saveOverride(Day, emptyList()) }
        show()
        rule.onNodeWithTag("prayer_MAGHRIB_ISHA").performScrollTo().performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("day_done")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Tomorrow's Fajr at", substring = true).assertExists()
    }

    @Test
    fun challengeCardAnotherIdea() {
        show()
        val first = ChallengePicker.forDate(Day, emptySet(), 0)
        val second = ChallengePicker.forDate(Day, emptySet(), 1)
        rule.onNodeWithText(first.en).assertExists()
        rule.onNodeWithTag("challenge_another").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodesWithText(second.en).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun anotherIdeaSurvivesSettingsChange() {
        show()
        val second = ChallengePicker.forDate(Day, emptySet(), 1)
        rule.onNodeWithTag("challenge_another").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodesWithText(second.en).fetchSemanticsNodes().size == 1 }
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
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodesWithTag("challenge_finish").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("challenge_finish").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("challenge_done")).fetchSemanticsNodes().isNotEmpty() }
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
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("Your time zone changed — check your city")).fetchSemanticsNodes().isNotEmpty() }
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
        rule.setContent { DailyLifeTheme(Lang.EN) { TodayScreen(vm, onSetCity = {}) } }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("today_no_place")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("today_set_city").assertExists()
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountAtLeastOne() {
    assertTrue(fetchSemanticsNodes().isNotEmpty())
}
