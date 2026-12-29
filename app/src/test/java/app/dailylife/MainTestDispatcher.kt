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

    private val onMain get() = Looper.myLooper() == Looper.getMainLooper()

    /**
     * Compose asks this once, when it sets a page's work up, and leaves the dispatcher out for good after a "no". It sets up on
     * the main thread, so "I am there already" would be that no: it always gets a yes. Everyone else asks again each time.
     */
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = !onMain || askedByCompose()

    private fun askedByCompose() = StackWalker.getInstance().walk { calls ->
        calls.limit(4).anyMatch { it.className.endsWith(".FrameDeferringContinuationInterceptor") && it.methodName == "interceptContinuation" }
    }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        // On the main thread only a yield comes here.
        if (onMain) here.dispatch(context, block) else main.post(block)
    }
}
