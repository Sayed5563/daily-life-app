package app.dailylife.wake

import android.Manifest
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeLevel
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.core.wake.WakeVibration
import app.dailylife.me.duration
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.components.ChoiceChip
import app.dailylife.ui.components.Choices
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.PlusMinus
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.nav.FeatherPause
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.nav.FeatherScan
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The alarm's sound, and behind one button everything else about it: most alarms never need more. */
@Composable
internal fun WakeOptions(sounds: WakeSounds, e: WakeExtras, onChange: (WakeExtras) -> Unit) {
    WakeSoundOption(sounds, e, onChange)
    var more by rememberSaveable { mutableStateOf(e.copy(sound = null, volume = 100) != WakeExtras()) }
    if (more) WakeMoreOptions(sounds, e, onChange)
    else SecondaryPill(stringResource(R.string.wake_more_options), Area.PRAYER, { more = true }, Modifier.fillMaxWidth().testTag("wake_more_options"))
}

@Composable
internal fun WakeSoundOption(sounds: WakeSounds, e: WakeExtras, onChange: (WakeExtras) -> Unit) {
    WakeSection(R.string.wake_sound) {
        SoundPicker(sounds, "wake_sound", e.sound, R.string.wake_built_in, R.raw.wake_tone, e.volume) { onChange(e.copy(sound = it)) }
        VolumeRow(e.volume, "wake_volume") { onChange(e.copy(volume = it)) }
        Text(stringResource(R.string.wake_volume_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
    }
}

/** Everything but the sound. */
@Composable
internal fun WakeMoreOptions(sounds: WakeSounds, e: WakeExtras, onChange: (WakeExtras) -> Unit) {
    WakeSection(R.string.wake_task, R.string.wake_task_sub) { TaskPicker(e, onChange) }
    WakeSection(R.string.wake_fade, R.string.wake_fade_sub) {
        Choices(WakeExtras.Fades, e.fadeSeconds, "wake_fade", { s ->
            when {
                s == 0 -> stringResource(R.string.wake_off)
                s < 60 -> stringResource(R.string.wake_seconds, s)
                else -> duration(s / 60)
            }
        }) { onChange(e.copy(fadeSeconds = it)) }
    }
    WakeSection(R.string.wake_vibration) {
        Choices(WakeVibration.entries, e.vibration, "wake_vibration", {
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
        PlusMinus(
            if (e.preMinutes == 0) stringResource(R.string.wake_off) else duration(e.preMinutes), "wake_before", e.preMinutes > WakeExtras.PreRange.first,
            e.preMinutes < WakeExtras.PreRange.last, stringResource(R.string.gs_less, step), stringResource(R.string.gs_more, step),
        ) { onChange(e.copy(preMinutes = (e.preMinutes + it * step).coerceIn(WakeExtras.PreRange))) }
        if (e.preMinutes > 0) {
            SoundPicker(sounds, "wake_pre_sound", e.preSound, R.string.wake_built_in, R.raw.wake_gentle, e.preVolume) { onChange(e.copy(preSound = it)) }
            VolumeRow(e.preVolume, "wake_pre_volume") { onChange(e.copy(preVolume = it)) }
        }
    }
    WakeSection(R.string.wake_after, R.string.wake_after_sub) {
        Choices(listOf(false, true), e.after != null, "wake_after", { stringResource(if (it) R.string.wake_on else R.string.wake_off) }) {
            onChange(e.copy(after = if (it) e.after ?: WakeExtras.BUILT_IN else null))
        }
        val after = e.after
        if (after != null) {
            val volume = e.afterVolume ?: e.volume
            SoundPicker(sounds, "wake_after_sound", after.takeIf { it != WakeExtras.BUILT_IN }, R.string.wake_built_in, R.raw.wake_after, volume) {
                onChange(e.copy(after = it ?: WakeExtras.BUILT_IN))
            }
            VolumeRow(volume, "wake_after_volume") { onChange(e.copy(afterVolume = it)) }
            Check(stringResource(R.string.wake_after_must), stringResource(R.string.wake_after_must_sub), e.afterMust, "wake_after_must") { onChange(e.copy(afterMust = it)) }
        }
    }
    WakeSection(R.string.wake_limit, R.string.wake_limit_sub) {
        Choices(WakeExtras.RingMinutes, e.ringMinutes, "wake_limit", { duration(it) }) { onChange(e.copy(ringMinutes = it)) }
    }
}

@Composable
internal fun taskName(kind: WakeTaskKind): String = stringResource(
    when (kind) {
        WakeTaskKind.NONE -> R.string.wake_off
        WakeTaskKind.MATHS -> R.string.wake_task_maths
        WakeTaskKind.CODE -> R.string.wake_task_code
        WakeTaskKind.ORDER -> R.string.wake_task_order
        WakeTaskKind.QR -> R.string.wake_task_qr
    },
)

@Composable
private fun TaskPicker(e: WakeExtras, onChange: (WakeExtras) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(cameraAllowed(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    // Asked now, in the day: half asleep on the lock screen is too late.
    Choices(WakeTaskKind.entries.filter { it != WakeTaskKind.QR || e.task == it || shows(Feature.QR_TASK) }, e.task, "wake_task", { taskName(it) }) {
        onChange(e.copy(task = it))
        if (it == WakeTaskKind.QR && !allowed) runCatching { ask.launch(Manifest.permission.CAMERA) }
    }
    if (e.task == WakeTaskKind.NONE) return
    if (e.task == WakeTaskKind.QR) QrSetup(e, allowed, { runCatching { ask.launch(Manifest.permission.CAMERA) } }, onChange)
    Choices(WakeLevel.entries, e.level, "wake_level", {
        stringResource(
            when (it) {
                WakeLevel.EASY -> R.string.wake_easy
                WakeLevel.MEDIUM -> R.string.wake_medium
                WakeLevel.HARD -> R.string.wake_hard
            },
        )
    }) { onChange(e.copy(level = it)) }
    PlusMinus(
        stringResource(R.string.wake_rounds, e.rounds), "wake_rounds", e.rounds > WakeExtras.RoundRange.first, e.rounds < WakeExtras.RoundRange.last,
    ) { onChange(e.copy(rounds = (e.rounds + it).coerceIn(WakeExtras.RoundRange))) }
}

/** Which code stops the alarm: any at all, or one that is scanned or typed here. */
@Composable
private fun QrSetup(e: WakeExtras, allowed: Boolean, onAllow: () -> Unit, onChange: (WakeExtras) -> Unit) {
    var scanning by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.wake_qr_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
    if (!allowed) {
        Notice(FeatherScan, stringResource(R.string.wake_qr_denied), "wake_qr_denied")
        SecondaryPill(stringResource(R.string.wake_qr_allow), Area.PRAYER, onAllow, Modifier.fillMaxWidth().testTag("wake_qr_allow"))
    }
    Text(
        e.qr?.let { stringResource(R.string.wake_qr_one, it) } ?: stringResource(R.string.wake_qr_any), style = MaterialTheme.typography.titleMedium, color = Ink,
        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("wake_qr_code"),
    )
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allowed) SecondaryPill(stringResource(R.string.wake_qr_scan), Area.PRAYER, { scanning = true }, Modifier.testTag("wake_qr_scan"), icon = FeatherScan)
        SecondaryPill(stringResource(R.string.wake_qr_type), Area.PRAYER, { typing = !typing }, Modifier.testTag("wake_qr_type"))
        if (e.qr != null) SecondaryPill(stringResource(R.string.wake_qr_use_any), Area.SLATE, { typing = false; onChange(e.copy(qr = null)) }, Modifier.testTag("wake_qr_use_any"))
    }
    if (typing) TextInput(e.qr.orEmpty(), { onChange(e.copy(qr = it.take(WakeExtras.MAX_QR).ifBlank { null })) }, stringResource(R.string.wake_qr_hint), "wake_qr_text") { typing = false }
    Text(stringResource(R.string.wake_qr_safe), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
    if (scanning) Dialog({ scanning = false }) {
        var failed by remember { mutableStateOf(false) }
        Column(Modifier.clip(RowShapeA).background(Surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(if (failed) R.string.wake_qr_no_camera else R.string.wake_qr_scan), style = MaterialTheme.typography.titleMedium, color = Ink)
            if (!failed) QrCamera(Modifier.fillMaxWidth(), onCode = { onChange(e.copy(qr = it.take(WakeExtras.MAX_QR))); scanning = false }, onFail = { failed = true })
            SecondaryPill(stringResource(R.string.wake_cancel), Area.SLATE, { scanning = false }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun VolumeRow(volume: Int, tag: String, onChange: (Int) -> Unit) = PlusMinus(
    stringResource(R.string.wake_volume_at, volume), tag, volume > WakeExtras.VolumeRange.first, volume < WakeExtras.VolumeRange.last,
) { onChange((volume + it * WakeExtras.STEP).coerceIn(WakeExtras.VolumeRange)) }

@Composable
private fun Check(title: String, sub: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        AppSwitch(on, onChange, Modifier.semantics { contentDescription = title }.testTag(tag))
    }
}

/** The name of a chosen sound; one that is gone is the built-in one, as that is what will play. */
@Composable
internal fun soundName(sounds: WakeSounds, id: String?, builtIn: Int): String =
    WakeTone.of(id)?.let { stringResource(it.label) } ?: id?.let(sounds::name)?.takeIf { sounds.file(id) != null } ?: stringResource(builtIn)

/** The chosen sound; opened, every sound in the app and the user's own, each played as it is chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundPicker(sounds: WakeSounds, tag: String, id: String?, builtInName: Int, builtIn: Int, volume: Int, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<WakeSound?>(null) }
    val hush = { playing?.stop(); playing = null }
    val play = { sound: String? ->
        hush()
        val part = WakePart(sounds.file(sound), WakeTone.of(sound)?.raw ?: builtIn, volume, vibration = WakeVibration.OFF, alarm = false, onEnd = { hush() })
        playing = WakeSound(context, part).also { it.start() }
    }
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
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) hush() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); hush() }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            soundName(sounds, id, builtInName), style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("${tag}_name"),
        )
        RoundButton(
            if (playing != null) FeatherPause else FeatherPlay, stringResource(if (playing != null) R.string.adhan_stop else R.string.adhan_listen), "${tag}_listen", fill = Inset,
        ) { if (playing != null) hush() else play(id) }
        SecondaryPill(stringResource(if (open) R.string.wake_close else R.string.wake_change_sound), Area.PRAYER, { hush(); open = !open }, Modifier.testTag("${tag}_open"))
    }
    if (failed) Text(stringResource(R.string.wake_sound_failed), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("${tag}_failed"))
    if (!open) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoiceChip(stringResource(builtInName), id == null, "${tag}_built_in") { onPick(null); play(null) }
        WakeTone.entries.forEach { t -> ChoiceChip(stringResource(t.label), id == t.id, "${tag}_${t.name}") { onPick(t.id); play(t.id) } }
        val own = remember(id) { sounds.all() }
        own.forEach { (key, name) -> ChoiceChip(name.take(24), id == key, "${tag}_$key") { onPick(key); play(key) } }
    }
    SecondaryPill(
        stringResource(R.string.wake_pick), Area.PRAYER, { hush(); runCatching { pick.launch(arrayOf("audio/*")) } },
        Modifier.fillMaxWidth().testTag("${tag}_pick"), enabled = !loading,
    )
}
