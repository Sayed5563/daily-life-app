package app.dailylife.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.dailylife.AppContainer
import app.dailylife.core.day.skyAt
import app.dailylife.core.prayer.PrayerSchedule
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Keeps [sky] at the light of the user's city, once a minute and only while the app is on screen. */
@Composable
internal fun FollowTheSky(container: AppContainer) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(container, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            container.settings.settings.collectLatest { s ->
                while (true) {
                    val now = ZonedDateTime.now(container.clock.withZone(s.place?.zone ?: container.clock.zone))
                    sky = withContext(Dispatchers.Default) { skyAt(now, s.place?.let { PrayerSchedule.day(now.toLocalDate(), it.coordinates, it.zone, s.nudges, s.highLat) }) }
                    delay(60_000)
                }
            }
        }
    }
}
