package app.dailylife.wake

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeLevel
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.core.wake.WakeVibration
import app.dailylife.me.duration
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkFill
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The alarm's sound, and behind one button everything else about it: most alarms never need more. */
@Composable
internal fun WakeOptions(sounds: WakeSounds, e: WakeExtras, onChange: (WakeExtras) -> Unit) {
    WakeSection(R.string.wake_sound) {
        SoundCard(sounds, "wake_sound", e.sound, R.raw.wake_tone, e.volume) { onChange(e.copy(sound = it)) }
    }
    var more by rememberSaveable { mutableStateOf(e.copy(sound = null) != WakeExtras()) }
    if (!more) {
        SecondaryPill(stringResource(R.string.wake_more_options), Area.PRAYER, { more = true }, Modifier.fillMaxWidth().testTag("wake_more_options"))
        return
    }
    WakeSection(R.string.wake_volume, R.string.wake_volume_sub) {
        Stepper(
            stringResource(R.string.wake_percent, e.volume), "−", "+", "wake_volume", e.volume > WakeExtras.VolumeRange.first, e.volume < WakeExtras.VolumeRange.last,
        ) { onChange(e.copy(volume = e.volume + it * WakeExtras.STEP)) }
    }
    WakeSection(R.string.wake_fade, R.string.wake_fade_sub) {
        Chips(WakeExtras.Fades, e.fadeSeconds, "wake_fade", { s ->
            when {
                s == 0 -> stringResource(R.string.wake_off)
                s < 60 -> stringResource(R.string.wake_seconds, s)
                else -> duration(s / 60)
            }
        }) { onChange(e.copy(fadeSeconds = it)) }
    }
    WakeSection(R.string.wake_vibration) {
        Chips(WakeVibration.entries, e.vibration, "wake_vibration", {
            stringResource(
                when (it) {
                    WakeVibration.OFF -> R.string.wake_off
                    WakeVibration.SHORT -> R.string.wake_vibration_short
                    WakeVibration.NORMAL -> R.string.wake_vib_normal
                    WakeVibration.STRONG -> R.string.wake_vib_strong
                },
            )
        }) { onChange(e.copy(vibration = it)) }
    }
    WakeSection(R.string.wake_before, R.string.wake_before_sub) {
        val step = WakeExtras.PRE_STEP
        Stepper(
            if (e.preMinutes == 0) stringResource(R.string.wake_off) else duration(e.preMinutes), stringResource(R.string.gs_less, step),
            stringResource(R.string.gs_more, step), "wake_before", e.preMinutes > WakeExtras.PreRange.first, e.preMinutes < WakeExtras.PreRange.last,
        ) { onChange(e.copy(preMinutes = e.preMinutes + it * step)) }
    }
    WakeSection(R.string.wake_after, R.string.wake_after_sub) {
        Chips(listOf(false, true), e.after != null, "wake_after", { stringResource(if (it) R.string.wake_on else R.string.wake_off) }) {
            onChange(e.copy(after = if (it) e.after ?: WakeExtras.BUILT_IN else null))
        }
        val after = e.after
        if (after != null) {
            SoundCard(sounds, "wake_after", after.takeIf { it != WakeExtras.BUILT_IN }, R.raw.wake_after, e.volume) {
                onChange(e.copy(after = it ?: WakeExtras.BUILT_IN))
            }
        }
    }
    WakeSection(R.string.wake_task, R.string.wake_task_sub) {
        Chips(WakeTaskKind.entries, e.task, "wake_task", {
            stringResource(
                when (it) {
                    WakeTaskKind.QR -> R.string.wake_task_qr
                    WakeTaskKind.NONE -> R.string.wake_off
                    WakeTaskKind.MATHS -> R.string.wake_task_maths
                    WakeTaskKind.CODE -> R.string.wake_task_code
                    WakeTaskKind.ORDER -> R.string.wake_task_order
                },
            )
        }) { onChange(e.copy(task = it)) }
        if (e.task != WakeTaskKind.NONE) {
            Chips(WakeLevel.entries, e.level, "wake_level", {
                stringResource(
                    when (it) {
                        WakeLevel.EASY -> R.string.wake_easy
                        WakeLevel.MEDIUM -> R.string.wake_medium
                        WakeLevel.HARD -> R.string.wake_hard
                    },
                )
            }) { onChange(e.copy(level = it)) }
            Stepper(
                stringResource(R.string.wake_rounds, e.rounds), "−", "+", "wake_rounds",
                e.rounds > WakeExtras.RoundRange.first, e.rounds < WakeExtras.RoundRange.last,
            ) { onChange(e.copy(rounds = e.rounds + it)) }
        }
    }
}

/** The chosen sound by name, with buttons to hear it, pick another from the phone, and go back to the built-in one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundCard(sounds: WakeSounds, tag: String, id: String?, builtIn: Int, volume: Int, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<WakeSound?>(null) }
    val hush = { playing?.stop(); playing = null }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            loading = true
            val added = withContext(Dispatchers.IO) { runCatching { sounds.add(uri) }.getOrNull() }
            loading = false
            failed = added == null
            if (added != null) onPick(added)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, id) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) hush() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); hush() }
    }
    Column(Modifier.fillMaxWidth().clip(RowShapeA).background(Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val name = id?.let(sounds::name)?.takeIf { sounds.file(id) != null }
        Text(name ?: stringResource(R.string.wake_built_in), style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, modifier = Modifier.testTag("${tag}_name"))
        if (failed) Text(stringResource(R.string.wake_sound_failed), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("${tag}_failed"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryPill(stringResource(if (playing != null) R.string.adhan_stop else R.string.adhan_listen), {
                if (playing != null) hush() else {
                    val part = WakePart(sounds.file(id), builtIn, volume, vibration = WakeVibration.OFF, alarm = false, onEnd = { hush() })
                    playing = WakeSound(context, part).also { it.start() }
                }
            }, Modifier.testTag("${tag}_listen"))
            SecondaryPill(
                stringResource(R.string.wake_pick), Area.PRAYER, { hush(); runCatching { pick.launch(arrayOf("audio/*")) } },
                Modifier.testTag("${tag}_pick"), enabled = !loading,
            )
            if (id != null) SecondaryPill(stringResource(R.string.wake_use_built_in), Area.PRAYER, { onPick(null) }, Modifier.testTag("${tag}_built_in"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(all: List<T>, chosen: T, tag: String, label: @Composable (T) -> String, onChoose: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { item ->
            val on = item == chosen
            Text(
                label(item), style = MaterialTheme.typography.labelLarge, color = if (on) OnHero else InkSecondary,
                modifier = Modifier.tap({ onChoose(item) }, role = Role.RadioButton, focusShape = CircleShape).clip(CircleShape)
                    .background(if (on) InkFill else Surface).semantics { selected = on }.testTag("${tag}_$item").padding(horizontal = 18.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun Stepper(value: String, less: String, more: String, tag: String, canLess: Boolean, canMore: Boolean, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryPill(less, Area.PRAYER, { onStep(-1) }, Modifier.testTag("${tag}_less"), enabled = canLess)
        Text(value, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).testTag("${tag}_value"))
        SecondaryPill(more, Area.PRAYER, { onStep(1) }, Modifier.testTag("${tag}_more"), enabled = canMore)
    }
}
