package app.dailylife

import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.robolectric.Shadows.shadowOf

/**
 * Upper bound for every wait in the UI tests. Waits end on their condition, never on this
 * deadline; it only stops a genuinely hung test. A short wall-clock deadline fails on a loaded
 * machine even when the code is right, so keep it generous.
 */
const val HANG_GUARD_MS = 120_000L

/**
 * Ends the work of a view model and waits until it has stopped. Call it before closing the database it reads: a query cut
 * off by the close fails in the background, and the failure is blamed on whichever test runs next.
 */
fun ViewModel.stopForTest() {
    val job = checkNotNull(viewModelScope.coroutineContext[Job])
    viewModelScope.cancel()
    val end = System.currentTimeMillis() + HANG_GUARD_MS
    while (!job.isCompleted) {
        check(System.currentTimeMillis() < end) { "The view model never stopped" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
}

/** Waits for [check]. What the page has to do comes to the main thread first, so that runs before each look, also when the check itself asks the database. */
fun ComposeTestRule.eventually(check: () -> Boolean) = waitUntil(HANG_GUARD_MS) { waitForIdle(); check() }

/** How long a page may go on moving before a tap on it gives up. */
private const val SETTLE_MS = 20_000L

/**
 * Taps what a finger could tap. A plain performClick on something scrolled out of sight taps an empty place and says nothing,
 * and the test then waits for what never comes. A page can move by itself while its data loads, so this looks and taps in one
 * go, scrolls again when it has moved away, and fails with the reason when there is still nothing to see. What a tap opens can
 * need the database first, so it also waits for the thing to come.
 */
fun SemanticsNodeInteraction.tap(): SemanticsNodeInteraction {
    val end = System.currentTimeMillis() + SETTLE_MS
    while (true) {
        val missing = runCatching { fetchSemanticsNode() }.exceptionOrNull()
        if (missing != null) {
            if (System.currentTimeMillis() > end) throw missing
            Thread.sleep(10)
            continue
        }
        // Not everything stands on a page that scrolls.
        runCatching { performScrollTo() }
        var seen = false
        performTouchInput {
            seen = visibleSize.width > 0 && visibleSize.height > 0
            if (seen) click()
        }
        if (seen) return this
        if (System.currentTimeMillis() > end) throw AssertionError("Nothing to tap, it is out of sight: ${fetchSemanticsNode().config}")
        Thread.sleep(10)
    }
}
