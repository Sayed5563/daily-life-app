package app.dailylife

import android.os.Looper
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
