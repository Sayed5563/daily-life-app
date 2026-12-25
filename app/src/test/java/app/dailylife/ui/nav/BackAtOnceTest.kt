package app.dailylife.ui.nav

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.settings.Lang
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.DailyLifeTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Back in the very moment in which a page closes by itself, before the next picture is drawn. In a real window, without the
 * rule of the Compose tests: that one draws at once and never leaves such a moment. All in one test, as only the first real
 * window of a test process is drawn.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w384dp-h1200dp-xhdpi", application = TodayTestApp::class)
class BackAtOnceTest {
    private val app = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private lateinit var window: ComponentActivity
    private var crash: Throwable? = null

    private fun roots(v: View): List<RootForTest> =
        (if (v is RootForTest) listOf(v) else emptyList()) + (if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList())
    private fun nodes() = WindowInspector.getGlobalWindowViews().flatMap { roots(it) }.flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    private fun there(tag: String) = nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun tap(tag: String) {
        nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == tag && SemanticsActions.OnClick in it.config }.config[SemanticsActions.OnClick].action!!()
    }
    private fun back() = window.onBackPressedDispatcher.onBackPressed()
    private fun swipe(to: Float) = window.onBackPressedDispatcher.run {
        dispatchOnBackStarted(BackEventCompat(0f, 500f, 0f, BackEventCompat.EDGE_LEFT))
        idle(50)
        dispatchOnBackProgressed(BackEventCompat(100f, 500f, to, BackEventCompat.EDGE_LEFT))
        idle(50)
    }
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun until(tag: String) {
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (!there(tag) && crash == null) {
            check(System.currentTimeMillis() < end) { "$tag never came" }
            idle(50)
            Thread.sleep(5)
        }
        assertNull(crash?.stackTraceToString(), crash)
    }

    /** [today]: two pages were closed, so it ends on Today. Otherwise on Run. */
    private fun together(name: String, today: Boolean, what: () -> Unit) {
        until("tab_run")
        tap("tab_run")
        until("run_to_settings")
        app.container.live.start(StarterPlan.free(15), List(3) { null })
        until("run_open_active")
        tap("run_open_active")
        idle(700)
        app.container.live.end()
        until("run_throw")
        tap("run_throw")
        until("run_throw_yes")
        what()
        idle(1_500)
        assertNull("$name: ${crash?.stackTraceToString()}", crash)
        app.container.live.clear()
        idle(500)
        assertEquals("$name: on Run", !today, there("run_to_settings"))
        // Back still works afterwards.
        tap("tab_run")
        until("run_to_settings")
        tap("run_to_settings")
        until("run_voice")
        back()
        idle(1_000)
        assertTrue("$name: back is dead", there("run_to_settings") && !there("run_voice"))
        assertFalse(name, window.isFinishing)
    }

    @Test fun backWhileAPageClosesNeverStopsTheApp() {
        Thread.currentThread().setUncaughtExceptionHandler { _, e -> if (crash == null) crash = e }
        window = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        window.setContent { DailyLifeTheme(Lang.EN) { AppNav() } }
        together("back, then closed", today = false) { back(); tap("run_throw_yes") }
        together("closed, then back", today = true) { tap("run_throw_yes"); back() }
        together("back twice", today = true) { back(); back() }
        together("swipe, tapped halfway", today = false) { swipe(0.5f); tap("run_throw_yes"); idle(100); back() }
        together("swipe, tapped at its end", today = false) { swipe(0.9f); back(); tap("run_throw_yes") }
        together("swipe let go, then closed", today = false) { swipe(0.5f); window.onBackPressedDispatcher.dispatchOnBackCancelled(); tap("run_throw_yes") }
        together("closed, then swipe", today = true) { tap("run_throw_yes"); swipe(0.5f); back() }
        together("swipe, then back again", today = true) { swipe(0.5f); back(); idle(1_000); back() }
        // On the first page back leaves the app.
        tap("tab_today")
        idle(1_000)
        back()
        assertTrue(window.isFinishing)
    }
}
