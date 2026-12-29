package app.dailylife

import android.os.Handler
import android.os.Looper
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
 * It also starts nothing in the background: that work would go on after its test and break the next one. A test about the start
 * itself turns it on.
 */
open class TestBase : DailyLifeApp() {
    override val rescheduleOnStart = false

    override fun onCreate() {
        val main = Handler(Looper.getMainLooper())
        val sent = AtomicBoolean()
        val drawer = AndroidUiDispatcher.Main[ContinuationInterceptor]!!
        listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch").forEach { ReflectionHelpers.setField(drawer, it, false) }
        before?.dispose()
        before = Snapshot.registerGlobalWriteObserver {
            if (sent.compareAndSet(false, true)) main.post { sent.set(false); Snapshot.sendApplyNotifications() }
        }
        Snapshot.sendApplyNotifications()
        super.onCreate()
    }

    private companion object {
        var before: ObserverHandle? = null
    }
}
