package app.dailylife.limit

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.dailylife.HANG_GUARD_MS
import app.dailylife.MainActivity
import app.dailylife.alarm.AlarmReceiver
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.core.things.Thing
import app.dailylife.lock.MutableClock
import app.dailylife.today.TodayTestApp
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

class ThingTimerApp : TodayTestApp() {
    val moving = MutableClock(Instant.parse("2027-03-20T13:42:00Z"), ZoneId.of("Europe/London"))
    override val clock: Clock get() = moving
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp", application = ThingTimerApp::class)
class ThingTimerTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app = ApplicationProvider.getApplicationContext<ThingTimerApp>()
    private val c get() = app.container
    private val timers by lazy { TimeLimitController(app, c) }
    private val today = LocalDate.of(2027, 3, 20)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Notifications.createChannels(app)
        runBlocking { c.settings.update { it.copy(things = listOf(Thing("a", "Read", minutes = 20), Thing("b", "Shop"))) } }
    }

    private fun session() = runBlocking { c.settings.activeLimit.first() }
    private fun done() = runBlocking { c.plan.doneBlockIds(today).first() }
    private fun pass(minutes: Long) = app.moving.advance(Duration.ofMinutes(minutes))
    private fun eventually(what: String, ok: () -> Boolean) = rule.waitUntil(what, HANG_GUARD_MS) { rule.waitForIdle(); ok() }
    private fun waitFor(tag: String) = eventually(tag) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    private fun says(id: String, text: String) = eventually(text) { runCatching { rule.onNodeWithTag("thing_$id").assertTextContains(text, substring = true) }.isSuccess }

    private fun ring() = runBlocking {
        AlarmReceiver().handle(
            app,
            Intent(app, AlarmReceiver::class.java).setAction(AlarmScheduler.ACTION_ALARM).putExtra(AlarmScheduler.EXTRA_CODE, 130)
                .putExtra(AlarmScheduler.EXTRA_KIND, AlarmScheduler.KIND_LIMIT),
        )
    }

    @Test
    fun startCountsDownStopKeepsTheMinutesAndTheAlarmTicks() {
        waitFor("start_a")
        rule.onAllNodes(hasTestTag("start_b")).assertCountEquals(0)
        says("a", "20 min")
        rule.onNodeWithTag("start_a").performScrollTo().performClick()
        waitFor("stop_a")
        assertEquals("thing:a" to 20, session()!!.let { it.blockId to it.limitMinutes })
        pass(8)
        says("a", "12 min left")
        rule.onNodeWithTag("stop_a").performClick()
        eventually("stopped") { session() == null }
        assertTrue(done().isEmpty())
        waitFor("start_a")
        says("a", "12 min left")
        rule.onNodeWithTag("gaming_status", useUnmergedTree = true).assertTextEquals("Do one thing first")
        rule.onNodeWithTag("start_a").performClick()
        eventually("goes on with what is left") { session()?.limitMinutes == 12 }
        // An old alarm that comes late ticks nothing that still runs.
        runBlocking { timers.tickIfThing(session()!!) }
        assertTrue(done().isEmpty())
        pass(12)
        ring()
        eventually("ticked") { done() == setOf("a") }
        // Reading took nothing from the gaming time.
        eventually("play is open") { runCatching { rule.onNodeWithTag("gaming_status", useUnmergedTree = true).assertTextEquals("90 min left today") }.isSuccess }
        val n = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(130)
        assertEquals("Read", n.extras.getString("android.title"))
        rule.onAllNodes(hasTestTag("start_a")).assertCountEquals(0)
    }

    @Test
    fun tickingByHandStopsTheTimer() {
        waitFor("start_a")
        rule.onNodeWithTag("start_a").performScrollTo().performClick()
        waitFor("stop_a")
        rule.onNodeWithTag("thing_a").performClick()
        eventually("ticked and stopped") { done() == setOf("a") && session() == null }
        eventually("no alarm left") { shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.none { shadowOf(it.operation).requestCode == 130 } }
        ring()
        assertNull("nothing runs, nothing rings", shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(130))
    }

    @Test
    fun moreTimeKeepsTheNameOnTheCountdown() {
        fun title() = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(Notifications.ID_LIMIT_RUNNING).extras.getString("android.title")
        runBlocking { timers.startThing("a") }
        assertEquals("Read", title())
        runBlocking { assertTrue(timers.extend()) }
        assertEquals("Read", title())
    }

    @Test
    fun oneTimerAtATime() {
        runBlocking {
            timers.startThing("a")
            pass(5)
            timers.startGaming()
        }
        assertEquals("gaming" to 90, session()!!.let { it.blockId to it.limitMinutes })
        runBlocking { timers.startThing("a") }
        assertEquals("thing:a" to 15, session()!!.let { it.blockId to it.limitMinutes })
    }

    @Test
    fun stoppedAfterItsEndWithoutAnyAlarmItIsStillDoneAndCountsNoMore() {
        runBlocking { timers.startThing("a") }
        pass(60)
        runBlocking { timers.stop() }
        assertEquals(setOf("a"), done())
        assertEquals(20, runBlocking { c.logs.logs(today, today).first().limits }.single().second.usedMinutes)
    }

    @Test
    fun deletingAThingStopsItsTimerAndNoOther() {
        runBlocking {
            timers.startThing("a")
            timers.stopThing("b")
            assertNotNull(session())
            timers.stopThing("a")
        }
        assertNull(session())
        assertTrue(done().isEmpty())
    }

    @Test
    fun aTimerIsChosenOnThePage() {
        waitFor("add_thing")
        rule.onNodeWithTag("add_thing").performScrollTo().performClick()
        waitFor("thing_page")
        rule.onNodeWithTag("thing_name").performTextInput("Gym")
        rule.onNodeWithTag("thing_timer").performScrollTo().performClick()
        waitFor("thing_more")
        rule.onNodeWithTag("thing_more").performScrollTo().performClick()
        rule.onNodeWithTag("thing_minutes").assertTextEquals("25m")
        rule.onNodeWithTag("thing_save").performScrollTo().performClick()
        eventually("saved") { runBlocking { c.settings.settings.first() }.things.last().let { it.name == "Gym" && it.minutes == 25 } }
    }

    @Test
    fun theRingingScreenStopsByItselfWhenTheTimerIsGone() {
        var starts = 0
        var stops = 0
        TimeUpActivity.playerFactory = { object : AlarmPlayer { override fun start() { starts++ } override fun stop() { stops++ } } }
        runBlocking { timers.startThing("a") }
        pass(20)
        val screen = Robolectric.buildActivity(TimeUpActivity::class.java).setup().get()
        fun until(ok: () -> Boolean) {
            val end = System.currentTimeMillis() + HANG_GUARD_MS
            while (!ok()) { check(System.currentTimeMillis() < end); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        }
        until { starts == 1 }
        runBlocking { timers.startGaming() }
        until { screen.isFinishing }
        assertEquals(1, stops)
        assertEquals("gaming", session()!!.blockId)
    }
}
