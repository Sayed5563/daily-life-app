package app.dailylife

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.AndroidUiDispatcher
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.ContinuationInterceptor
import org.robolectric.util.ReflectionHelpers

/**
 * The app in every test. Compose tells its pages of a change through one message on the main thread, and sends no second one
 * until that has arrived. Robolectric empties the main thread's queue between tests: a message lost there leaves every page
 * after it waiting for ever ("did not get idle", or a wait that never ends). So each test app passes the changes on itself.
 * The dispatcher that draws real windows waits for its one message in the same way, so it begins anew too.
 *
 * In a test, unlike on a phone, a page takes new data on the thread it comes from. When the main thread draws the page in that
 * same moment the change can be lost, and the page keeps showing the old. So what comes from another thread is told once more on
 * the main thread, where nothing is being drawn.
 */
open class TestBase : DailyLifeApp() {
    override fun onCreate() {
        val main = Handler(Looper.getMainLooper())
        val sent = AtomicBoolean()
        val drawer = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
        listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch").forEach { ReflectionHelpers.setField(drawer, it, false) }
        before?.dispose()
        before = Snapshot.registerGlobalWriteObserver { state ->
            if (Looper.myLooper() != Looper.getMainLooper()) main.post { tellAgain(state) }
            if (sent.compareAndSet(false, true)) main.post { sent.set(false); Snapshot.sendApplyNotifications() }
        }
        Snapshot.sendApplyNotifications()
        super.onCreate()
    }

    /** Written with something else and back in one step: nobody sees the something else, but whoever shows [state] draws again. */
    @Suppress("UNCHECKED_CAST")
    private fun tellAgain(state: Any) {
        val value = state as? MutableState<Any?> ?: return
        Snapshot.withMutableSnapshot {
            val now = value.value
            value.value = Any()
            value.value = now
        }
        Snapshot.sendApplyNotifications()
    }

    private companion object {
        var before: ObserverHandle? = null
    }
}
