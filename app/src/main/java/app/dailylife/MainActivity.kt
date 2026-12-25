package app.dailylife

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import app.dailylife.wake.WakeActivity
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.setup.fillCityNames
import app.dailylife.run.RunService
import app.dailylife.save.isDark
import app.dailylife.ui.AppLanguage
import app.dailylife.ui.LanguageCrossfade
import app.dailylife.ui.LanguageHost
import app.dailylife.ui.lang
import app.dailylife.ui.motion.MotionWatcher
import app.dailylife.ui.motion.Smooth
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.nav.RouteRequest
import app.dailylife.ui.setAppLanguage
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private var request by mutableStateOf<RouteRequest?>(null)
    private var language: AppLanguage? = null

    @get:androidx.annotation.VisibleForTesting
    internal val requestForTest: RouteRequest? get() = request

    /** How the bars are in light colours. */
    private var lightBars: Pair<Boolean, Boolean>? = null

    @get:androidx.annotation.VisibleForTesting
    internal val languageForTest: AppLanguage? get() = language

    /** The language the phone was last told, or last told us. */
    private var synced: Lang? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity (rotation) has already acted on its intent; only a fresh launch asks for a route.
        // Opened from the list of recent apps, the phone sends the old request again: what it asked for was done then.
        val again = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !again) request = requestFrom(intent)
        // Start building the programme and Learn libraries off the main thread while the first screen draws.
        lifecycleScope.launch(Dispatchers.IO) {
            val container = (application as DailyLifeApp).container
            container.programmeLibrary
            container.learnLibrary
        }
        // Frame watching: on a slow phone the extra effects switch themselves off.
        MotionWatcher.attach(this)
        Smooth.open(this)
        val saved = savedInstanceState?.getString(KEY_LANG)?.let { runCatching { Lang.valueOf(it) }.getOrNull() }
        val language = AppLanguage(saved ?: resources.configuration.lang)
        this.language = language
        synced = resources.configuration.lang
        setContent {
            // Changed in the phone's own settings while the app is open: follow it. Our own change arriving back is not news.
            val outside = LocalConfiguration.current.lang
            LaunchedEffect(outside) { if (outside != synced) { synced = outside; language.follow(outside) } }
            LaunchedEffect(language.shown) {
                if (language.shown == synced) return@LaunchedEffect
                // Quick taps back and forth settle first; the phone is told once.
                delay(SYNC_AFTER_MS)
                syncLanguage()
            }
            LanguageHost(language) {
                val dark = isDark()
                LaunchedEffect(dark) { barsAndWindow(dark) }
                DailyLifeTheme(language.shown, dark) {
                    LanguageCrossfade(language) { AppNav(request) }
                }
            }
        }
        val container = (application as DailyLifeApp).container
        lifecycleScope.launch {
            container.settings.settings.map { it.place?.copy(names = emptyMap()) }.distinctUntilChanged().collect {
                try {
                    withContext(Dispatchers.IO) { fillCityNames(container.settings, container.locationFinder) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("MainActivity", "City names not found", e)
                }
            }
        }
    }

    /** Tells the phone which language the app uses, and re-writes the texts prepared in advance (reminders). */
    private fun syncLanguage() {
        val lang = language?.shown ?: return
        if (lang == synced) return
        synced = lang
        setAppLanguage(lang)
        (application as DailyLifeApp).refreshOutside()
    }

    override fun onResume() {
        super.onResume()
        // Opened while an alarm rings (its notification swiped away or not allowed): the way to stop it comes first.
        if ((application as DailyLifeApp).container.wake.isRinging) startActivity(Intent(this, WakeActivity::class.java))
    }

    /** The phone's own clock and icons over the page, and what shows behind it for a moment while a page opens. */
    private fun barsAndWindow(dark: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (lightBars == null) lightBars = bars.isAppearanceLightStatusBars to bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = !dark && lightBars!!.first
        bars.isAppearanceLightNavigationBars = !dark && lightBars!!.second
        window.setBackgroundDrawable(ColorDrawable(Canvas.toArgb()))
    }

    override fun onStop() {
        syncLanguage()
        Smooth.keep(this)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        language?.let { outState.putString(KEY_LANG, it.chosen.name) }
    }

    override fun onStart() {
        super.onStart()
        // A run that Android ended, or that lost the position after a restart in the background, goes on from here.
        if ((application as DailyLifeApp).container.live.state.value?.let { !it.ended && !it.run.paused } == true) RunService.ensure(this)
        // App to front: refresh the programme and Learn libraries if the last check is over a day old (silent on any failure).
        // The first access builds the library (reads and parses its files), so it happens off the main thread.
        lifecycleScope.launch(Dispatchers.IO) {
            val container = (application as DailyLifeApp).container
            container.programmeLibrary.refreshIfDue()
            container.learnLibrary.refreshIfDue()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestFrom(intent)?.let { request = it }
    }

    private fun requestFrom(intent: Intent): RouteRequest? =
        intent.getStringExtra(Notifications.EXTRA_ROUTE)?.let { RouteRequest(it) }

    private companion object {
        const val KEY_LANG = "lang"
        const val SYNC_AFTER_MS = 600L
    }
}
