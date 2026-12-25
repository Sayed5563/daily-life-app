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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.me.duration
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.Wall
import java.time.Duration
import java.time.LocalTime

/** How the QR task works for one ringing: how long it has been open, and whether it may be used at all. */
internal class QrTask(val on: Boolean = true, val openFor: () -> Duration = { Duration.ZERO })

/** The time, the alarm's name, and two large buttons far apart: this is used half asleep. */
@Composable
internal fun WakeRingScreen(
    time: LocalTime, alarms: List<WakeAlarm>, onSnooze: () -> Unit, onStop: () -> Unit,
    /** Stop was pressed already, on the notification: the wake-up task is what is left. */
    toTask: Boolean = false,
    look: WakeLook = WakeLook(), photo: android.graphics.Bitmap? = null, qr: QrTask = QrTask(), onWrong: () -> Unit = {},
) {
    val task = WakeExtras.hardest(alarms.map { it.extras })?.let { if (it.task == WakeTaskKind.QR && !qr.on) it.copy(task = WakeTaskKind.MATHS) else it }
    var solving by rememberSaveable(toTask) { mutableStateOf(toTask) }
    // The camera did not work, or the minute was over: a sum it is.
    var other by rememberSaveable { mutableStateOf(false) }
    WakeBackdrop(look, photo, Modifier.fillMaxSize(), rises = true) {
        if (solving && task != null) {
            Column(
                Modifier.fillMaxSize().background(Wall.Shade).systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp).testTag("wake_ring"),
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WakeFace(time, look.copy(clock = if (look.face == WakeClock.ROUND) WakeClock.THIN.name else look.clock), 56.dp)
                if (task.task == WakeTaskKind.QR && !other) {
                    QrPanel(task.qr, qr.openFor, onSolved = onStop, onOther = { other = true }, onBack = { solving = false }, onWrong = onWrong)
                } else {
                    val now = if (task.task == WakeTaskKind.QR) task.copy(task = WakeTaskKind.MATHS) else task
                    WakeTaskPanel(now, onSolved = onStop, onBack = { solving = false }, accent = look.tint.color(), onWrong = onWrong)
                }
            }
            return@WakeBackdrop
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp).testTag("wake_ring")) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(greeting(time), style = MaterialTheme.typography.titleLarge, color = OnHero, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 28.dp))
                WakeFace(time, look)
                val names = alarms.map { it.name }.filter { it.isNotBlank() }.distinct()
                Text(
                    if (names.isEmpty()) stringResource(R.string.wake_ringing) else names.joinToString(stringResource(R.string.list_separator)),
                    style = MaterialTheme.typography.headlineSmall, color = OnHero, textAlign = TextAlign.Center,
                )
            }
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                val minutes = alarms.maxOfOrNull { it.snoozeMinutes } ?: WakeAlarm.SNOOZE_DEFAULT
                val left = alarms.mapNotNull { it.snoozesLeft }.minOrNull()
                if (left != 0) BigButton(
                    stringResource(R.string.wake_snooze_for, duration(minutes)), left?.let { pluralStringResource(R.plurals.wake_left, it, it) },
                    OnHeroSoft, OnHero, 72.dp, "wake_snooze", onSnooze,
                )
                BigButton(stringResource(R.string.wake_stop), task?.let { firstText(it) }, OnHero, Wall.OnStop, 96.dp, "wake_stop") { if (task == null) onStop() else solving = true }
            }
        }
    }
}

@Composable
private fun greeting(time: LocalTime): String = stringResource(
    when (time.hour) {
        in 3..11 -> R.string.wake_morning
        in 12..17 -> R.string.wake_afternoon
        else -> R.string.wake_evening
    },
)

@Composable
private fun firstText(e: WakeExtras): String = stringResource(
    when (e.task) {
        WakeTaskKind.MATHS -> R.string.wake_first_maths
        WakeTaskKind.CODE -> R.string.wake_first_code
        WakeTaskKind.ORDER -> R.string.wake_first_order
        else -> R.string.wake_first_qr
    },
)

/** After Stop: the phone goes back to what it was doing, or on to the Today page. [must]: the sound plays to its end. */
@Composable
internal fun WakeDoneScreen(
    time: LocalTime, soundPlaying: Boolean, onHush: () -> Unit, onToday: () -> Unit, onClose: () -> Unit,
    look: WakeLook = WakeLook(), photo: android.graphics.Bitmap? = null, must: Boolean = false,
) {
    WakeBackdrop(look, photo, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp).testTag("wake_done")) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WakeFace(time, look)
                Text(
                    stringResource(if (time.hour in 3..11) R.string.wake_morning else R.string.wake_stopped),
                    style = MaterialTheme.typography.headlineSmall, color = OnHero, textAlign = TextAlign.Center,
                )
                if (soundPlaying && must) Text(stringResource(R.string.wake_must_playing), style = MaterialTheme.typography.bodyLarge, color = OnHeroMuted, textAlign = TextAlign.Center, modifier = Modifier.testTag("wake_must"))
            }
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (soundPlaying && !must) BigButton(stringResource(R.string.wake_hush), null, OnHeroSoft, OnHero, 72.dp, "wake_hush", onHush)
                BigButton(stringResource(R.string.wake_open_today), null, OnHero, Wall.OnStop, 80.dp, "wake_open_today", onToday)
                BigButton(stringResource(R.string.wake_close), null, OnHeroSoft, OnHero, 64.dp, "wake_close", onClose)
            }
        }
    }
}

@Composable
private fun BigButton(text: String, sub: String?, fill: Color, content: Color, height: Dp, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = shape).fillMaxWidth().clip(shape).background(fill).heightIn(min = height).padding(14.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = content, textAlign = TextAlign.Center)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        }
    }
}
