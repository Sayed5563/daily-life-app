package app.dailylife.setup

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.MainActivity
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.Lang
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Someone who already uses the app: a mixed week the questions could never have made. */
private val MixedWeek = DayOfWeek.entries.associateWith {
    when (it) {
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY -> DayTemplate.STUDENT
        DayOfWeek.WEDNESDAY -> DayTemplate.WORKER
        DayOfWeek.SUNDAY -> DayTemplate.EMPTY
        else -> DayTemplate.WEEKEND
    }
}

class MixedWeekTestApp : SetupTestApp() {
    override fun createContainer() = super.createContainer().also { c ->
        // With its names known, the app does not look them up in the background and save them half way through a test.
        val place = Leeds.copy(names = mapOf(Lang.EN to "Leeds", Lang.AR to "ليدز"))
        runBlocking { c.settings.update { it.copy(setupDone = true, place = place, week = MixedWeek) } }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = MixedWeekTestApp::class, qualifiers = "w412dp-h915dp")
class MineFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val c get() = (ApplicationProvider.getApplicationContext<Application>() as DailyLifeApp).container
    private fun shown(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(tag: String) = rule.waitUntil(HANG_GUARD_MS) { shown(tag) }
    private fun tap(tag: String, scroll: Boolean = false) {
        wait(tag)
        if (scroll) rule.onNodeWithTag(tag).performScrollTo()
        rule.onNodeWithTag(tag).performClick()
    }

    private fun open() {
        tap("tab_me")
        tap("row_mine", scroll = true)
        wait("goal_GET_FIT")
    }

    @Test
    fun leavingChangesNothing() {
        val before = runBlocking { c.settings.settings.first() }
        open()
        tap("goal_FAMILY", scroll = true)
        tap("continue")
        tap("day_worker")
        tap("continue")
        tap("level_HARD")
        tap("continue")
        wait("plan_programme")
        tap("skip")
        wait("me_screen")
        assertEquals(before, runBlocking { c.settings.settings.first() })
        assertTrue(runBlocking { c.programmes.active().first() }.isEmpty())
    }

    @Test
    fun startingKeepsAWeekNobodyTouchedAndUsesTheChangedProgramme() {
        open()
        tap("goal_LESS_PHONE", scroll = true)
        tap("continue")
        wait("day_student")
        tap("continue")
        tap("level_MEDIUM")
        tap("continue")
        wait("plan_programme")
        rule.onNodeWithTag("plan_programme_title").assertTextEquals("No Shorts in bed")
        tap("plan_programme_change")
        wait("pick_wake-early")
        // The sheet lives in its own window, which slides in: a finger tap here can land before it is in place.
        rule.onNodeWithTag("pick_wake-early").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(HANG_GUARD_MS) { !shown("pick_sheet") }
        rule.onNodeWithTag("plan_programme_title").assertTextEquals("Wake up early")
        tap("continue")
        wait("me_screen")
        val s = runBlocking { c.settings.settings.first() }
        assertEquals(MixedWeek, s.week)
        assertEquals("study-smarter", s.pathPick?.pathId)
        val run = runBlocking { c.programmes.active().first() }.single()
        assertEquals("wake-early" to Level.MEDIUM, run.programme.id to run.level)
    }

    @Test
    fun withThreeProgrammesGoingItSaysSoAndStartStillSavesTheRest() {
        runBlocking {
            listOf("get-fit", "read-daily", "type-faster").forEach {
                c.programmes.start(c.programmeLibrary.programme(it)!!, Level.EASY, true, null).getOrThrow()
            }
        }
        open()
        tap("goal_LESS_PHONE", scroll = true)
        repeat(3) { step ->
            tap("continue")
            wait(listOf("day_student", "level_EASY", "plan_programme")[step])
        }
        assertTrue(!shown("plan_programme_change"))
        rule.onNodeWithTag("plan_programme_title").assertTextEquals("No programme yet")
        tap("continue")
        wait("me_screen")
        assertEquals("study-smarter", runBlocking { c.settings.settings.first() }.pathPick?.pathId)
        assertEquals(3, runBlocking { c.programmes.active().first() }.size)
    }
}
