package app.dailylife

import android.app.Application
import android.util.Log
import androidx.core.os.UserManagerCompat
import kotlinx.coroutines.CancellationException
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.ui.inLanguage
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class DailyLifeApp : Application() {
    lateinit var container: AppContainer
        protected set

    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Tests replace the container (fixed clock) by overriding this. */
    protected open fun createContainer(): AppContainer = AppContainer(this)

    /** Tests turn this off so start-up does not race their own scheduling. */
    protected open val rescheduleOnStart: Boolean = true

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        Notifications.createChannels(this)
        // Before the first unlock after a restart (direct boot) settings cannot be read; the receivers use the copy.
        if (rescheduleOnStart && UserManagerCompat.isUserUnlocked(this)) {
            refreshOutside()
            watchForOutside()
        }
    }

    /**
     * Whatever changes in the app (a tick, a challenge started or finished, the city, the reminder minutes) shows outside
     * it at once. Quick changes in a row count as one.
     */
    @OptIn(FlowPreview::class)
    private fun watchForOutside() {
        appScope.launch {
            val today = LocalDate.now(container.clock)
            val ticks = container.logs.logs(today.minusDays(1), today.plusYears(5)).map { it.prayers to it.challenges }
            combine(container.settings.settings, ticks, container.challengeSession.state) { a, b, c -> Triple(a, b, c) }
                .distinctUntilChanged().drop(1).debounce(150)
                .collect { refreshOutside() }
        }
    }

    /** Re-plans every alarm and refreshes what the app shows outside itself, off the main thread. */
    fun refreshOutside() {
        appScope.launch { refreshOutsideNow() }
    }

    /** The same, finished when it returns. */
    suspend fun refreshOutsideNow() {
        try {
            container.wake.sync()
        } catch (e: Exception) {
            Log.e("DailyLifeApp", "Arming the alarm clock failed", e)
        }
        try {
            // Channel names follow the language too.
            val lang = container.settings.settings.first().lang
            container.wake.lang = lang
            Notifications.createChannels(inLanguage(lang))
            AlarmScheduler(this, container).rescheduleAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DailyLifeApp", "Refreshing alarms, the countdown and the widget failed", e)
        }
    }
}
