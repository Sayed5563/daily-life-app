package app.dailylife

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.lifecycleScope
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.MotionWatcher
import app.dailylife.ui.nav.AppNav
import app.dailylife.ui.nav.RouteRequest
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var request by mutableStateOf<RouteRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity (rotation) has already acted on its intent; only a fresh launch asks for a route.
        if (savedInstanceState == null) request = requestFrom(intent)
        // Start building the programme and Learn libraries off the main thread while the first screen draws.
        lifecycleScope.launch(Dispatchers.IO) {
            val container = (application as DailyLifeApp).container
            container.programmeLibrary
            container.learnLibrary
        }
        // Frame watching: on a slow phone the extra effects switch themselves off.
        MotionWatcher.attach(this)
        setContent {
            val language = LocalConfiguration.current.locales[0].language
            DailyLifeTheme(if (language == "ar") Lang.AR else Lang.EN) {
                AppNav(request)
            }
        }
    }

    override fun onStart() {
        super.onStart()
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
}
