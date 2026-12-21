package app.dailylife.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.PillChip
import app.dailylife.ui.motion.PillGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import app.dailylife.ui.components.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.area
import app.dailylife.ui.theme.cardTitle
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.prayer.PrayerSlot
import java.time.LocalTime

private val TimeFormat = Regex("""^(\d{1,2}):(\d{2})$""")

private fun parseTime(text: String): LocalTime? {
    val m = TimeFormat.matchEntire(text.trim()) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2].toInt()
    return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
}

/**
 * Add a block, or edit one when [initial] is given. [everyLabel] is the "Every Student day" text; it is only
 * offered when adding.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddBlockSheet(
    initial: Block?,
    everyLabel: String,
    onSave: (Block, SaveScope) -> Unit,
    onDismiss: () -> Unit,
    showScope: Boolean = true,
) {
    var kind by remember { mutableStateOf(initial?.kind ?: BlockKind.CUSTOM) }
    var name by remember { mutableStateOf(initial?.customTitle.orEmpty()) }
    val initialAnchor = initial?.anchor
    var afterPrayer by remember { mutableStateOf(initialAnchor is Anchor.AfterPrayer) }
    var timeText by remember { mutableStateOf((initialAnchor as? Anchor.Clock)?.time?.toString() ?: "") }
    var slot by remember { mutableStateOf((initialAnchor as? Anchor.AfterPrayer)?.slot ?: PrayerSlot.DHUHR_ASR) }
    var afterText by remember { mutableStateOf((initialAnchor as? Anchor.AfterPrayer)?.minutes?.toString() ?: "30") }
    var durationText by remember { mutableStateOf(initial?.durationMinutes?.toString() ?: "30") }
    var limitOn by remember { mutableStateOf(initial?.timeLimitMinutes != null) }
    var limitText by remember { mutableStateOf(initial?.timeLimitMinutes?.toString() ?: "30") }
    var scope by remember { mutableStateOf(SaveScope.ONLY_TODAY) }

    // The sheet takes the colour of the kind being added or edited.
    val area = kind.area()
    val chipPill = area.tint
    val chipOn = area.strong
    val chipOff = InkSecondary

    val time = parseTime(timeText)
    val after = afterText.trim().toIntOrNull()?.takeIf { it >= 0 }
    val duration = durationText.trim().toIntOrNull()?.takeIf { it > 0 }
    val limit = limitText.trim().toIntOrNull()?.takeIf { it > 0 }
    val valid = (kind != BlockKind.CUSTOM || name.isNotBlank()) &&
        (if (afterPrayer) after != null else time != null) &&
        duration != null && (!limitOn || limit != null)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (initial == null) R.string.add_title else R.string.edit_title),
                style = MaterialTheme.typography.cardTitle, color = Ink,
            )
            PillGroup(kind, chipPill, 8.dp) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlockKind.entries.forEach { k ->
                        PillChip(k, kind == k, { kind = k }, kindName(k), "kind_${k.name}", chipOn, chipOff)
                    }
                }
            }
            Reveal(kind == BlockKind.CUSTOM) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.add_custom_name)) },
                    modifier = Modifier.fillMaxWidth().testTag("add_name"),
                )
            }
            Text(stringResource(R.string.add_when), style = MaterialTheme.typography.titleMedium)
            PillGroup(afterPrayer, chipPill, 8.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip(false, !afterPrayer, { afterPrayer = false }, stringResource(R.string.add_at_time), "when_clock", chipOn, chipOff)
                    PillChip(true, afterPrayer, { afterPrayer = true }, stringResource(R.string.add_after_prayer), "when_after", chipOn, chipOff)
                }
            }
            if (afterPrayer) {
                PillGroup(slot, chipPill, 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrayerSlot.entries.forEach { s ->
                            PillChip(s, slot == s, { slot = s }, slotName(s), "slot_${s.name}", chipOn, chipOff)
                        }
                    }
                }
                NumberField(afterText, { afterText = it }, stringResource(R.string.add_minutes_after), "add_after_minutes", after != null)
            } else {
                OutlinedTextField(
                    value = timeText, onValueChange = { timeText = it }, singleLine = true, isError = time == null && timeText.isNotEmpty(),
                    label = { Text(stringResource(R.string.add_time_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("add_time"),
                )
            }
            NumberField(durationText, { durationText = it }, stringResource(R.string.add_duration), "add_duration", duration != null)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.add_limit), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                AppSwitch(limitOn, { limitOn = it }, Modifier.testTag("add_limit_switch"))
            }
            Reveal(limitOn) {
                NumberField(limitText, { limitText = it }, stringResource(R.string.add_limit_minutes), "add_limit_minutes", limit != null)
            }
            if (initial == null && showScope) {
                PillGroup(scope, chipPill, 8.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip(
                            SaveScope.ONLY_TODAY, scope == SaveScope.ONLY_TODAY, { scope = SaveScope.ONLY_TODAY },
                            stringResource(R.string.add_only_today), "scope_today", chipOn, chipOff,
                        )
                        PillChip(
                            SaveScope.EVERY_TEMPLATE_DAY, scope == SaveScope.EVERY_TEMPLATE_DAY, { scope = SaveScope.EVERY_TEMPLATE_DAY },
                            everyLabel, "scope_every", chipOn, chipOff,
                        )
                    }
                }
            }
            SheetButton(stringResource(R.string.add_save), "add_save", area, filled = true, enabled = valid) {
                val anchor = if (afterPrayer) Anchor.AfterPrayer(slot, after!!) else Anchor.Clock(time!!)
                val block = Block(
                    id = initial?.id.orEmpty(),
                    kind = kind,
                    customTitle = if (kind == BlockKind.CUSTOM) name.trim() else null,
                    anchor = anchor,
                    durationMinutes = duration!!,
                    timeLimitMinutes = if (limitOn) limit else null,
                )
                onSave(block, scope)
                onDismiss()
            }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, tag: String, ok: Boolean) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true, isError = !ok,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
