package app.dailylife.programme

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.core.programme.Level
import app.dailylife.lock.MutableClock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")

/** A hang guard for waits that end on a condition, not a deadline to hit. */
private const val WAIT_LIMIT_MS = 120_000L

class FinishOnceTestApp : DailyLifeApp() {
    val clock = MutableClock(Instant.parse("2027-10-14T10:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true) } }
    }
    override val rescheduleOnStart = false
}

/** A run that ended while the app was closed shows its Finished screen once, and only once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinishOnceTestApp::class)
class FinishOnceTest {
    @get:org.junit.Rule
    val rule = androidx.compose.ui.test.junit4.createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<FinishOnceTestApp>()
    private val container get() = app.container

    private fun start(id: String): Run = runBlocking {
        container.programmes.start(container.programmeLibrary.programme(id)!!, Level.EASY, true, null).getOrThrow()
    }

    private fun vm() = ProgrammesViewModel(container.programmes, container.programmeLibrary, app.clock, container.photos)

    /**
     * Waits until [cond] holds. The wait ends on the condition, never on elapsed time: the limit is only a guard
     * against a real hang. (A 5 s limit failed on a loaded CI machine, where Room's queries and the main looper
     * can take far longer than that even though the code is correct.)
     */
    private fun await(what: String, cond: () -> Boolean) {
        try {
            rule.waitUntil(WAIT_LIMIT_MS) {
                rule.waitForIdle()
                cond()
            }
        } catch (e: ComposeTimeoutException) {
            throw IllegalStateException("Timed out waiting for $what; runs=" + runBlocking { container.programmes.runs().first().map { it.id.take(4) + it.state + it.finishSeen } }, e)
        }
    }

    @Test
    fun everyFinishedRunWithoutASeenMarkIsPendingOneAtATime() {
        val a = start("wake-early")
        app.clock.advance(Duration.ofDays(1))
        val b = start("read-daily")
        app.clock.advance(Duration.ofDays(40)) // both are past their last day
        val vm = vm()
        vm.refresh()
        await("first pending") { vm.pendingFinish.value == a.id }
        runBlocking { container.programmes.markFinishSeen(a.id) }
        await("second pending") { vm.pendingFinish.value == b.id }
        runBlocking { container.programmes.markFinishSeen(b.id) }
        await("none pending") { vm.pendingFinish.value == null }
        // The next open: nothing is shown again.
        val next = vm()
        next.refresh()
        await("history loaded") { next.history.value.size == 2 }
        assertNull(next.pendingFinish.value)
    }

    @Test
    fun aRunFinishedBySomeOtherScreenIsStillPending() {
        // Another screen's finishDue() finishes every due run, returning them only to that caller.
        val a = start("wake-early")
        app.clock.advance(Duration.ofDays(1))
        val b = start("read-daily")
        val vm = vm()
        await("quiet start") { vm.history.value.isEmpty() }
        app.clock.advance(Duration.ofDays(40))
        val finished = runBlocking { container.programmes.finishDue() }
        assertEquals(2, finished.size)
        await("a pending") { vm.pendingFinish.value == a.id }
        runBlocking { container.programmes.markFinishSeen(a.id) }
        await("b pending") { vm.pendingFinish.value == b.id }
    }

    @Test
    fun stoppedAndActiveRunsAreNeverPending() {
        val a = start("wake-early")
        start("read-daily")
        runBlocking { container.programmes.stop(a.id) }
        val vm = vm()
        await("history has the stopped run") { vm.history.value.size == 1 }
        assertNull(vm.pendingFinish.value)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinishOnceTestApp::class)
class FinishOnceNavTest {
    @get:org.junit.Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensFinishedScreenOnceWhenTheAppComesToTheFront() {
        // The rule has already launched the activity; the run ends "while the app was closed", then the app comes to the front.
        val app = ApplicationProvider.getApplicationContext<FinishOnceTestApp>()
        val container = app.container
        val run = runBlocking {
            container.programmes.start(container.programmeLibrary.programme("wake-early")!!, Level.EASY, true, null).getOrThrow()
        }
        app.clock.advance(Duration.ofDays(20))
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitUntil(WAIT_LIMIT_MS) { rule.onAllNodes(hasTestTag("finished_screen")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("finished_screen").assertIsDisplayed()
        // It marks itself seen; leaving it does not bring it back.
        rule.waitUntil(WAIT_LIMIT_MS) { runBlocking { container.programmes.runs().first().first { it.id == run.id }.finishSeen } }
        rule.onNodeWithTag("finished_back").performScrollTo().performClick()
        rule.waitUntil(WAIT_LIMIT_MS) { rule.onAllNodes(hasTestTag("finished_screen")).fetchSemanticsNodes().isEmpty() }
        rule.waitForIdle()
        Thread.sleep(300)
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(hasTestTag("finished_screen")).fetchSemanticsNodes().size)
    }
}
