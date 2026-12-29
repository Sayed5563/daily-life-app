package app.dailylife

import android.os.Handler
import android.os.Looper
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/**
 * Runs what a page does as a phone does it: always on the main thread. What is there already goes on at once, like Compose's own
 * test dispatcher; what comes from another thread is passed to the main one first. Compose's own goes on right there, on the
 * other thread. When the main thread works on the page in that same moment a change can be lost, and the test waits for ever.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainTestDispatcher : OpenTestDispatcher() {
    private val main = Handler(Looper.getMainLooper())

    override val scheduler = TestCoroutineScheduler()
    private val here = UnconfinedTestDispatcher(scheduler)

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = Looper.myLooper() != Looper.getMainLooper()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        // On the main thread only a yield comes here.
        if (isDispatchNeeded(context)) main.post(block) else here.dispatch(context, block)
    }
}
