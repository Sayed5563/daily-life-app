package app.dailylife

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import app.dailylife.widget.SmallWidgets
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.os.UserManagerCompat
import kotlinx.coroutines.CancellationException
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.ui.inLanguage
import app.dailylife.wake.WakeBoot
import app.dailylife.wake.WakeLog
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
        if (rescheduleOnStart) logCrashes()
        WakeBoot.appStarted(this)
        container = createContainer()
        Notifications.createChannels(this)
        // Before the first unlock after a restart (direct boot) settings cannot be read; the receivers use the copy.
        if (!rescheduleOnStart) return
        if (UserManagerCompat.isUserUnlocked(this)) startOutside() else waitForUnlock()
    }

    private fun startOutside() {
        refreshOutside()
        watchForOutside()
        // On its own, after the alarms are armed: the widget only follows them.
        appScope.launch {
            combine(container.wake.alarms, container.wake.settings.rules) { a, r -> a to r }.drop(1).collectLatest {
                delay(300)
                SmallWidgets.refresh(this@DailyLifeApp, container)
            }
        }
    }

    /** Started before the first unlock: the rest of the start follows at the unlock, whether or not the phone announces it. */
    private fun waitForUnlock() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                WakeLog.add(this@DailyLifeApp, "First unlock")
                unregisterReceiver(this)
                startOutside()
            }
        }
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** A crash goes into the alarm log first; then it is handled as always. */
    private fun logCrashes() {
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            WakeLog.add(this, "The app crashed at ${e.stackTrace.firstOrNull()}", e)
            usual?.uncaughtException(thread, e)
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
            WakeLog.add(this, "Setting the alarms failed", e)
        }
        try {
            // Channel names follow the language too.
            val lang = container.settings.settings.first().lang
            container.wake.lang = lang
            Notifications.createChannels(inLanguage(lang))
            SmallWidgets.refresh(this, container)
            AlarmScheduler(this, container).rescheduleAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DailyLifeApp", "Refreshing alarms, the countdown and the widget failed", e)
        }
    }
}
