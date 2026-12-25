package app.dailylife.lock

import app.dailylife.TestBase
import app.dailylife.HANG_GUARD_MS
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.core.lock.ActiveUnlock
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.WaitState
import app.dailylife.data.Book
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A clock the tests move by hand. */
class MutableClock(private var now: Instant, private val zone: ZoneId) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone).also { copy -> copy.parent = this }
    private var parent: MutableClock? = null
    override fun instant(): Instant = parent?.instant() ?: now
    fun advance(d: Duration) { now = now.plus(d) }
}

/** 23:30 on a March night in London (clocks have not changed yet, so UTC equals local). */
class LockTestApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T23:30:00Z"), ZoneId.of("Europe/London"))
    override fun createContainer() = AppContainer(this, clock)
    override val rescheduleOnStart = false
}

private const val YT = "com.google.android.youtube"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp", application = LockTestApp::class)
class LockTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<LockTestApp>()
    private val container get() = app.container
    private val clock get() = app.clock
    @Before fun noFreeRunningTimer() {
        BlockActivity.autoTick = false
        BlockActivity.showingFor = null
        install(YT, "com.example.other")
    }

    @After fun cleanUp() {
        BlockActivity.autoTick = true
        BlockActivity.showingFor = null
        runCatching { scenario?.close() }
        controllers.forEach { runCatching { it.destroy() } }
    }

    private val controllers = mutableListOf<org.robolectric.android.controller.ServiceController<LockService>>()

    private var scenario: ActivityScenario<BlockActivity>? = null

    private val night = LocalDate.of(2027, 3, 20)

    private fun lockState() = runBlocking { container.settings.lockState.first() }
    private fun setLock(f: (LockState) -> LockState) = runBlocking { container.settings.updateLock(f) }

    private fun event(pkg: String?, cls: String? = pkg?.let { "$it.MainScreen" }) =
        AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = pkg; className = cls }

    private val blockScreenClass = BlockActivity::class.java.name

    /** Real apps have activities the package manager can resolve; system overlays do not. */
    private fun install(vararg pkgs: String) = pkgs.forEach {
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(it, "$it.MainScreen"))
    }

    /** Settings and lock state are loaded off the main thread: give them a moment. */
    private fun eventually(what: String = "condition", check: () -> Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (check()) return
            if (System.currentTimeMillis() >= deadline) throw AssertionError("Timed out waiting for $what")
            Thread.sleep(25)
        }
    }

    private fun service(): LockService {
        val controller = Robolectric.buildService(LockService::class.java).create().also { controllers += it }
        val s = controller.get()
        eventually("service ready") { s.ready }
        return s
    }

    private fun blockIntent(label: String = "YouTube") = Intent(app, BlockActivity::class.java)
        .putExtra(BlockActivity.EXTRA_PKG, YT).putExtra(BlockActivity.EXTRA_LABEL, label)

    private fun launchBlock(): ActivityScenario<BlockActivity> {
        val scenario = ActivityScenario.launch<BlockActivity>(blockIntent()).also { this.scenario = it }
        eventually("block screen shown") { rule.onAllNodes(hasTestTag("lock_block") or hasTestTag("lock_unlock_screen")).fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }

    private fun tick(d: Duration) {
        clock.advance(d)
        scenario!!.onActivity { it.tick() }
        rule.waitForIdle()
    }

    private fun startWaiting() {
        rule.onNodeWithTag("lock_unlock").performClick()
        eventually("wait started") { lockState().wait != null }
        rule.waitForIdle()
    }

    // --- the service ---

    @Test
    fun youtubeAtNightStartsBlockActivity() {
        service().onAccessibilityEvent(event(YT))
        val started = shadowOf(app).nextStartedActivity
        assertEquals(BlockActivity::class.java.name, started.component!!.className)
        assertEquals(YT, started.getStringExtra("pkg"))
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun otherAppIgnored() {
        val s = service()
        s.onAccessibilityEvent(event("com.example.other"))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun ownPackageAndNullPackageIgnored() {
        val s = service()
        s.onAccessibilityEvent(event(app.packageName, MainActivity::class.java.name))
        s.onAccessibilityEvent(event(null))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun daytimeIgnored() {
        clock.advance(Duration.ofHours(-10)) // 13:30
        service().onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun switchingFromBlockScreenStraightToYoutubeBlocksAgain() {
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNotNull(shadowOf(app).nextStartedActivity)
        s.onAccessibilityEvent(event(app.packageName, blockScreenClass))
        clock.advance(Duration.ofSeconds(5)) // past the burst guard; BlockActivity is no longer resumed
        s.onAccessibilityEvent(event(YT))
        assertEquals(blockScreenClass, shadowOf(app).nextStartedActivity.component!!.className)
    }

    @Test
    fun switchingFromMainActivityStraightToYoutubeBlocks() {
        val s = service()
        s.onAccessibilityEvent(event(app.packageName, MainActivity::class.java.name))
        assertNull(shadowOf(app).nextStartedActivity)
        s.onAccessibilityEvent(event(YT))
        assertEquals(blockScreenClass, shadowOf(app).nextStartedActivity.component!!.className)
    }

    @Test
    fun secondEventWithinBurstGuardDoesNotStartAnotherBlockScreen() {
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNotNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMillis(1400))
        s.onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMillis(200)) // 1600 ms after the launch
        s.onAccessibilityEvent(event(YT))
        assertNotNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun noSecondBlockScreenWhileBlockActivityIsShowingForThatApp() {
        val s = service()
        BlockActivity.showingFor = YT
        s.onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun blockScreenShowingForAnotherAppStillBlocks() {
        runBlocking { container.settings.update { it.copy(lock = it.lock.copy(lockedPackages = setOf(YT, "com.example.other"))) } }
        val s = service()
        BlockActivity.showingFor = YT
        s.onAccessibilityEvent(event("com.example.other"))
        assertEquals("com.example.other", shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun skippedEventIsRecheckedWhileTheAppStaysInFront() {
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNotNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofSeconds(1))
        s.onAccessibilityEvent(event(YT)) // inside the burst guard: skipped
        assertNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofSeconds(2))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun skippedRecheckDoesNothingOnceAnotherAppIsInFront() {
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNotNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofSeconds(1))
        s.onAccessibilityEvent(event(YT))
        s.onAccessibilityEvent(event("com.example.other"))
        clock.advance(Duration.ofSeconds(2))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun lockedAppEventWithUnresolvableClassStillBlocks() {
        service().onAccessibilityEvent(event(YT, "android.widget.FrameLayout"))
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun lockedAppEventWithNoClassStillBlocks() {
        service().onAccessibilityEvent(event(YT, null))
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun systemWindowsDoNotMoveTheForegroundApp() {
        setLock { it.copy(active = ActiveUnlock(YT, clock.instant().plus(Duration.ofMinutes(10)))) }
        val s = service()
        s.onAccessibilityEvent(event(YT))
        s.onAccessibilityEvent(event("com.android.systemui", "com.android.systemui.volume.VolumeDialog")) // not an activity
        s.onAccessibilityEvent(event("com.android.systemui", null))
        assertNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMinutes(10))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(10))
        val started = shadowOf(app).nextStartedActivity
        assertEquals(YT, started.getStringExtra("pkg"))
    }

    @Test
    fun expiryRelocksAppUnderneathWhenBlockScreenWasLastWindowSeen() {
        setLock { it.copy(active = ActiveUnlock(YT, clock.instant().plus(Duration.ofMinutes(10)))) }
        val s = service()
        s.onAccessibilityEvent(event(app.packageName, blockScreenClass)) // finished after the unlock; YT sent nothing
        clock.advance(Duration.ofMinutes(10))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(10))
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun expiryRelocks() {
        setLock { it.copy(active = ActiveUnlock(YT, clock.instant().plus(Duration.ofMinutes(10)))) }
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNull("unlocked app is let through", shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMinutes(10))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(10))
        val started = shadowOf(app).nextStartedActivity
        assertEquals(BlockActivity::class.java.name, started.component!!.className)
        assertEquals(YT, started.getStringExtra("pkg"))
    }

    // --- C1: an app already in front when bedtime comes, or when settings change ---

    @Test
    fun appAlreadyInFrontAtBedtimeIsBlocked() {
        clock.advance(Duration.ofMinutes(-35)) // 22:55
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNull("before bedtime YouTube is allowed", shadowOf(app).nextStartedActivity)
        // Shorts keep scrolling inside one activity: no new window event arrives at 23:00.
        clock.advance(Duration.ofMinutes(5))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        val started = shadowOf(app).nextStartedActivity
        assertNotNull("blocked at 23:00", started)
        assertEquals(BlockActivity::class.java.name, started.component!!.className)
        assertEquals(YT, started.getStringExtra("pkg"))
    }

    @Test
    fun bedtimeCheckIsArmedAgainForTheNextNight() {
        clock.advance(Duration.ofMinutes(-35)) // 22:55
        val s = service()
        s.onAccessibilityEvent(event("com.example.other"))
        clock.advance(Duration.ofMinutes(5))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(5))
        assertNull(shadowOf(app).nextStartedActivity)
        // The next evening, YouTube is open before bedtime and stays open.
        clock.advance(Duration.ofHours(23).plusMinutes(55)) // 22:55 on the 21st
        s.onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMinutes(5))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(24))
        assertEquals(YT, shadowOf(app).nextStartedActivity?.getStringExtra("pkg"))
    }

    @Test
    fun eventsBeforeSettingsLoadAreReevaluated() {
        val controller = Robolectric.buildService(LockService::class.java).create().also { controllers += it }
        val s = controller.get()
        // Settings load off the main thread, so they are usually not loaded yet here. On a
        // slower machine they may already be, so don't assert it: either way the event sent
        // at start-up must end with YouTube blocked.
        s.onAccessibilityEvent(event(YT))
        eventually("service ready") { s.ready }
        eventually("blocked once settings load") { shadowOf(app).peekNextStartedActivity() != null }
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun addingTheForegroundAppToTheListBlocksIt() {
        runBlocking { container.settings.update { it.copy(lock = it.lock.copy(lockedPackages = setOf("com.example.other"))) } }
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
        runBlocking { container.settings.update { it.copy(lock = it.lock.copy(lockedPackages = setOf("com.example.other", YT))) } }
        eventually("blocked after YouTube is added") { shadowOf(app).peekNextStartedActivity() != null }
        assertEquals(YT, shadowOf(app).nextStartedActivity.getStringExtra("pkg"))
    }

    @Test
    fun screenOnIntoALockedAppBlocksIt() {
        // The handler's delay does not run while the phone sleeps, so screen-on looks again.
        clock.advance(Duration.ofMinutes(-35)) // 22:55
        val s = service()
        s.onAccessibilityEvent(event(YT))
        assertNull(shadowOf(app).nextStartedActivity)
        clock.advance(Duration.ofMinutes(35)) // 23:30, but the handler has not caught up
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(YT, shadowOf(app).nextStartedActivity?.getStringExtra("pkg"))
    }

    @Test
    fun serviceComponentMatchesWhatLockStatusChecks() {
        val info = app.packageManager.getServiceInfo(ComponentName(app, LockService::class.java), PackageManager.GET_META_DATA)
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", info.permission)
        val flat = ComponentName(app, LockService::class.java).flattenToShortString()
        assertEquals("app.dailylife/.lock.LockService", flat)
        Settings.Secure.putString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, flat)
        assertTrue(isLockServiceEnabled(app))
    }

    // --- the block screen ---

    @Test
    fun blockScreenShowsBookAndReadInstead() {
        runBlocking {
            container.library.saveBook(Book("b1", "The Alchemist", 200, 112))
            container.library.setCurrent("b1")
        }
        launchBlock()
        eventually("book shown") { rule.onAllNodes(hasTestTag("lock_book")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("The Alchemist").assertIsDisplayed()
        rule.onNodeWithText("Page 112 of 200").assertIsDisplayed()
        rule.onNodeWithTag("lock_read").performClick()
        val started = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component!!.className)
        assertEquals("reading", started.getStringExtra("route"))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP, started.flags and (Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    @Test
    fun backGoesHomeAndFinishes() {
        val scenario = launchBlock()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertTrue(started.hasCategory(Intent.CATEGORY_HOME))
        scenario.onActivity { assertTrue(it.isFinishing) }
    }

    @Test
    fun noUnlocksLeftHidesUnlockOption() {
        setLock { it.copy(unlocksUsed = mapOf(night to 1)) }
        launchBlock()
        rule.onNodeWithText("Locked until 06:00").assertIsDisplayed()
        rule.onNodeWithTag("lock_unlock").assertDoesNotExist()
    }

    @Test
    fun staleWaitFromEarlierVisitNeverLetsSubmitPass() {
        setLock { it.copy(wait = WaitState(YT, clock.instant().minus(Duration.ofMinutes(5)))) }
        launchBlock()
        eventually("stale wait cleared") { lockState().wait == null }
        rule.onNodeWithTag("lock_block").assertIsDisplayed()
        rule.onAllNodes(hasTestTag("lock_submit")).assertCountEquals(0)
        startWaiting()
        rule.onNodeWithTag("lock_submit").assertIsNotEnabled()
    }

    // --- the unlock ---

    @Test
    fun unlockButtonWaitsSixtySeconds() {
        launchBlock()
        startWaiting()
        rule.onNodeWithTag("lock_unlocks_left").assertIsDisplayed()
        rule.onNodeWithText("1 unlock left tonight").assertIsDisplayed()
        rule.onNodeWithTag("lock_submit").assertIsNotEnabled()
        tick(Duration.ofSeconds(59))
        rule.onNodeWithTag("lock_submit").assertIsNotEnabled()
        tick(Duration.ofSeconds(1))
        rule.onNodeWithTag("lock_submit").assertIsEnabled()
    }

    @Test
    fun correctSentenceUnlocksAndFinishes() {
        val scenario = launchBlock()
        startWaiting()
        tick(Duration.ofSeconds(60))
        rule.onNodeWithText("Type: \"I choose to open YouTube now\"").assertIsDisplayed()
        rule.onNodeWithTag("lock_input").performTextInput("i choose to open youtube now")
        rule.onNodeWithTag("lock_submit").performClick()
        eventually("unlock saved") { lockState().active != null }
        val st = lockState()
        assertEquals(YT, st.active!!.pkg)
        assertEquals(clock.instant().plusSeconds(600), st.active!!.until)
        assertNull(st.wait)
        eventually("activity finished") { rule.waitForIdle(); var done = false; scenario.onActivity { done = it.isFinishing }; done }
    }

    @Test
    fun wrongSentenceIsRejected() {
        launchBlock()
        startWaiting()
        tick(Duration.ofSeconds(60))
        rule.onNodeWithTag("lock_input").performTextInput("something else")
        rule.onNodeWithTag("lock_submit").performClick()
        eventually("error shown") { rule.onAllNodes(hasTestTag("lock_wrong")).fetchSemanticsNodes().isNotEmpty() }
        assertNull(lockState().active)
    }

    @Test
    fun leavingBlockActivityCancelsWait() {
        val scenario = launchBlock()
        startWaiting()
        scenario.moveToState(Lifecycle.State.CREATED) // onStop: Home, Back or the screen going off
        eventually("wait cancelled") { lockState().wait == null }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEquals(n: Int) =
        assertEquals(n, fetchSemanticsNodes().size)
}
