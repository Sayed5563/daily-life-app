package app.dailylife.lock

import app.dailylife.TestBase
import android.content.ComponentName
import android.content.Intent
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.AppContainer
import app.dailylife.HANG_GUARD_MS
import app.dailylife.MainActivity
import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.things.Thing
import app.dailylife.limit.TimeLimitController
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 15:00 on a Saturday in March: no night lock. */
class GameTestApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T15:00:00Z"), ZoneId.of("Europe/London"))
    override fun createContainer() = AppContainer(this, clock)
    override val rescheduleOnStart = false
}

private const val GAME = "com.example.game"
private const val HOME = "com.example.launcher"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp", application = GameTestApp::class)
class GameLockAppTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GameTestApp>()
    private val c get() = app.container
    private val today = LocalDate.of(2027, 3, 20)
    private val main = shadowOf(Looper.getMainLooper())
    private var scenario: ActivityScenario<BlockActivity>? = null
    private var service: LockService? = null
    private var destroy = {}

    @Before
    fun setUp() {
        BlockActivity.autoTick = false
        BlockActivity.showingFor = null
        for (p in listOf(GAME, HOME)) shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(p, "$p.MainScreen"))
        runBlocking { c.settings.update { it.copy(gamingClosed = true, gamingApps = setOf(GAME)) } }
    }

    @After
    fun cleanUp() {
        BlockActivity.autoTick = true
        BlockActivity.showingFor = null
        runCatching { scenario?.close() }
        destroy()
    }

    private fun eventually(what: String, check: () -> Boolean) {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (true) {
            main.idle()
            if (check()) return
            if (System.currentTimeMillis() >= deadline) throw AssertionError("Timed out waiting for $what")
            Thread.sleep(20)
        }
    }

    private fun session() = runBlocking { c.settings.activeLimit.first() }
    private fun used() = runBlocking { c.logs.logs(today, today).first().limits.map { it.second.usedMinutes } }
    private fun start(minutes: Int = 30) = runBlocking { c.settings.setActiveLimit(TimeLimitSession("gaming", app.clock.instant(), minutes)) }
    private fun things(vararg t: Thing) = runBlocking { c.settings.update { it.copy(things = t.toList()) } }

    private fun startService() {
        val controller = Robolectric.buildService(LockService::class.java).create()
        destroy = { runCatching { controller.destroy() } }
        service = controller.get()
        eventually("service ready") { service!!.ready }
    }

    private fun open(pkg: String, cls: String = "$pkg.MainScreen") = service!!.onAccessibilityEvent(
        AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = pkg; className = cls },
    )

    private fun pass(d: Duration) {
        app.clock.advance(d)
        main.idleFor(d)
    }

    private fun blocked(): String? = shadowOf(app).nextStartedActivity?.takeIf { it.component?.className == BlockActivity::class.java.name }?.getStringExtra("pkg")

    // --- the service ---

    @Test
    fun aPickedAppIsClosedByDayAndOthersAreNot() {
        startService()
        open(HOME)
        assertNull(blocked())
        open(GAME)
        assertEquals(GAME, blocked())
    }

    @Test
    fun switchedOffNothingIsClosed() {
        runBlocking { c.settings.update { it.copy(gamingClosed = false) } }
        startService()
        open(GAME)
        assertNull(blocked())
    }

    @Test
    fun openWhileTimeRunsAndClosedWhenItEndsWithoutAnyNewWindow() {
        start(30)
        startService()
        open(GAME)
        assertNull(blocked())
        pass(Duration.ofMinutes(29))
        assertNull(blocked())
        pass(Duration.ofMinutes(1))
        assertEquals(GAME, blocked())
        assertNotNull("it rings until answered", session())
    }

    @Test
    fun aGameOpenedBeforeTheSettingsWereReadStillClosesWhenTimeEnds() {
        start(30)
        val controller = Robolectric.buildService(LockService::class.java).create()
        destroy = { runCatching { controller.destroy() } }
        service = controller.get()
        open(GAME)
        eventually("service ready") { service!!.ready }
        assertNull(blocked())
        pass(Duration.ofMinutes(30))
        assertEquals(GAME, blocked())
    }

    @Test
    fun stoppingWhileInTheGameClosesIt() {
        start()
        startService()
        open(GAME)
        runBlocking { c.settings.setActiveLimit(null) }
        eventually("closed") { blocked() == GAME }
    }

    @Test
    fun leavingTheGameStopsTheTimeAndCountsOnlyWhatWasPlayed() {
        start()
        startService()
        open(GAME)
        pass(Duration.ofMinutes(10))
        open(HOME)
        pass(Duration.ofSeconds(61))
        eventually("stopped") { session() == null }
        assertEquals(listOf(10), used())
    }

    @Test
    fun aQuickLookAwayDoesNotStopIt() {
        start()
        startService()
        open(GAME)
        open(HOME)
        pass(Duration.ofSeconds(40))
        open(GAME)
        pass(Duration.ofMinutes(5))
        assertNotNull(session())
        assertNull(blocked())
    }

    @Test
    fun switchingTheScreenOffStopsItAtOnce() {
        start()
        startService()
        open(GAME)
        pass(Duration.ofMinutes(3))
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        eventually("stopped") { session() == null }
        assertEquals(listOf(3), used())
    }

    @Test
    fun timeForAConsoleRunsOn() {
        start()
        startService()
        open(app.packageName, MainActivity::class.java.name)
        open(HOME)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        pass(Duration.ofMinutes(20))
        assertNotNull(session())
    }

    // --- how the time is counted ---

    @Test
    fun aBegunMinuteCountsAndNothingAfterTheEnd() = runBlocking {
        val controller = TimeLimitController(app, c)
        start()
        app.clock.advance(Duration.ofSeconds(61))
        controller.stop()
        start()
        app.clock.advance(Duration.ofHours(3))
        controller.stop()
        assertEquals(listOf(2, 30), used())
    }

    @Test
    fun timeLeftRunningOvernightBelongsToYesterday() = runBlocking {
        start()
        app.clock.advance(Duration.ofHours(20))
        TimeLimitController(app, c).startGaming()
        assertEquals(listOf(30), used())
        assertEquals("the new day has all its time", 90, session()!!.limitMinutes)
    }

    // --- the screen over the app ---

    private fun launch(door: String) {
        scenario = ActivityScenario.launch(Intent(app, BlockActivity::class.java).putExtra(BlockActivity.EXTRA_PKG, GAME).putExtra(BlockActivity.EXTRA_LABEL, "Game"))
        shows(door)
    }

    private fun shows(door: String) = eventually("game_$door") { rule.onAllNodes(hasTestTag("game_$door")).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun oneThingFirstThenPlayHandsTheAppBack() {
        things(Thing("a", "Read"))
        launch("WAITS")
        rule.onNodeWithTag("game_play").assertDoesNotExist()
        runBlocking { c.plan.setBlockDone(today, "a", true) }
        shows("READY")
        rule.onNodeWithText("90 min left today").assertExists()
        rule.onNodeWithTag("game_play").performClick()
        eventually("playing") { session()?.limitMinutes == 90 }
        eventually("handed back") { rule.waitForIdle(); var done = false; scenario!!.onActivity { done = it.isFinishing }; done }
    }

    @Test
    fun theListOpensTheApp() {
        things(Thing("a", "Read"))
        launch("WAITS")
        rule.onNodeWithTag("game_list").performClick()
        eventually("opened") { shadowOf(app).nextStartedActivity?.component?.className == MainActivity::class.java.name }
    }

    @Test
    fun timeUpIsAnsweredWithDone() {
        start(30)
        app.clock.advance(Duration.ofMinutes(31))
        launch("TIME_UP")
        rule.onNodeWithTag("game_done").performClick()
        eventually("stopped") { session() == null }
        assertEquals(listOf(30), used())
    }

    @Test
    fun nothingLeftOffersNoPlay() {
        runBlocking { c.logs.addLimit(today, TimeLimitRecord("gaming", app.clock.instant(), 90, 90, 0)) }
        launch("NONE_LEFT")
        rule.onNodeWithTag("game_play").assertDoesNotExist()
    }

    @Test
    fun yesterdaysUnansweredTimeUpDoesNotStandInTheWay() {
        start(30)
        app.clock.advance(Duration.ofHours(20))
        launch("READY")
        assertEquals(listOf(30), used())
    }
}
