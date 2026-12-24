package app.dailylife.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.run.GpsState
import app.dailylife.core.run.LiveRun
import app.dailylife.core.run.RunKind
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import java.util.Locale

/** The run that is going on, and after its end what to keep of it. [onDone]: it was saved or thrown away. */
@Composable
fun RunLiveScreen(vm: RunViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val active by vm.active.collectAsState()
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val a = active
    val title = when {
        a == null -> R.string.run_title
        a.ended -> R.string.run_over
        else -> kindName(a.run.session.kind)
    }
    SettingsPage(stringResource(title), "run_live", onBack) {
        Column(Modifier.imePadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                a == null -> Text(stringResource(R.string.run_none_now), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
                a.ended -> Finish(vm, a.run, onDone) { vm.goOn(); RunService.ensure(context) }
                else -> Going(vm, a.run, ui?.state?.choices ?: RunChoices()) { vm.resume(); RunService.ensure(context) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Going(vm: RunViewModel, run: LiveRun, choices: RunChoices, onResume: () -> Unit) {
    val words = rememberRunWords()
    var ending by rememberSaveable { mutableStateOf(false) }
    val gps = when (run.gps) {
        GpsState.OFF -> R.string.run_gps_off
        GpsState.SEARCHING -> R.string.run_gps_searching
        GpsState.WEAK -> R.string.run_gps_weak
        GpsState.GOOD -> R.string.run_gps_good
    }
    Text(
        stringResource(gps), style = MaterialTheme.typography.labelLarge, color = if (run.gps == GpsState.GOOD) Area.GROW.strong else Area.AMBER.strong,
        modifier = Modifier.testTag("run_gps"),
    )
    RunCard(null, "run_now") {
        if (run.paused) Text(stringResource(R.string.run_paused), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Area.AMBER.strong)
        Big(stringResource(R.string.run_km, "%.2f".format(Locale.ROOT, run.metres / 1000)), R.string.run_distance, "run_distance")
        Big(clockText((run.elapsed / 1000).toInt()), R.string.run_time, "run_time")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RunNumber(run.paceNow?.let(::paceText) ?: "–", stringResource(R.string.run_pace_now), Modifier.weight(1f), "run_pace_now")
            RunNumber(run.averagePace?.let(::paceText) ?: "–", stringResource(R.string.run_pace_average), Modifier.weight(1f), "run_pace_average")
        }
    }
    RunCard(null, "run_step") {
        val step = run.current
        if (step == null) {
            Text(stringResource(R.string.run_target_reached), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Area.GROW.strong)
        } else {
            Text(
                listOfNotNull(words.name(step), if (step.rep > 0) stringResource(R.string.run_of, "${step.rep}", "${step.reps}") else null).joinToString(" · "),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.testTag("run_step_name"),
            )
            val left = run.secondsLeft?.let(::clockText) ?: run.metresLeft!!.let {
                if (it < 1000) stringResource(R.string.run_m, "$it") else stringResource(R.string.run_km, "%.2f".format(Locale.ROOT, it / 1000.0))
            }
            Text(stringResource(R.string.run_left, left), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.testTag("run_left"))
            run.pace?.takeIf { step.kind.running }?.let {
                Text(stringResource(R.string.run_suggested, stringResource(R.string.run_per_km, paceText(it))), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
            }
            when (run.stride) {
                true -> Text(stringResource(R.string.run_stride_fast), style = MaterialTheme.typography.titleMedium, color = RunArea.strong)
                false -> Text(stringResource(R.string.run_stride_easy), style = MaterialTheme.typography.titleMedium, color = InkSecondary)
                null -> Unit
            }
            run.following?.let {
                Text(stringResource(R.string.run_then, "${words.name(it)} · ${words.length(it)}"), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                SecondaryPill(stringResource(R.string.run_next_part), RunArea, vm::nextStep, Modifier.testTag("run_next_part"), haptic = true, enabled = !run.paused)
            }
        }
    }
    if (ending) RunCard(stringResource(R.string.run_end_ask), "run_end_ask") {
        PrimaryPill(stringResource(R.string.run_end), vm::end, Modifier.fillMaxWidth().testTag("run_end_yes"), haptic = true)
        SecondaryPill(stringResource(R.string.run_keep_going), RunArea, { ending = false }, Modifier.fillMaxWidth().testTag("run_end_no"))
    } else {
        if (run.paused) PrimaryPill(stringResource(R.string.run_resume), onResume, Modifier.fillMaxWidth().testTag("run_resume"), haptic = true)
        else PrimaryPill(stringResource(R.string.run_pause), vm::pause, Modifier.fillMaxWidth().testTag("run_pause"), haptic = true)
        SecondaryPill(stringResource(R.string.run_end), RunArea, { ending = true }, Modifier.fillMaxWidth().testTag("run_end"))
    }
    Signals(vm, choices)
    Text(stringResource(R.string.run_screen_off), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
}

/** Voice, sound and vibration, each on or off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Signals(vm: RunViewModel, c: RunChoices) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RunChip(stringResource(R.string.run_voice), c.voice, "run_voice") { vm.choose { it.copy(voice = !it.voice) } }
        RunChip(stringResource(R.string.run_sound), c.sound, "run_sound") { vm.choose { it.copy(sound = !it.sound) } }
        RunChip(stringResource(R.string.run_vibrate), c.vibrate, "run_vibrate") { vm.choose { it.copy(vibrate = !it.vibrate) } }
    }
}

@Composable
private fun Big(value: String, name: Int, tag: String) {
    Column {
        Text(value, fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold, color = Ink, style = MaterialTheme.typography.displayMedium, modifier = Modifier.testTag(tag), maxLines = 1)
        Text(stringResource(name), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
    }
}

/** A distance as it was typed, with a comma or Arabic figures too. Null when it is none. */
internal fun typedKm(text: String): Double? =
    text.trim().map { c -> if (c.isDigit()) '0' + Character.digit(c, 10) else if (c == ',' || c == '٫' || c == '،') '.' else c }.joinToString("").toDoubleOrNull()?.takeIf { it in 0.01..300.0 }

private val Efforts = listOf(R.string.run_effort_1, R.string.run_effort_2, R.string.run_effort_3, R.string.run_effort_4, R.string.run_effort_5)

@Composable
internal fun effortName(effort: Int?): String? = effort?.let { Efforts.getOrNull(it - 1) }?.let { stringResource(it) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Finish(vm: RunViewModel, run: LiveRun, onDone: () -> Unit, onGoOn: () -> Unit) {
    val messages = LocalMessages.current
    var km by rememberSaveable { mutableStateOf(if (run.metres >= 10) "%.2f".format(Locale.ROOT, run.metres / 1000) else "") }
    var effort by rememberSaveable { mutableStateOf<Int?>(null) }
    var throwing by rememberSaveable { mutableStateOf(false) }
    val typed = typedKm(km)
    RunCard(null, "run_finish") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RunNumber(clockText((run.elapsed / 1000).toInt()), stringResource(R.string.run_time), Modifier.weight(1f), "run_finish_time")
            RunNumber(
                typed?.let { paceText((run.elapsed / 1000 / it).toInt()) } ?: "–", stringResource(R.string.run_pace_average), Modifier.weight(1f), "run_finish_pace",
            )
        }
        if (run.session.kind != RunKind.FREE) Text(
            stringResource(if (run.complete(typed ?: 0.0)) R.string.run_enough else R.string.run_not_enough), style = MaterialTheme.typography.bodyLarge, color = Ink,
            modifier = Modifier.testTag("run_enough"),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.run_km_field), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
        BasicTextField(
            km, { km = it.take(7) }, singleLine = true, textStyle = MaterialTheme.typography.titleLarge.copy(color = Ink), cursorBrush = SolidColor(RunArea.strong),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth().testTag("run_km"),
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().clip(RowShapeA).background(Surface).padding(horizontal = 20.dp, vertical = 18.dp)) {
                    if (km.isEmpty()) Text(stringResource(R.string.run_km_hint), style = MaterialTheme.typography.titleMedium, color = InkMuted)
                    field()
                }
            },
        )
        if (km.isNotBlank() && typed == null) Text(stringResource(R.string.run_km_wrong), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.run_how_hard), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Efforts.forEachIndexed { i, name -> RunChip(stringResource(name), effort == i + 1, "run_effort_${i + 1}") { effort = if (effort == i + 1) null else i + 1 } }
        }
    }
    val saved = stringResource(R.string.run_saved)
    PrimaryPill(
        stringResource(R.string.run_save), { vm.save(typed, effort) { messages.show(saved); onDone() } }, Modifier.fillMaxWidth().testTag("run_save"),
        enabled = km.isBlank() || typed != null,
    )
    if (!run.stopped) SecondaryPill(stringResource(R.string.run_keep_going), RunArea, onGoOn, Modifier.fillMaxWidth().testTag("run_go_on"))
    if (!throwing) SecondaryPill(stringResource(R.string.run_throw), Area.GAMING, { throwing = true }, Modifier.fillMaxWidth().testTag("run_throw"))
    else RunCard(stringResource(R.string.run_throw_ask), "run_throw_ask") {
        SecondaryPill(stringResource(R.string.run_throw_yes), Area.GAMING, { vm.throwAway(); onDone() }, Modifier.fillMaxWidth().testTag("run_throw_yes"))
        SecondaryPill(stringResource(R.string.run_throw_no), RunArea, { throwing = false }, Modifier.fillMaxWidth().testTag("run_throw_no"))
    }
}
