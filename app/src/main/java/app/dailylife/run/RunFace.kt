package app.dailylife.run

import app.dailylife.ui.theme.design
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.dailylife.R
import app.dailylife.core.run.GpsState
import app.dailylife.core.run.LiveRun
import app.dailylife.save.isDark
import app.dailylife.save.lookPrefs
import app.dailylife.ui.motion.rememberHaptic
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherLock
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherPause
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.nav.FeatherSun
import app.dailylife.ui.nav.FeatherVolume
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Track
import app.dailylife.ui.theme.thin
import java.util.Locale

private const val LIGHT = "run_light"

/** How long the finger has to stay, all in all, and how long a wet finger may lose the glass in between. */
private const val HOLD_MS = 800L
private const val SLIP_MS = 500L

/**
 * The run that is going on, for a glance while moving: the distance as large as the screen allows, black on white in the sun or
 * white on black, and buttons that cannot be missed. [onResume] also wakes the service.
 */
@Composable
internal fun RunFace(vm: RunViewModel, run: LiveRun, choices: RunChoices, onResume: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val dark = isDark()
    var light by rememberSaveable { mutableStateOf(context.lookPrefs.run { if (contains(LIGHT)) getBoolean(LIGHT, false) else !dark }) }
    var locked by rememberSaveable { mutableStateOf(false) }
    var ending by rememberSaveable { mutableStateOf(false) }
    val t = Track.of(light, design.paint)
    FaceWindow(light)
    // Locked, a hand on the edge must not leave the page. The home gesture still works, and so does the hold below.
    BackHandler(locked) { }
    val scroll = rememberScrollState()
    LaunchedEffect(locked) { if (locked) scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().background(t.ground).statusBarsPadding().navigationBarsPadding().testTag("run_live")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!locked) FaceIcon(FeatherChevronLeft, stringResource(R.string.setup_back), "back", t, onBack) else Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(stringResource(kindName(run.session.kind)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = t.ink)
                Gps(run.gps, t)
            }
            if (!locked) FaceIcon(if (light) FeatherMoon else FeatherSun, stringResource(if (light) R.string.run_dark else R.string.run_light), "run_light", t) {
                light = !light
                context.lookPrefs.edit().putBoolean(LIGHT, light).apply()
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(scroll, enabled = !locked).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Numbers(run, t)
            Part(vm, run, t, locked)
            if (!locked && !ending) {
                Pause(run.paused, t) { if (run.paused) onResume() else vm.pause() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Round(FeatherVolume, stringResource(R.string.run_voice), "run_voice", t, on = choices.voice) { vm.choose { it.copy(voice = !it.voice) } }
                    Round(FeatherLock, stringResource(R.string.run_lock), "run_lock", t) { locked = true }
                    Round(FeatherX, stringResource(R.string.run_end_short), "run_end", t) { ending = true }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Toggle(stringResource(R.string.run_sound), choices.sound, "run_sound", t, Modifier.weight(1f)) { vm.choose { it.copy(sound = !it.sound) } }
                    Toggle(stringResource(R.string.run_vibrate), choices.vibrate, "run_vibrate", t, Modifier.weight(1f)) { vm.choose { it.copy(vibrate = !it.vibrate) } }
                }
                Text(stringResource(R.string.run_screen_off), style = MaterialTheme.typography.bodyMedium, color = t.quiet, modifier = Modifier.padding(bottom = 20.dp))
            }
            if (ending && !locked) Column(Modifier.fillMaxWidth().testTag("run_end_ask").padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.run_end_ask), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = t.ink)
                Wide(stringResource(R.string.run_end), FeatherCheck, t.accent, t.onAccent, "run_end_yes") { vm.end() }
                Wide(stringResource(R.string.run_keep_going), FeatherPlay, t.tile, t.ink, "run_end_no") { ending = false }
            }
        }
        if (locked) Unlock(t) { locked = false }
    }
}

/** The screen at full brightness in the light version, and the clock of the phone readable on both. */
@Composable
private fun FaceWindow(light: Boolean) {
    val view = LocalView.current
    val window = remember(view) { generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.window } ?: return
    DisposableEffect(light) {
        val before = window.attributes.screenBrightness
        val bars = WindowCompat.getInsetsController(window, view)
        val lightBars = bars.isAppearanceLightStatusBars
        window.attributes = window.attributes.apply { screenBrightness = if (light) 1f else before }
        bars.isAppearanceLightStatusBars = light
        onDispose {
            window.attributes = window.attributes.apply { screenBrightness = before }
            bars.isAppearanceLightStatusBars = lightBars
        }
    }
}

@Composable
private fun Gps(gps: GpsState, t: Track) = Text(
    stringResource(
        when (gps) {
            GpsState.OFF -> R.string.run_gps_off
            GpsState.SEARCHING -> R.string.run_gps_searching
            GpsState.WEAK -> R.string.run_gps_weak
            GpsState.GOOD -> R.string.run_gps_good
        },
    ),
    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (gps == GpsState.GOOD) t.good else t.warn, modifier = Modifier.testTag("run_gps"),
)

@Composable
private fun Numbers(run: LiveRun, t: Track) {
    Column(Modifier.fillMaxWidth().testTag("run_now")) {
        if (run.paused) Text(
            stringResource(R.string.run_paused), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = t.onAccent, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(t.accent).padding(vertical = 8.dp),
        )
        val km = "%.2f".format(Locale.ROOT, run.metres / 1000)
        val spoken = stringResource(R.string.run_km, km)
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // As large as fits, whatever text size the phone has: a digit is about 0.62 of its height wide.
            val size = with(LocalDensity.current) { minOf(maxWidth / (km.length - 1 + 0.45f) / 0.64f, 148.dp).toSp() }
            Text(
                km, style = MaterialTheme.typography.thin(100, 650).copy(fontSize = size, lineHeight = size * 1.05f), color = t.ink, maxLines = 1, softWrap = false,
                modifier = Modifier.semantics { contentDescription = spoken }.testTag("run_distance"),
            )
        }
        val target = run.session.km.takeIf { it > 0 && !run.session.kmIsGuess }
        Text(
            if (target != null) stringResource(R.string.run_target_of, kmText(target)) else stringResource(R.string.run_unit_km), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold, color = t.quiet, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Small(clockText((run.elapsed / 1000).toInt()), stringResource(R.string.run_time), "run_time", t, Modifier.weight(1f))
            Small(run.paceNow?.let(::paceText) ?: "–", stringResource(R.string.run_pace_now), "run_pace_now", t, Modifier.weight(1f))
        }
        Text(
            "${stringResource(R.string.run_pace_average)}: ${run.averagePace?.let(::paceText) ?: "–"}", style = MaterialTheme.typography.titleMedium, color = t.quiet,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("run_pace_average"),
        )
    }
}

@Composable
private fun Small(value: String, name: String, tag: String, t: Track, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, style = MaterialTheme.typography.thin(if (value.length > 5) 36 else 46, 650), color = t.ink, maxLines = 1, softWrap = false, modifier = Modifier.testTag(tag))
    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = t.quiet, textAlign = TextAlign.Center)
}

/** What to do now, how much of it is left, and what comes after. */
@Composable
private fun Part(vm: RunViewModel, run: LiveRun, t: Track, locked: Boolean) {
    val words = rememberRunWords()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(t.tile).padding(18.dp).testTag("run_step"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val step = run.current
        if (step == null) {
            Text(stringResource(R.string.run_target_reached), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = t.good)
            return@Column
        }
        Text(
            listOfNotNull(words.name(step), if (step.rep > 0) stringResource(R.string.run_of, "${step.rep}", "${step.reps}") else null).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = t.words, modifier = Modifier.testTag("run_step_name"),
        )
        val left = run.secondsLeft?.let(::clockText) ?: run.metresLeft!!.let {
            if (it < 1000) stringResource(R.string.run_m, "$it") else stringResource(R.string.run_km, "%.2f".format(Locale.ROOT, it / 1000.0))
        }
        Text(stringResource(R.string.run_left, left), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = t.ink, modifier = Modifier.testTag("run_left"))
        val part = run.secondsLeft?.let { 1f - it.toFloat() / step.seconds!! } ?: (1f - run.metresLeft!!.toFloat() / step.metres!!)
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(t.ground)) {
            Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(t.accent))
        }
        run.pace?.takeIf { step.kind.running }?.let {
            Text(
                stringResource(R.string.run_suggested, stringResource(R.string.run_per_km, paceText(it))), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = t.ink, modifier = Modifier.testTag("run_suggested"),
            )
        }
        run.stride?.let { fast ->
            Text(stringResource(if (fast) R.string.run_stride_fast else R.string.run_stride_easy), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (fast) t.words else t.quiet)
        }
        run.following?.let {
            Text(stringResource(R.string.run_then, "${words.name(it)} · ${words.length(it)}"), style = MaterialTheme.typography.bodyLarge, color = t.quiet)
            if (!locked) Box(
                Modifier.alpha(if (run.paused) 0.4f else 1f).tap(vm::nextStep, enabled = !run.paused, haptic = true, role = Role.Button, focusShape = CircleShape).fillMaxWidth()
                    .clip(CircleShape).background(t.ground).heightIn(min = 52.dp).testTag("run_next_part"),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.run_next_part), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = t.ink) }
        }
    }
}

@Composable
private fun Pause(paused: Boolean, t: Track, onClick: () -> Unit) = Row(
    Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = RoundedCornerShape(32.dp)).fillMaxWidth().heightIn(min = 116.dp).clip(RoundedCornerShape(32.dp)).background(t.accent)
        .testTag(if (paused) "run_resume" else "run_pause"),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
) {
    Icon(if (paused) FeatherPlay else FeatherPause, null, tint = t.onAccent, modifier = Modifier.size(40.dp))
    Text(stringResource(if (paused) R.string.run_resume else R.string.run_pause), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = t.onAccent)
}

@Composable
private fun Wide(text: String, icon: ImageVector, fill: Color, ink: Color, tag: String, onClick: () -> Unit) = Row(
    Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = RoundedCornerShape(24.dp)).fillMaxWidth().heightIn(min = 80.dp).clip(RoundedCornerShape(24.dp)).background(fill).testTag(tag),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
) {
    Icon(icon, null, tint = ink, modifier = Modifier.size(26.dp))
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink)
}

/** [on] null: a button; otherwise a switch. */
@Composable
private fun Round(icon: ImageVector, text: String, tag: String, t: Track, on: Boolean? = null, onClick: () -> Unit) {
    val state = on?.let { stringResource(if (it) R.string.wake_on else R.string.wake_off) }
    Column(
        Modifier.tap(onClick, haptic = true, role = if (on == null) Role.Button else Role.Switch, focusShape = RoundedCornerShape(20.dp)).padding(horizontal = 8.dp)
            .semantics(mergeDescendants = true) { state?.let { stateDescription = it } }.testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(68.dp).clip(CircleShape).background(if (on == true) t.ink else t.tile), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on == true) t.ground else t.ink, modifier = Modifier.size(28.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = t.ink)
    }
}

@Composable
private fun Toggle(text: String, on: Boolean, tag: String, t: Track, modifier: Modifier, onClick: () -> Unit) {
    val state = stringResource(if (on) R.string.wake_on else R.string.wake_off)
    Box(
        modifier.tap(onClick, haptic = true, role = Role.Switch, focusShape = CircleShape).semantics { stateDescription = state }.clip(CircleShape)
            .background(if (on) t.ink else t.tile).heightIn(min = 52.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = if (on) t.ground else t.quiet) }
}

@Composable
private fun FaceIcon(icon: ImageVector, label: String, tag: String, t: Track, onClick: () -> Unit) = Box(
    Modifier.tap(onClick, role = Role.Button, focusShape = CircleShape).size(56.dp).semantics { contentDescription = label }.testTag(tag), contentAlignment = Alignment.Center,
) { Icon(icon, null, tint = t.ink, modifier = Modifier.size(26.dp)) }

/**
 * The way out of the lock. A wet finger slides and loses the glass for moments, so nothing has to be hit or dragged: any touch
 * on this large field counts, wherever it moves, and a short loss does not start it again.
 */
@Composable
private fun Unlock(t: Track, onOpen: () -> Unit) {
    var touching by remember { mutableStateOf(false) }
    var held by remember { mutableFloatStateOf(0f) }
    val haptic = rememberHaptic()
    val open by rememberUpdatedState(onOpen)
    val label = stringResource(R.string.run_unlock)
    LaunchedEffect(touching) {
        var last = withFrameMillis { it }
        val from = last
        while (touching || held > 0f) {
            val now = withFrameMillis { it }
            if (touching) held += now - last else if (now - from > SLIP_MS) held = 0f
            last = now
            if (held >= HOLD_MS) { haptic.tick(); open(); return@LaunchedEffect }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 220.dp).clip(RoundedCornerShape(32.dp)).background(t.tile)
            .drawBehind { drawRect(t.accent, size = Size(size.width * (held / HOLD_MS).coerceIn(0f, 1f), size.height)) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        touching = e.changes.any { it.pressed }
                        e.changes.forEach { it.consume() }
                    }
                }
            }
            .semantics(mergeDescendants = true) { onClick(label) { open(); true } }.testTag("run_unlock"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        val ink = if (held > HOLD_MS / 2) t.onAccent else t.ink
        Icon(FeatherLock, null, tint = ink, modifier = Modifier.size(44.dp))
        Text(label, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = ink, textAlign = TextAlign.Center)
        Text(stringResource(R.string.run_unlock_sub), style = MaterialTheme.typography.bodyLarge, color = ink, textAlign = TextAlign.Center)
    }
}
