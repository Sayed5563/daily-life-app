package app.dailylife.wake

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.me.duration
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.Choices
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.components.Wheel
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.thin
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private val PRESETS = listOf(1, 5, 10, 15, 30, 60)

/** The quick timer: one at a time, and it rings like an alarm, whatever the rules say. */
@Composable
internal fun TimerTab(wake: WakeAlarms) {
    val alarms by wake.alarms.collectAsState()
    val running = alarms.firstOrNull { it.timer }
    if (running?.at != null) Running(wake, running) else Choose(wake)
}

@Composable
private fun Choose(wake: WakeAlarms) {
    var hours by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(10) }
    val name = stringResource(R.string.timer_title)
    val total = hours * 60 + minutes
    AppCard(Modifier.fillMaxWidth().appearIn(0)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Wheel(
                0..23, 0..59, hours, minutes, "timer_wheel", firstLabel = stringResource(R.string.wheel_hours), secondLabel = stringResource(R.string.wheel_minutes),
            ) { h, m -> hours = h; minutes = m }
            Choices(PRESETS, total, "timer_preset", { duration(it) }) { hours = it / 60; minutes = it % 60 }
            PrimaryPill(
                stringResource(R.string.timer_start), { wake.startTimer(Duration.ofMinutes(total.toLong()), name) },
                Modifier.fillMaxWidth().testTag("timer_start"), icon = FeatherPlay, haptic = true, enabled = total > 0,
            )
        }
    }
    Text(stringResource(R.string.timer_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun Running(wake: WakeAlarms, timer: WakeAlarm) {
    val at: Instant = timer.at ?: return
    val now = rememberNow(wake, 500)
    val snoozed = timer.snoozedUntil
    val left = Duration.between(now, snoozed ?: at).coerceAtLeast(Duration.ZERO)
    // [doneUntil] is when it was started.
    val whole = remember(at, timer.doneUntil) { Duration.between(timer.doneUntil, at).toMillis().coerceAtLeast(1) }
    val part = (left.toMillis().toFloat() / whole).coerceIn(0f, 1f)
    AppCard(Modifier.fillMaxWidth().testTag("timer_running")) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                val track = ProgressTrack
                val arc = Accent
                Canvas(Modifier.fillMaxSize()) {
                    val w = 10.dp.toPx()
                    val box = Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
                    drawArc(arc, -90f, 360f * part, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(clock(left), style = MaterialTheme.typography.thin(if (left >= Duration.ofHours(1)) 50 else 62), color = Ink, modifier = Modifier.testTag("timer_left"))
                    Text(
                        stringResource(R.string.timer_at, (snoozed ?: at).atZone(ZoneId.systemDefault()).toLocalTime().format(WakeTime)),
                        style = MaterialTheme.typography.bodyLarge, color = InkSecondary, textAlign = TextAlign.Center,
                    )
                }
            }
            SecondaryPill(stringResource(R.string.timer_cancel), Area.GAMING, wake::cancelTimer, Modifier.fillMaxWidth().testTag("timer_cancel"))
        }
    }
}

/** 1:05:09 or 5:09. */
internal fun clock(d: Duration): String {
    val s = (d.toMillis() + 999) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}
