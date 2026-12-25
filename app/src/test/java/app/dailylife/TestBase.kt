package app.dailylife

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app in every test. Compose tells its pages of a change through one message on the main thread, and sends no second one
 * until that has arrived. Robolectric empties the main thread's queue between tests: a message lost there leaves every page
 * after it waiting for ever ("did not get idle", or a wait that never ends). So each test app passes the changes on itself.
 */
open class TestBase : DailyLifeApp() {
    override fun onCreate() {
        val main = Handler(Looper.getMainLooper())
        val sent = AtomicBoolean()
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
