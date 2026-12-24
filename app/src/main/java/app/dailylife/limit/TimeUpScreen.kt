package app.dailylife.limit

import app.dailylife.ui.motion.appearIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.prayer.NextPrayer
import app.dailylife.today.slotName
import app.dailylife.ui.nav.FeatherHourglass
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextPrimary

private val SandBg = Color(0xFFF3EDE1)
private val Gold = Color(0xFF8A6D3B)
private val BodyBrown = Color(0xFF5F5440)

/** Full-screen "Time's up" (Subframe page 3c): block name, minutes played, Stop, and one 15-minute extension. */
@Composable
fun TimeUpScreen(
    blockName: String,
    minutesPlayed: Int,
    session: TimeLimitSession,
    nextPrayer: NextPrayer?,
    now: java.time.ZonedDateTime,
    onStop: () -> Unit,
    onExtend: () -> Unit,
    /** The timer of a thing: it is done, so there is praise and nothing to extend. */
    isThing: Boolean = false,
) {
    Column(Modifier.appearIn(0, rise = false).fillMaxSize().background(SandBg).systemBarsPadding().testTag("time_up")) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Surface), contentAlignment = Alignment.Center) {
                Icon(FeatherHourglass, null, tint = Gold, modifier = Modifier.size(44.dp))
            }
            Text(
                stringResource(if (isThing) R.string.thing_up_title else R.string.limit_up_title), style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary, textAlign = TextAlign.Center,
            )
            Text(blockName, style = MaterialTheme.typography.titleMedium, color = Gold, textAlign = TextAlign.Center)
            Text(
                if (isThing) stringResource(R.string.thing_up_ticked) else pluralStringResource(R.plurals.limit_up_played, minutesPlayed, minutesPlayed), style = MaterialTheme.typography.bodyLarge,
                color = BodyBrown, textAlign = TextAlign.Center,
            )
            nextPrayer?.let {
                val minutes = java.time.Duration.between(now, it.at).toMinutes().toInt().coerceAtLeast(0)
                Row(
                    Modifier.clip(CircleShape).background(Surface).padding(horizontal = 16.dp, vertical = 8.dp).testTag("limit_next_prayer"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(FeatherMoon, null, tint = Slate, modifier = Modifier.size(16.dp))
                    Text(
                        pluralStringResource(R.plurals.limit_next_prayer, minutes, slotName(it.slot), minutes),
                        style = MaterialTheme.typography.labelLarge, color = Slate,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.tap(onStop, haptic = true, focusShape = CircleShape).fillMaxWidth().clip(CircleShape).background(Slate)
                    .padding(vertical = 16.dp).testTag("limit_stop"),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(if (isThing) R.string.game_done else R.string.limit_stop), style = MaterialTheme.typography.titleMedium, color = Surface)
            }
            if (!session.extended && !isThing) {
                Text(
                    pluralStringResource(R.plurals.limit_extend, TimeLimitSession.EXTENSION_MINUTES, TimeLimitSession.EXTENSION_MINUTES),
                    style = MaterialTheme.typography.titleSmall, color = Gold,
                    modifier = Modifier.tap(onExtend, haptic = true, focusShape = CircleShape).clip(CircleShape).padding(12.dp).testTag("limit_extend"),
                )
            }
        }
    }
}
