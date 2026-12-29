package app.dailylife

import android.os.Looper
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/**
 * Taps what a finger could tap. A plain performClick on something scrolled out of sight taps an empty place and says nothing,
 * and the test then waits for what never comes. A page can move by itself while its data loads, so this scrolls right before
 * the tap, and fails at once when there is still nothing to see.
 */
fun SemanticsNodeInteraction.tap(): SemanticsNodeInteraction {
    // Not everything stands on a page that scrolls.
    runCatching { performScrollTo() }
    assertIsDisplayed()
    return performClick()
}
