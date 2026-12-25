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
import app.dailylife.ui.nav.FeatherCheck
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
    if (a != null && !a.ended) {
        RunFace(vm, a.run, ui?.state?.choices ?: RunChoices(), { vm.resume(); RunService.ensure(context) }, onBack)
        return
    }
    SettingsPage(stringResource(if (a == null) R.string.run_title else R.string.run_over), "run_live", onBack) {
        Column(Modifier.imePadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                a == null -> Text(stringResource(R.string.run_none_now), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
                else -> Finish(vm, a.run, onDone) { vm.goOn(); RunService.ensure(context) }
            }
        }
    }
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
    BigButton(stringResource(R.string.run_save), FeatherCheck, km.isBlank() || typed != null, "run_save") { vm.save(typed, effort) { messages.show(saved); onDone() } }
    if (!run.stopped) SecondaryPill(stringResource(R.string.run_keep_going), RunArea, onGoOn, Modifier.fillMaxWidth().testTag("run_go_on"))
    if (!throwing) SecondaryPill(stringResource(R.string.run_throw), Area.GAMING, { throwing = true }, Modifier.fillMaxWidth().testTag("run_throw"))
    else RunCard(stringResource(R.string.run_throw_ask), "run_throw_ask") {
        SecondaryPill(stringResource(R.string.run_throw_yes), Area.GAMING, { vm.throwAway(); onDone() }, Modifier.fillMaxWidth().testTag("run_throw_yes"))
        SecondaryPill(stringResource(R.string.run_throw_no), RunArea, { throwing = false }, Modifier.fillMaxWidth().testTag("run_throw_no"))
    }
}
