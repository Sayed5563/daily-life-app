package app.dailylife

import android.app.Application
import android.util.Log
import androidx.core.os.UserManagerCompat
import kotlinx.coroutines.CancellationException
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class DailyLifeApp : Application() {
    lateinit var container: AppContainer
        protected set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Tests replace the container (fixed clock) by overriding this. */
    protected open fun createContainer(): AppContainer = AppContainer(this)

    /** Tests turn this off so start-up does not race their own scheduling. */
    protected open val rescheduleOnStart: Boolean = true

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        Notifications.createChannels(this)
        // Before the first unlock after a restart (direct boot) settings cannot be read; the receivers use the copy.
        if (rescheduleOnStart && UserManagerCompat.isUserUnlocked(this)) refreshOutside()
    }

    /** Re-plans every alarm and refreshes what the app shows outside itself, off the main thread. */
    fun refreshOutside() {
        appScope.launch {
            try {
                AlarmScheduler(this@DailyLifeApp, container).rescheduleAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("DailyLifeApp", "Start-up rescheduling failed", e)
            }
        }
    }
}
