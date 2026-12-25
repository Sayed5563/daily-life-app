package app.dailylife.me

import app.dailylife.TestBase
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import app.dailylife.HANG_GUARD_MS
import android.Manifest
import android.app.AlarmManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.Habit
import app.dailylife.core.stats.LockOffEvent
import app.dailylife.core.stats.PrayerMark
import app.dailylife.core.stats.ReadingEntry
import app.dailylife.lock.MutableClock
import app.dailylife.me.settings.DaysScreen
import app.dailylife.me.settings.GamingScreen
import androidx.compose.ui.test.assertTextEquals
import app.dailylife.me.settings.HelpScreen
import app.dailylife.me.settings.LanguageScreen
import app.dailylife.me.settings.LockSettingsScreen
import app.dailylife.me.settings.PrayerSettingsScreen
import app.dailylife.setup.AppEntry
import app.dailylife.setup.FakeLocationFinder
import app.dailylife.setup.Leeds
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

private val London = ZoneId.of("Europe/London")
private val LeedsLondon = Place("Leeds", Leeds.coordinates, London)
private val Today = LocalDate.of(2027, 10, 14) // a Thursday; its week is Mon 11 to Sun 17 Oct
private const val TIKTOK = "com.zhiliaoapp.musically"

class MeTestApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-10-14T10:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true, place = LeedsLondon) } }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp", application = MeTestApp::class)
class MeTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<MeTestApp>()
    private val container get() = app.container
    private var reschedules = 0
    private var ids = 0
    private var finder = FakeLocationFinder()
    private var reschedule: suspend () -> Unit = { reschedules++ }
    private val apps = listOf(AppEntry("com.google.android.youtube", "YouTube"), AppEntry(TIKTOK, "TikTok"))

    @Before fun alarms() { ShadowAlarmManager.setCanScheduleExactAlarms(true) }

    private fun vm() = MeViewModel(
        container.settings, container.logs, container.plan, finder, { apps }, { reschedule() }, app.clock,
        newId = { "id${ids++}" },
    )

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun show(vm: MeViewModel, tag: String, content: @androidx.compose.runtime.Composable (MeViewModel) -> Unit): MeViewModel {
        rule.setContent { DailyLifeTheme(Lang.EN) { content(vm) } }
        waitFor(tag)
        return vm
    }

    private fun showMe(vm: MeViewModel = vm(), onOpen: (String) -> Unit = {}) = show(vm, "me_screen") { MeScreen(it, app.container.wake, onOpen) }

    private fun click(tag: String) { rule.onNodeWithTag(tag).performScrollTo().performClick() }
    private fun sheetClick(tag: String) { rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick) }

    private fun settings() = runBlocking { container.settings.settings.first() }

    private fun <T> eventually(read: () -> T, ok: (T) -> Boolean): T {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (!ok(read())) {
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            rule.waitForIdle()
            Thread.sleep(50)
        }
        return read()
    }

    private fun levelOf(date: LocalDate): String? {
        waitFor("heat_cell_$date")
        return rule.onNodeWithTag("heat_cell_$date").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
    }

    private fun seedReading(date: LocalDate, pages: Int) = runBlocking {
        container.logs.addReading(ReadingEntry(date, "b", pages, 10))
    }

    // ── Week cards ─────────────────────────────────────────────────────────────────────────────

    /** A thumb that lands 22 dp above or below the middle still counts: the touch area is 48 dp whatever is drawn. */
    private fun tapNear(tag: String, down: Int) {
        rule.onNodeWithTag(tag).performScrollTo().performTouchInput { click(Offset(center.x, center.y + down.dp.toPx())) }
    }

    @Test
    fun theLockListLoadsVisiblyAndNeverClaimsToBeEmptyMeanwhile() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val vm = MeViewModel(
            container.settings, container.logs, container.plan, finder, { gate.await(); apps }, { reschedule() }, app.clock, newId = { "x" },
        )
        show(vm, "lock_settings") { LockSettingsScreen(it) {} }
        waitFor("apps_loading")
        rule.onAllNodesWithText("no apps", substring = true, ignoreCase = true).assertCountEquals(0)
        gate.countDown()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodesWithText("TikTok").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasTestTag("apps_loading")).assertCountEquals(0)
    }

    @Test
    fun theMonthArrowsTakeAThumb() {
        showMe()
        waitFor("heat_next")
        tapNear("heat_prev", 22)
        rule.waitUntil(HANG_GUARD_MS) { textOf("heat_month").contains("September") }
        tapNear("heat_next", -22)
        rule.waitUntil(HANG_GUARD_MS) { textOf("heat_month").contains("October") }
    }

    @Test
    fun theStepButtonsTakeAThumb() {
        showPrayer()
        waitFor("nudge_plus_FAJR")
        tapNear("nudge_plus_FAJR", 22)
        eventually({ settings().nudges[PrayerSlot.FAJR] }) { it == 1 }
        tapNear("nudge_minus_FAJR", -22)
        eventually({ settings().nudges[PrayerSlot.FAJR] ?: 0 }) { it == 0 }
    }

    @Test
    fun weekCards() {
        runBlocking {
            var n = 0
            for (d in 0..6) for (slot in PrayerSlot.entries) {
                container.logs.markPrayer(PrayerMark(LocalDate.of(2027, 10, 11).plusDays(d.toLong()), slot, onTime = ++n <= 19))
            }
            val at = Instant.parse("2027-10-12T18:00:00Z")
            container.logs.addLimit(LocalDate.of(2027, 10, 12), TimeLimitRecord("g1", at, 180, 150, 0))
            container.logs.addLimit(LocalDate.of(2027, 10, 13), TimeLimitRecord("g2", at, 120, 100, 0))
            // Last week must not count.
            container.logs.addLimit(LocalDate.of(2027, 10, 8), TimeLimitRecord("old", at, 60, 60, 0))
            container.logs.addReading(ReadingEntry(LocalDate.of(2027, 10, 11), "b", 50, 30))
            container.logs.addReading(ReadingEntry(LocalDate.of(2027, 10, 13), "b", 36, 30))
        }
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("19 / 21")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("4h 10m")).assertExists()
        rule.onNode(hasText("1h 30m a day")).assertExists()
        rule.onNodeWithTag("week_pages").assertExists()
        rule.onNode(hasText("86")).assertExists()
    }

    private fun seedPrayers(start: LocalDate, onTime: Int) = runBlocking {
        var n = 0
        for (d in 0..6) for (slot in PrayerSlot.entries) {
            if (n < onTime) container.logs.markPrayer(PrayerMark(start.plusDays(d.toLong()), slot, onTime = true))
            n++
        }
    }

    @Test
    fun heroShowsOnTimeCount() {
        seedPrayers(LocalDate.of(2027, 10, 11), 5)
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("5 / 21")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("week_prayers").assertExists()
        rule.onNode(hasText("Prayers on time")).assertExists()
    }

    @Test
    fun lastWeekLineShowsWhenThereIsData() {
        seedPrayers(LocalDate.of(2027, 10, 4), 12)
        seedPrayers(LocalDate.of(2027, 10, 11), 15)
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("3 more than last week")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("week_vs_last").assertExists()
    }

    @Test
    fun lastWeekLineComparesLikeForLikeMidWeek() {
        // Today is Thursday: only last Mon-Thu counts, so Friday's three marks are left out.
        runBlocking {
            for (slot in PrayerSlot.entries) {
                container.logs.markPrayer(PrayerMark(LocalDate.of(2027, 10, 4), slot, onTime = true))
                container.logs.markPrayer(PrayerMark(LocalDate.of(2027, 10, 8), slot, onTime = true))
            }
        }
        seedPrayers(LocalDate.of(2027, 10, 11), 5)
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("2 more than last week")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun lastWeekLineHiddenWhenOnlyLaterDaysOfLastWeekHaveData() {
        runBlocking { for (slot in PrayerSlot.entries) container.logs.markPrayer(PrayerMark(LocalDate.of(2027, 10, 8), slot, onTime = true)) }
        seedPrayers(LocalDate.of(2027, 10, 11), 5)
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("5 / 21")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, rule.onAllNodes(hasTestTag("week_vs_last")).fetchSemanticsNodes().size)
    }

    @Test
    fun lastWeekLineHiddenWithoutData() {
        seedPrayers(LocalDate.of(2027, 10, 11), 5)
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("5 / 21")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, rule.onAllNodes(hasTestTag("week_vs_last")).fetchSemanticsNodes().size)
    }

    private fun heatAreaOf(date: LocalDate): String? {
        waitFor("heat_cell_$date")
        return rule.onNodeWithTag("heat_cell_$date").fetchSemanticsNode().config.getOrNull(HeatAreaKey)
    }

    @Test
    fun heatMapUsesSelectedHabitColour() {
        showMe()
        val day = LocalDate.of(2027, 10, 5)
        assertEquals("PRAYER", heatAreaOf(day))
        click("heat_chip_READING")
        eventually({ heatAreaOf(day) }) { it == "READING" }
    }

    // ── Heat map ───────────────────────────────────────────────────────────────────────────────

    @Test
    fun heatMapFilter() {
        seedReading(LocalDate.of(2027, 10, 5), 30)
        seedReading(LocalDate.of(2027, 10, 6), 5)
        seedReading(LocalDate.of(2027, 10, 7), 12)
        showMe()
        waitFor("heat_cell_2027-10-05")
        rule.onNodeWithTag("heat_legend").assertExists()
        // Prayers is the default chip, and nothing is logged for it.
        assertEquals("0", levelOf(LocalDate.of(2027, 10, 5)))

        click("heat_chip_READING")
        eventually({ levelOf(LocalDate.of(2027, 10, 5)) }) { it == "3" }
        assertEquals("1", levelOf(LocalDate.of(2027, 10, 6)))
        assertEquals("2", levelOf(LocalDate.of(2027, 10, 7)))
        assertEquals("0", levelOf(LocalDate.of(2027, 10, 8)))
        rule.onNodeWithTag("heat_legend").assertExists()
    }

    @Test
    fun heatMapMonthArrows() {
        showMe()
        waitFor("heat_next")
        rule.onNodeWithTag("heat_next").assertIsNotEnabled()
        click("heat_prev")
        eventually({ textOf("heat_month") }) { it.startsWith("September") }
        rule.onNodeWithTag("heat_next").assertIsEnabled()
        click("heat_next")
        eventually({ textOf("heat_month") }) { it.startsWith("October") }
        rule.onNodeWithTag("heat_next").assertIsNotEnabled()
    }

    @Test
    fun streakShownPerHabit() {
        for (d in 12..14) seedReading(LocalDate.of(2027, 10, d), 10)
        showMe()
        // The count sits inside the chip, which merges its children for accessibility.
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("streak_READING"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("streak_READING", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
            .let { assertEquals("3", it) }
        // Prayers has no streak, so its chip shows none.
        assertEquals(0, rule.onAllNodes(hasTestTag("streak_PRAYERS"), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun lockOffShownWhenItHappened() {
        runBlocking { container.logs.addLockOff(LockOffEvent(Instant.parse("2027-10-13T10:00:00Z"))) }
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("App lock was off once this week")).fetchSemanticsNodes().isNotEmpty() }
        runBlocking { container.logs.addLockOff(LockOffEvent(Instant.parse("2027-10-14T09:00:00Z"))) }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("App lock was off 2 times this week")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun lockOffHiddenWhenNoneThisWeek() {
        // Last week's event does not count.
        runBlocking { container.logs.addLockOff(LockOffEvent(Instant.parse("2027-10-08T10:00:00Z"))) }
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("19 / 21")).fetchSemanticsNodes().isEmpty() }
        assertEquals(0, rule.onAllNodes(hasTestTag("me_lock_off")).fetchSemanticsNodes().size)
    }

    @Test
    fun settingsRowsOpenTheirScreens() {
        val opened = mutableListOf<String>()
        showMe(onOpen = { opened += it })
        listOf("row_prayer", "row_gaming", "row_lock", "row_language", "row_help").forEach { click(it) }
        assertEquals(
            listOf("settings/prayer", "settings/gaming", "settings/lock", "settings/language", "settings/help"),
            opened,
        )
        rule.onNodeWithTag("row_prayer").assertExists()
        rule.onAllNodesWithText("Leeds").assertCountEquals(1)
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp")
    fun lockOffLineUsesArabicPlurals() {
        for (h in 1..3) runBlocking { container.logs.addLockOff(LockOffEvent(Instant.parse("2027-10-13T0$h:00:00Z"))) }
        showMe()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasText("مرات", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("أنا")).assertExists()
    }

    // ── Prayer times & city ────────────────────────────────────────────────────────────────────

    private fun showPrayer(vm: MeViewModel = vm()) = show(vm, "prayer_settings") { PrayerSettingsScreen(it) {} }

    private fun textOf(tag: String) =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    private fun baseTime(slot: PrayerSlot, nudge: Int): String {
        val day = PrayerSchedule.day(Today, LeedsLondon.coordinates, London, mapOf(slot to nudge))
        return day[slot].start.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    @Test
    fun pickingAnAdhanTurnsItOnForEveryPrayerAndEachCanGoBack() {
        var name: String? = null
        val vm = MeViewModel(
            container.settings, container.logs, container.plan, finder, { apps }, { reschedule() }, app.clock, importAdhan = { name },
        )
        showPrayer(vm)
        waitFor("adhan_pick")
        vm.pickAdhan(android.net.Uri.parse("content://x"))
        waitFor("adhan_failed")
        assertEquals(null, settings().adhanName)

        name = "My adhan"
        vm.pickAdhan(android.net.Uri.parse("content://x"))
        waitFor("adhan_name")
        assertEquals("My adhan", textOf("adhan_name"))
        assertEquals(PrayerSlot.entries.toSet(), settings().adhanSlots)

        click("adhan_DHUHR_ASR")
        eventually({ settings().adhanSlots }) { it == setOf(PrayerSlot.FAJR, PrayerSlot.MAGHRIB_ISHA) }
        name = "Another"
        vm.pickAdhan(android.net.Uri.parse("content://x"))
        eventually({ settings().adhanName }) { it == "Another" }
        assertEquals("a new recording keeps the choices", setOf(PrayerSlot.FAJR, PrayerSlot.MAGHRIB_ISHA), settings().adhanSlots)
    }

    @Test
    fun nudgeChangesTimeAndReschedules() {
        showPrayer()
        val key = PrayerSlot.MAGHRIB_ISHA.name
        assertEquals(baseTime(PrayerSlot.MAGHRIB_ISHA, 0), textOf("time_$key"))
        val before = reschedules
        click("nudge_plus_$key")
        click("nudge_plus_$key")
        eventually({ settings().nudges[PrayerSlot.MAGHRIB_ISHA] }) { it == 2 }
        eventually({ textOf("time_$key") }) { it == baseTime(PrayerSlot.MAGHRIB_ISHA, 2) }
        assertEquals("+2 min", textOf("nudge_value_$key"))
        eventually({ reschedules }) { it >= before + 2 }
        assertEquals(baseTime(PrayerSlot.FAJR, 0), textOf("time_${PrayerSlot.FAJR.name}"))
    }

    @Test
    fun nudgeStopsAtThirty() {
        runBlocking { container.settings.update { it.copy(nudges = mapOf(PrayerSlot.FAJR to 29, PrayerSlot.DHUHR_ASR to -29)) } }
        showPrayer()
        waitFor("nudge_plus_FAJR")
        repeat(3) { click("nudge_plus_FAJR"); click("nudge_minus_DHUHR_ASR") }
        eventually({ settings().nudges }) { it[PrayerSlot.FAJR] == 30 && it[PrayerSlot.DHUHR_ASR] == -30 }
        rule.waitForIdle()
        assertEquals(30, settings().nudges[PrayerSlot.FAJR])
        assertEquals(-30, settings().nudges[PrayerSlot.DHUHR_ASR])
        eventually({ textOf("nudge_value_FAJR") }) { it == "+30 min" }
        eventually({ textOf("time_FAJR") }) { it == baseTime(PrayerSlot.FAJR, 30) }
    }

    @Test
    fun leedsShowsTheOfficeSourceLine() {
        showPrayer()
        assertEquals("Times from Sistani's office timetable for Leeds (najaf.org)", textOf("ps_source"))
        // The office table's Dawn for 14 Oct: 05:14 GMT, shown as 06:14 because 14 Oct 2027 is still BST.
        assertEquals("06:14", textOf("time_FAJR"))
    }

    @Test
    fun elsewhereShowsTheCalculatedSourceLine() {
        runBlocking { container.settings.update { it.copy(place = Place("Birmingham", Coordinates(52.4862, -1.8904), London)) } }
        showPrayer()
        assertEquals("Calculated (Ja'fari method)", textOf("ps_source"))
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp")
    fun sourceLinesInArabic() {
        showPrayer()
        assertEquals("الأوقات من جدول مكتب السيد السيستاني لمدينة ليدز (najaf.org)", textOf("ps_source"))
    }

    @Test
    fun noSourceLineWithoutACity() {
        runBlocking { container.settings.update { it.copy(place = null) } }
        showPrayer()
        waitFor("ps_no_place")
        assertEquals(0, rule.onAllNodes(hasTestTag("ps_source")).fetchSemanticsNodes().size)
    }

    @Test
    fun reminderOptions() {
        // The real scheduler, so "no reminder alarms" is checked against what the phone would hold.
        reschedule = { AlarmScheduler(app, container).rescheduleAll() }
        runBlocking { reschedule() }
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        fun codes() = shadowOf(alarmManager).scheduledAlarms.map { shadowOf(it.operation).requestCode }.toSet()
        assertTrue(codes().containsAll(listOf(101, 102, 103)))

        showPrayer()
        val reminderTag = SemanticsMatcher("tag starts with reminder_") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("reminder_") == true
        }
        rule.onAllNodes(reminderTag).assertCountEquals(6)
        listOf(0, 5, 10, 15, 20, 30).forEach { rule.onNodeWithTag("reminder_$it").assertExists() }

        click("reminder_10")
        eventually({ settings().reminderMinutes }) { it == 10 }
        click("reminder_0")
        eventually({ settings().reminderMinutes }) { it == 0 }
        eventually({ codes() }) { c -> c.none { it in 101..103 } }
        // Prayer start alarms stay.
        assertTrue(codes().containsAll(listOf(111, 112, 113)))
    }

    @Test
    fun cityChangesWithGpsAndTyping() {
        runBlocking { container.settings.update { it.copy(place = null) } }
        val vm = vm()
        showPrayer(vm)
        waitFor("ps_no_place")
        vm.useGps()
        eventually({ settings().place?.name }) { it == "Leeds" }
        eventually({ reschedules }) { it >= 1 }
        waitFor("time_FAJR")

        runBlocking { container.settings.update { it.copy(place = null) } }
        click("ps_type_city")
        waitFor("city_field")
        rule.onNodeWithTag("city_field").performTextInput("Xyzzy")
        click("city_search")
        waitFor("city_not_found")
        assertEquals(null, settings().place)
        rule.onNodeWithTag("city_field").performTextReplacement("Leeds")
        click("city_search")
        eventually({ settings().place?.name }) { it == "Leeds" }
    }

    @Test
    fun savingACityClearsTheZoneNotice() {
        runBlocking { container.settings.setZoneChangedNotice(true) }
        val vm = vm()
        vm.onQuery("Leeds")
        vm.search()
        eventually({ runBlocking { container.settings.zoneChangedNotice.first() } }) { !it }
        assertEquals("Leeds", settings().place?.name)
    }

    @Test
    fun gpsThatFindsNothingFallsBackToTyping() {
        finder = FakeLocationFinder(gps = null)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        showPrayer()
        click("ps_use_gps")
        waitFor("ps_gps_failed")
        waitFor("city_field")
    }

    // ── My days ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun gamingTimeAndRule() {
        show(vm(), "gaming_settings") { GamingScreen(it) {} }
        rule.onNodeWithTag("gaming_minutes").assertTextEquals("1h 30m")
        click("gaming_more")
        eventually({ settings().gamingMinutes }) { it == 105 }
        click("gaming_less"); click("gaming_less")
        eventually({ settings().gamingMinutes }) { it == 75 }
        assertTrue(settings().gamingWaits)
        click("gaming_waits")
        eventually({ settings().gamingWaits }) { !it }
    }

    @Test
    fun pickingTheAppsThatStayClosed() {
        show(vm(), "gaming_settings") { GamingScreen(it) {} }
        assertEquals(0, rule.onAllNodes(hasTestTag("apps_loading") or hasTestTag("gaming_service_off")).fetchSemanticsNodes().size)
        click("gaming_closed")
        eventually({ settings().gamingClosed }) { it }
        // The service is off in this test: the page says so.
        waitFor("gaming_service_off")
        val app = apps.first()
        waitFor("app_${app.pkg}")
        fun toggle() = rule.onNode(androidx.compose.ui.test.isToggleable() and androidx.compose.ui.test.hasParent(hasTestTag("app_${app.pkg}"))).performScrollTo().performClick()
        toggle()
        eventually({ settings().gamingApps }) { it == setOf(app.pkg) }
        assertEquals("the night's own list is untouched", setOf("com.google.android.youtube"), settings().lock.lockedPackages)
        toggle()
        eventually({ settings().gamingApps }) { it.isEmpty() }
    }

    @Test
    fun daysScreenAssignsTemplate() {
        show(vm(), "days_settings") { DaysScreen(it) {} }
        click("day_FRIDAY_WEEKEND")
        eventually({ settings().week[DayOfWeek.FRIDAY] }) { it == DayTemplate.WEEKEND }
        assertEquals(DayTemplate.STUDENT, settings().week[DayOfWeek.MONDAY])
        eventually({ reschedules }) { it >= 1 }
    }

    private val studyBlock = Block("s1", BlockKind.STUDY, null, Anchor.Clock(LocalTime.of(9, 0)), 60)

    /** Two quick edits each read-modify-write the template; neither may lose the other's change. */
    @Test
    fun twoQuickTemplateEditsBothSurvive() {
        runBlocking { container.plan.saveTemplate(DayTemplate.STUDENT, listOf(studyBlock)) }
        val vm = vm()
        val reading = Block("", BlockKind.READING, null, Anchor.Clock(LocalTime.of(21, 0)), 30)
        vm.saveBlock(DayTemplate.STUDENT, reading)
        vm.saveBlock(DayTemplate.STUDENT, studyBlock.copy(durationMinutes = 90))
        // Each edit re-plans once it is saved; wait for both without reading the database in a tight loop.
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (reschedules < 2) {
            check(System.currentTimeMillis() < deadline) { "edits not saved" }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val blocks = runBlocking { container.plan.templateBlocks().first()[DayTemplate.STUDENT].orEmpty() }
        assertEquals(listOf("s1" to 90, "id0" to 30), blocks.map { it.id to it.durationMinutes })
    }

    @Test
    fun templateBlocksCanBeAddedEditedAndDeleted() {
        runBlocking { container.plan.saveTemplate(DayTemplate.STUDENT, listOf(studyBlock)) }
        show(vm(), "days_settings") { DaysScreen(it) {} }
        click("template_STUDENT")
        waitFor("block_s1")
        val templates = { runBlocking { container.plan.templateBlocks().first()[DayTemplate.STUDENT].orEmpty() } }

        // Add a custom block.
        val before = reschedules
        click("add_template_block")
        waitFor("add_name")
        // A template block has no "only today" choice.
        assertEquals(0, rule.onAllNodes(hasTestTag("scope_today")).fetchSemanticsNodes().size)
        rule.onNodeWithTag("add_name").performTextInput("Walk")
        rule.onNodeWithTag("add_time").performTextInput("07:30")
        sheetClick("add_save")
        eventually(templates) { it.size == 2 }
        assertEquals(listOf("s1", "id0"), templates().map { it.id })
        assertEquals("Walk", templates()[1].customTitle)
        eventually({ reschedules }) { it > before }

        // Edit the first block's length (it keeps its id and its place in the list).
        click("block_s1")
        waitFor("add_duration")
        rule.onNodeWithTag("add_duration").performTextReplacement("45")
        sheetClick("add_save")
        eventually(templates) { t -> t.firstOrNull { it.id == "s1" }?.durationMinutes == 45 }
        assertEquals(2, templates().size)

        // Delete the new one.
        click("delete_id0")
        eventually(templates) { it.map { b -> b.id } == listOf("s1") }
    }

    // ── Night lock ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun lockSettings() {
        val vm = vm()
        show(vm, "lock_settings") { LockSettingsScreen(it) {} }
        waitFor("app_$TIKTOK")
        val before = reschedules

        vm.setBedtime(LocalTime.of(22, 30))
        eventually({ settings().lock.bedtime }) { it == LocalTime.of(22, 30) }

        rule.onNode(isToggleable() and hasAnyAncestor(hasTestTag("app_$TIKTOK"))).performClick()
        eventually({ settings().lock.lockedPackages }) { TIKTOK in it }
        assertTrue("com.google.android.youtube" in settings().lock.lockedPackages)

        rule.onNode(isToggleable() and hasAnyAncestor(hasTestTag("app_com.google.android.youtube"))).performClick()
        eventually({ settings().lock.lockedPackages }) { "com.google.android.youtube" !in it }

        click("lock_enabled")
        eventually({ settings().lock.enabled }) { !it }
        eventually({ reschedules }) { it >= before + 4 }
    }

    // R23: inside the lock window nothing may weaken the lock; adding apps is still allowed.
    @Test
    fun lockCannotBeWeakenedAtNight() {
        app.clock.advance(Duration.ofHours(12).plusMinutes(30)) // 23:30 BST
        val vm = vm()
        show(vm, "lock_settings") { LockSettingsScreen(it) {} }
        waitFor("app_$TIKTOK")
        rule.onNode(hasText("You can change this after 06:00")).assertExists()
        rule.onNodeWithTag("lock_enabled").assertIsNotEnabled()
        rule.onNodeWithTag("bedtime").assertIsNotEnabled()
        rule.onNode(isToggleable() and hasAnyAncestor(hasTestTag("app_com.google.android.youtube"))).assertIsNotEnabled()
        rule.onNode(isToggleable() and hasAnyAncestor(hasTestTag("app_$TIKTOK"))).assertIsEnabled()
        val before = reschedules

        // The view model refuses too, whatever the screen shows.
        vm.setLockEnabled(false)
        vm.setBedtime(LocalTime.of(23, 45))
        vm.setWake(LocalTime.of(5, 0))
        vm.toggleApp("com.google.android.youtube", false)
        rule.onNode(isToggleable() and hasAnyAncestor(hasTestTag("app_$TIKTOK"))).performClick()
        eventually({ settings().lock.lockedPackages }) { TIKTOK in it }
        val lock = settings().lock
        assertTrue(lock.enabled)
        assertEquals(LocalTime.of(23, 0), lock.bedtime)
        assertEquals(LocalTime.of(6, 0), lock.wake)
        assertTrue("com.google.android.youtube" in lock.lockedPackages)
        eventually({ reschedules }) { it == before + 1 }
    }

    @Test
    @Config(qualifiers = "ar-w412dp-h1200dp")
    fun lockNightNoteInArabic() {
        app.clock.advance(Duration.ofHours(12).plusMinutes(30)) // 23:30 BST
        show(vm(), "lock_settings") { LockSettingsScreen(it) {} }
        waitFor("ls_guarded")
        assertEquals("يمكنك تغيير هذا بعد 06:00", textOf("ls_guarded"))
    }

    @Test
    fun lockCanBeLoosenedInTheDay() {
        app.clock.advance(Duration.ofHours(3)) // 14:00 BST
        val vm = vm()
        show(vm, "lock_settings") { LockSettingsScreen(it) {} }
        waitFor("app_$TIKTOK")
        assertEquals(0, rule.onAllNodes(hasTestTag("ls_guarded")).fetchSemanticsNodes().size)
        vm.setBedtime(LocalTime.of(23, 45))
        vm.setWake(LocalTime.of(5, 0))
        vm.toggleApp("com.google.android.youtube", false)
        vm.toggleApp(TIKTOK, true)
        vm.setLockEnabled(false)
        eventually({ settings().lock.enabled }) { !it }
        val lock = settings().lock
        assertEquals(LocalTime.of(23, 45), lock.bedtime)
        assertEquals(LocalTime.of(5, 0), lock.wake)
        assertEquals(setOf(TIKTOK), lock.lockedPackages)
    }

    // ── Language and help ──────────────────────────────────────────────────────────────────────

    @Test
    fun languageIsSaved() {
        show(vm(), "language_settings") { LanguageScreen(it) {} }
        click("lang_ar")
        eventually({ settings().lang }) { it == Lang.AR }
        click("lang_en")
        eventually({ settings().lang }) { it == Lang.EN }
    }

    /** The bundled fonts' SIL Open Font Licence ships with the app, and Help says so. */
    @Test
    fun helpNamesTheFontLicencesWhichShipInTheApp() {
        rule.setContent { DailyLifeTheme(Lang.EN) { HelpScreen {} } }
        waitFor("help_fonts")
        rule.onNodeWithTag("help_fonts").performScrollTo()
        rule.onNode(hasText("Fonts and licences")).assertExists()
        listOf("Inter", "InterTight", "Cairo").forEach { name ->
            val text = app.assets.open("licenses/$name-OFL.txt").bufferedReader().use { it.readText() }
            assertTrue(name, text.contains("SIL OPEN FONT LICENSE Version 1.1"))
            assertTrue(name, text.startsWith("Copyright"))
        }
    }

    @Test
    fun helpExplainsApkInstall() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        rule.setContent { DailyLifeTheme(Lang.EN) { HelpScreen {} } }
        waitFor("help_settings")
        rule.onNodeWithTag("help_install").assertExists()
        rule.onNode(hasText("Install updates")).assertExists()
        rule.onNode(hasText("Your data is kept.", substring = true)).assertExists()
        rule.onNode(hasTestTag("help_why")).assertExists()
        rule.onNode(hasText("Accessibility service", substring = true)).assertExists()
        assertEquals(0, rule.onAllNodes(hasTestTag("perm_reminders")).fetchSemanticsNodes().size)

        click("help_guide_button")
        waitFor("perm_reminders")
        waitFor("perm_lock")
        waitFor("perm_battery")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = app.dailylife.setup.SetupDoneTestApp::class)
class MeNavTest {
    @get:Rule
    val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<app.dailylife.MainActivity>()

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun meTabOpensSettingsScreens() {
        waitFor("today_no_place")
        rule.onAllNodesWithText("Me").onFirst().performClick()
        waitFor("me_screen")
        rule.onNodeWithTag("row_help").performScrollTo().performClick()
        waitFor("help_settings")
        rule.onNodeWithTag("back").performClick()
        waitFor("me_screen")
        rule.onNodeWithTag("row_language").performScrollTo().performClick()
        waitFor("language_settings")
    }
}
