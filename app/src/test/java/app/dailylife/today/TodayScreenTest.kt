package app.dailylife.today

import app.dailylife.TestBase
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
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import app.dailylife.core.things.Thing
import app.dailylife.core.limit.TimeLimitSession
import java.time.LocalTime
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")
private val Day = LocalDate.of(2027, 3, 20)
private val LeedsLondon = Place("Leeds", Coordinates(53.8008, -1.5491), London)

/** Setup finished, in Leeds, on the Student day every day of the week, with the built-in blocks saved. */
open class TodayTestApp : TestBase() {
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
        onPlay: () -> Unit = {},
        lang: Lang = Lang.EN,
        onDirection: (LayoutDirection) -> Unit = {},
    ) {
        val c = container
        val vm = TodayViewModel(c.settings, c.plan, c.logs, c.clock, c.challengeSession, checks, newId = { "new-block" })
        rule.setContent {
            DailyLifeTheme(lang) {
                onDirection(LocalLayoutDirection.current)
                TodayScreen(vm, onSetCity = {}, onOpenPrayerSettings = onOpenPrayerSettings, onPlay = onPlay)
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
    fun headerCountsDownToMaghrib() {
        show()
        rule.onAllNodesWithText("Maghrib & Isha in").assertCountAtLeastOne()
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

    private fun things(vararg t: Thing) = runBlocking { container.settings.update { it.copy(things = t.toList()) } }
    private fun gaming(text: String) = eventually({ runCatching { rule.onNodeWithTag("gaming_status", useUnmergedTree = true).assertTextContains(text, substring = true) }.isSuccess }) { it }
    private fun done() = runBlocking { container.plan.doneBlockIds(Day).first() }

    @Test
    fun oneTapTicksAPrayerInTheCard() {
        show()
        rule.onNodeWithTag("prayer_DHUHR_ASR").performScrollTo().performClick()
        eventually(::prayers) { it.map { p -> p.slot to p.onTime } == listOf(PrayerSlot.DHUHR_ASR to true) }
        // Not begun yet.
        rule.onNodeWithTag("prayer_MAGHRIB_ISHA").assertIsNotEnabled()
        // Long gone: it asks.
        rule.onNodeWithTag("prayer_FAJR").performClick()
        rule.onNodeWithTag("prayer_no").performClick()
        eventually(::prayers) { it.size == 2 && it.any { p -> p.slot == PrayerSlot.FAJR && !p.onTime } }
    }

    @Test
    fun theListShowsTodaysThingsAndATapAnywhereTicks() {
        things(Thing("a", "Read"), Thing("b", "Gym", LocalTime.of(17, 0)), Thing("c", "Shop", days = setOf(DayOfWeek.MONDAY)))
        show()
        rule.onNodeWithTag("thing_b").performScrollTo().assertTextContains("17:00")
        rule.onAllNodes(hasTestTag("thing_c")).assertCountEquals(0)
        rule.onNodeWithTag("other_days").performScrollTo()
        rule.onNodeWithText("Mon").assertExists()
        rule.onNodeWithTag("thing_a").performScrollTo().assertIsOff().performClick()
        eventually(::done) { it == setOf("a") }
        // Saved is a moment before shown.
        rule.waitUntil(HANG_GUARD_MS) { runCatching { rule.onNodeWithTag("thing_a").assertIsOn() }.isSuccess }
        rule.onNodeWithTag("thing_a").performClick()
        eventually(::done) { it.isEmpty() }
    }

    @Test
    fun playWaitsForOneThingUnlessTurnedOff() {
        things(Thing("a", "Read"))
        var played = 0
        show(onPlay = { played++ })
        gaming("Do one thing first")
        rule.onNodeWithTag("gaming_play").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("thing_a").performClick()
        gaming("90 min left today")
        rule.onNodeWithTag("gaming_play").performClick()
        assertEquals(1, played)
        rule.onNodeWithTag("thing_a").performClick()
        gaming("Do one thing first")
        runBlocking { container.settings.update { it.copy(gamingWaits = false) } }
        gaming("90 min left today")
    }

    @Test
    fun usedGamingTimeComesOffTheDay() {
        fun used(minutes: Int) = runBlocking { container.logs.addLimit(Day, TimeLimitRecord("gaming", Instant.parse("2027-03-20T10:00:00Z"), 90, minutes, 0)) }
        used(60)
        show()
        gaming("30 min left today")
        used(45)
        gaming("No time left today")
        rule.onNodeWithTag("gaming_play").assertIsNotEnabled()
    }

    @Test
    fun whilePlayingItCountsDownAndCanStop() {
        runBlocking { container.settings.setActiveLimit(TimeLimitSession("gaming", container.clock.instant().minusSeconds(60 * 20), 90)) }
        show()
        gaming("70 min left")
        rule.onNodeWithTag("gaming_stop").assertIsEnabled()
    }

    @Test
    fun theOldPagesPartsAreGone() {
        show()
        for (t in listOf("up_next", "challenge_card", "tile_focus", "full_day_link", "today_programmes", "today_learn")) rule.onAllNodes(hasTestTag(t)).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp", application = ArabicTodayTestApp::class)
    fun arabicIsRightToLeft() {
        var direction: LayoutDirection? = null
        show(lang = Lang.AR, onDirection = { direction = it })
        assertEquals(LayoutDirection.Rtl, direction)
        rule.onNodeWithText("باقي على المغرب والعشاء").assertExists()
        assertTrue(rule.onNodeWithTag("prayer_FAJR").getUnclippedBoundsInRoot().left > rule.onNodeWithTag("prayer_MAGHRIB_ISHA").getUnclippedBoundsInRoot().left)
    }

    @Test
    fun lockOffBannerShown() {
        show(SystemChecks(lockServiceOn = { false }, notificationsOn = { true }, batteryOk = { true }))
        rule.onNodeWithText("The app lock is off").assertExists()
        rule.onNodeWithTag("banner_action_LOCK_OFF").assertExists()
        rule.onNodeWithTag("warnings").assertDoesNotExist()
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
        // One line that names them all, and opens.
        rule.onNodeWithText("2 things need you").assertExists()
        rule.onNodeWithText("The app lock is off · Notifications are off").assertExists()
        rule.onNodeWithTag("banner_action_NOTIFICATIONS_OFF").assertDoesNotExist()
        rule.onNodeWithTag("warnings").performClick()
        rule.onNodeWithText("The app lock is off").assertExists()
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
