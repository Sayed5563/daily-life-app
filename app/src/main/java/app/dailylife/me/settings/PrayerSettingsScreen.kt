package app.dailylife.me.settings

import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.PillChip
import app.dailylife.ui.motion.PillGroup
import app.dailylife.ui.motion.buttonFeel
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSource
import app.dailylife.me.MeViewModel
import app.dailylife.me.ReminderOptions
import app.dailylife.me.SlotLine
import app.dailylife.today.slotName
import app.dailylife.ui.nav.FeatherMapPin
import app.dailylife.ui.nav.FeatherMinus
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.CardShadow
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextSecondary

/** Prayer times & city: change the city, nudge today's three times, and pick the reminder lead time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerSettingsScreen(vm: MeViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return
    SettingsPage(stringResource(R.string.me_row_prayer), "prayer_settings", onBack) {
        CityCard(vm, u.settings.place?.name)
        if (u.times.isEmpty()) {
            Text(stringResource(R.string.ps_no_place), style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.testTag("ps_no_place"))
        } else {
            Card {
                Text(stringResource(R.string.ps_times_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.ps_times_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                u.times.forEach { line -> NudgeRow(line, vm) }
                u.timesSource?.let {
                    Text(
                        stringResource(if (it == PrayerSource.LEEDS_SISTANI_OFFICE) R.string.ps_source_leeds else R.string.ps_source_calculated),
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                        modifier = Modifier.testTag("ps_source"),
                    )
                }
            }
        }
        Card {
            Text(stringResource(R.string.ps_reminder_title), style = MaterialTheme.typography.titleMedium)
            PillGroup(selected = u.settings.reminderMinutes, pillColor = Slate, cornerRadius = 8.dp) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderOptions.forEach { m ->
                        PillChip(
                            key = m, selected = u.settings.reminderMinutes == m, onSelect = { vm.setReminder(m) },
                            label = stringResource(if (m == 0) R.string.me_off else R.string.ps_reminder_option, m),
                            tag = "reminder_$m", selectedLabel = Surface, unselectedLabel = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow).padding(Spacing.RowInnerH, Spacing.RowInnerV),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun CityCard(vm: MeViewModel, name: String?) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.useGps() else vm.gpsDenied()
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(TabSelected), contentAlignment = Alignment.Center) {
                Icon(FeatherMapPin, contentDescription = null, tint = Slate)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ps_city), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Text(name ?: stringResource(R.string.me_no_city), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ps_city_name"))
            }
        }
        if (vm.locating) Text(stringResource(R.string.loc_finding), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        if (vm.gpsFailed) Text(stringResource(R.string.ps_gps_failed), style = MaterialTheme.typography.bodyMedium, color = Dusk, modifier = Modifier.testTag("ps_gps_failed"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.ps_use_gps), "ps_use_gps", Modifier.weight(1f)) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) vm.useGps() else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            PillButton(stringResource(R.string.ps_type_city), "ps_type_city", Modifier.weight(1f)) { vm.typeCity() }
        }
        Reveal(vm.showSearch) {
            OutlinedTextField(
                value = vm.query, onValueChange = vm::onQuery, singleLine = true,
                label = { Text(stringResource(R.string.loc_city_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                modifier = Modifier.fillMaxWidth().testTag("city_field"),
            )
            if (vm.notFound) Text(stringResource(R.string.loc_not_found), style = MaterialTheme.typography.bodyMedium, color = Dusk, modifier = Modifier.testTag("city_not_found"))
            PillButton(
                stringResource(if (vm.searching) R.string.loc_searching else R.string.loc_search), "city_search",
                Modifier.fillMaxWidth(), enabled = vm.query.isNotBlank() && !vm.searching,
            ) { vm.search() }
        }
    }
}

@Composable
internal fun PillButton(label: String, tag: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, enabled = enabled, interactionSource = source, modifier = modifier.buttonFeel(source, enabled).testTag(tag), shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Slate, contentColor = Surface, disabledContainerColor = TabSelected, disabledContentColor = TextDisabled),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun NudgeRow(line: SlotLine, vm: MeViewModel) {
    val key = line.slot.name
    val max = PrayerSchedule.clampNudge(Int.MAX_VALUE)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(slotName(line.slot), style = MaterialTheme.typography.titleMedium)
            Text(line.time, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("time_$key"))
        }
        StepButton(FeatherMinus, R.string.ps_earlier, "nudge_minus_$key", line.nudge > -max) { vm.nudge(line.slot, -1) }
        Text(
            stringResource(R.string.ps_nudge_value, if (line.nudge > 0) "+${line.nudge}" else line.nudge.toString()),
            style = MaterialTheme.typography.labelLarge, color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp).testTag("nudge_value_$key"),
        )
        StepButton(FeatherPlus, R.string.ps_later, "nudge_plus_$key", line.nudge < max) { vm.nudge(line.slot, 1) }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, tag: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, focusShape = CircleShape).size(40.dp).clip(CircleShape).background(TabSelected).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = if (active) Slate else TextDisabled, modifier = Modifier.size(18.dp))
    }
}
