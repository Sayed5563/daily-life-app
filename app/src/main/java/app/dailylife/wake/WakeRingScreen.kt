package app.dailylife.wake

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.me.duration
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val WakeTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** The time, the alarm's name, and two large buttons far apart: this is used half asleep. */
@Composable
fun WakeRingScreen(
    time: LocalTime, alarms: List<WakeAlarm>, onSnooze: () -> Unit, onStop: () -> Unit,
    /** Stop was pressed already, on the notification: the wake-up task is what is left. */
    toTask: Boolean = false,
) {
    val task = WakeExtras.hardest(alarms.map { it.extras })
    var solving by rememberSaveable(toTask) { mutableStateOf(toTask) }
    if (solving && task != null) {
        Column(
            Modifier.fillMaxSize().background(Night).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp).testTag("wake_ring"),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Bottom),
        ) {
            Text(
                time.format(WakeTime), color = OnHero, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold),
            )
            WakeTaskPanel(task, onSolved = onStop, onBack = { solving = false })
        }
        return
    }
    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding().padding(24.dp).testTag("wake_ring")) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                time.format(WakeTime), color = OnHero,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 84.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold),
            )
            val names = alarms.map { it.name }.filter { it.isNotBlank() }.distinct()
            Text(
                if (names.isEmpty()) stringResource(R.string.wake_ringing) else names.joinToString(stringResource(R.string.list_separator)),
                style = MaterialTheme.typography.headlineSmall, color = OnHeroMuted, textAlign = TextAlign.Center,
            )
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            val minutes = alarms.maxOfOrNull { it.snoozeMinutes } ?: WakeAlarm.SNOOZE_DEFAULT
            val left = alarms.mapNotNull { it.snoozesLeft }.minOrNull()
            if (left != 0) {
                val text = if (left == null) stringResource(R.string.wake_snooze_for, duration(minutes)) else stringResource(R.string.wake_snooze_left, duration(minutes), left)
                BigButton(text, OnHeroSoft, OnHero, "wake_snooze", onSnooze)
            }
            BigButton(stringResource(R.string.wake_stop), OnHero, Night, "wake_stop") { if (task == null) onStop() else solving = true }
        }
    }
}

/** After Stop: the phone goes back to what it was doing, or on to the Today page. */
@Composable
fun WakeDoneScreen(time: LocalTime, soundPlaying: Boolean, onHush: () -> Unit, onToday: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding().padding(24.dp).testTag("wake_done")) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                time.format(WakeTime), color = OnHero,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 84.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                stringResource(if (time.hour in 3..11) R.string.wake_morning else R.string.wake_stopped),
                style = MaterialTheme.typography.headlineSmall, color = OnHeroMuted, textAlign = TextAlign.Center,
            )
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (soundPlaying) BigButton(stringResource(R.string.wake_hush), OnHeroSoft, OnHero, "wake_hush", onHush)
            BigButton(stringResource(R.string.wake_open_today), OnHero, Night, "wake_open_today", onToday)
            BigButton(stringResource(R.string.wake_close), OnHeroSoft, OnHero, "wake_close", onClose)
        }
    }
}

@Composable
private fun BigButton(text: String, fill: Color, content: Color, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = shape).fillMaxWidth().clip(shape).background(fill)
            .heightIn(min = 88.dp).padding(16.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = content, textAlign = TextAlign.Center) }
}
