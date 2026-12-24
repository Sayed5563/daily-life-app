package app.dailylife.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.lock.GameDoor
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Sand

/** Over a gaming app while no gaming time runs: why it is closed, and the one thing that opens it. */
@Composable
internal fun GameScreen(appLabel: String, door: GameDoor, left: Int, onPlay: () -> Unit, onList: () -> Unit, onDone: () -> Unit) {
    val (title, text) = when (door) {
        GameDoor.WAITS -> stringResource(R.string.gaming_locked) to stringResource(R.string.game_waits_text, appLabel)
        GameDoor.READY -> appLabel to pluralStringResource(R.plurals.gaming_left, left, left)
        GameDoor.TIME_UP -> stringResource(R.string.limit_up_title) to stringResource(R.string.game_up_text, appLabel)
        GameDoor.NONE_LEFT -> stringResource(R.string.gaming_none_left) to stringResource(R.string.game_none_text)
    }
    Column(
        Modifier.appearIn(0, rise = false).fillMaxSize().background(Night).systemBarsPadding().padding(horizontal = 24.dp, vertical = 40.dp)
            .testTag("game_${door.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Icon(FeatherMonitor, null, tint = Sand, modifier = Modifier.size(40.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = OnHero, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = NightText, textAlign = TextAlign.Center)
        }
        when (door) {
            GameDoor.WAITS -> Main(R.string.game_open_list, "game_list", onList)
            GameDoor.READY -> Main(R.string.gaming_play, "game_play", onPlay)
            GameDoor.TIME_UP, GameDoor.NONE_LEFT -> Main(R.string.game_done, "game_done", onDone)
        }
        if (door == GameDoor.WAITS || door == GameDoor.READY) {
            Text(
                stringResource(R.string.game_not_now), style = MaterialTheme.typography.labelLarge, color = NightText,
                modifier = Modifier.padding(top = 12.dp).tap(onDone, role = Role.Button, focusShape = CircleShape).clip(CircleShape)
                    .padding(horizontal = 20.dp, vertical = 14.dp).testTag("game_not_now"),
            )
        }
    }
}

@Composable
private fun Main(text: Int, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = CircleShape).fillMaxWidth().clip(CircleShape).background(Sand)
            .padding(vertical = 16.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(text), style = MaterialTheme.typography.titleMedium, color = Night) }
}
