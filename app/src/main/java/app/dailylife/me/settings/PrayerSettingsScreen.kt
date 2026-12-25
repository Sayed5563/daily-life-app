package app.dailylife.me.settings

import androidx.compose.foundation.layout.statusBarsPadding
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.RollingLabel
import app.dailylife.ui.motion.RollingText
import androidx.compose.runtime.getValue
import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.PillChip
import app.dailylife.ui.motion.PillGroup
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import app.dailylife.adhan.AdhanService
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.AppSettings
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.theme.Area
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
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero

/** Prayer times & city: change the city, nudge today's three times, and pick the reminder lead time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerSettingsScreen(vm: MeViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return ScreenSkeleton(Modifier.statusBarsPadding())
    SettingsPage(stringResource(R.string.me_row_prayer), "prayer_settings", onBack) {
        CityCard(vm, u.settings.place?.nameIn(u.settings.lang))
        if (u.times.isEmpty()) {
            Text(stringResource(R.string.ps_no_place), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("ps_no_place"))
        } else {
            Card {
                Text(stringResource(R.string.ps_times_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.ps_times_hint), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                u.times.forEach { line -> NudgeRow(line, vm) }
                u.timesSource?.let {
                    Text(
                        stringResource(if (it == PrayerSource.LEEDS_SISTANI_OFFICE) R.string.ps_source_leeds else R.string.ps_source_calculated),
                        style = MaterialTheme.typography.bodySmall, color = InkSecondary,
                        modifier = Modifier.testTag("ps_source"),
                    )
                }
            }
        }
        Card {
            Text(stringResource(R.string.ps_reminder_title), style = MaterialTheme.typography.titleMedium)
            PillGroup(selected = u.settings.reminderMinutes, pillColor = Accent, cornerRadius = 22.dp) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderOptions.forEach { m ->
                        PillChip(
                            key = m, selected = u.settings.reminderMinutes == m, onSelect = { vm.setReminder(m) },
                            label = stringResource(if (m == 0) R.string.me_off else R.string.ps_reminder_option, m),
                            tag = "reminder_$m", selectedLabel = OnAccent, unselectedLabel = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        AdhanCard(vm, u.settings)
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.RowInnerH, Spacing.RowInnerV), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun CityCard(vm: MeViewModel, name: String?) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.useGps() else vm.gpsDenied()
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCircle(FeatherMapPin, Area.PRAYER, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ps_city), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                Text(name ?: stringResource(R.string.me_no_city), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("ps_city_name"))
            }
        }
        if (vm.locating) Text(stringResource(R.string.loc_finding), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        if (vm.gpsFailed) Text(stringResource(R.string.ps_gps_failed), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("ps_gps_failed"))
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
            if (vm.notFound) Text(stringResource(R.string.loc_not_found), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("city_not_found"))
            PillButton(
                stringResource(if (vm.searching) R.string.loc_searching else R.string.loc_search), "city_search",
                Modifier.fillMaxWidth(), enabled = vm.query.isNotBlank() && !vm.searching,
            ) { vm.search() }
        }
    }
}

/** The adhan: pick a recording from the phone, hear it, and choose which prayers it plays for. */
@Composable
private fun AdhanCard(vm: MeViewModel, s: AppSettings) {
    val context = LocalContext.current
    val playing by AdhanService.playing.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.pickAdhan(uri) }
    val choose = { runCatching { pick.launch(arrayOf("audio/*")) }; Unit }
    Card {
        Text(stringResource(R.string.adhan_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.adhan_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        if (vm.adhanFailed) {
            Text(stringResource(R.string.adhan_failed), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("adhan_failed"))
        }
        val name = s.adhanName
        if (name == null) {
            PillButton(stringResource(R.string.adhan_pick), "adhan_pick", Modifier.fillMaxWidth(), enabled = !vm.adhanLoading, onClick = choose)
        } else {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, modifier = Modifier.testTag("adhan_name"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(if (playing) R.string.adhan_stop else R.string.adhan_listen), "adhan_listen", Modifier.weight(1f)) {
                    if (playing) AdhanService.stop(context) else AdhanService.test(context)
                }
                SecondaryPill(stringResource(R.string.adhan_change), Area.PRAYER, choose, Modifier.weight(1f).testTag("adhan_change"), enabled = !vm.adhanLoading)
            }
            PrayerSlot.entries.forEach { slot ->
                val on = slot in s.adhanSlots
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(slotName(slot), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (on) R.string.adhan_on else R.string.adhan_off), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    AppSwitch(
                        checked = on, onCheckedChange = { vm.setAdhan(slot, it) },
                        offTrack = Area.SLATE.tint, offBorder = Area.SLATE.tint, offThumb = OnHero,
                        modifier = Modifier.testTag("adhan_${slot.name}"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PillButton(label: String, tag: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PrimaryPill(label, onClick, modifier.testTag(tag), enabled = enabled)

@Composable
private fun NudgeRow(line: SlotLine, vm: MeViewModel) {
    val key = line.slot.name
    val max = PrayerSchedule.clampNudge(Int.MAX_VALUE)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(slotName(line.slot), style = MaterialTheme.typography.titleMedium)
            RollingText(line.time, MaterialTheme.typography.titleLarge, Ink, Modifier.testTag("time_$key"))
        }
        StepButton(FeatherMinus, R.string.ps_earlier, "nudge_minus_$key", line.nudge > -max) { vm.nudge(line.slot, -1) }
        RollingLabel(line.nudge) { n ->
            Text(
                stringResource(R.string.ps_nudge_value, if (n > 0) "+$n" else n.toString()),
                style = MaterialTheme.typography.labelLarge, color = InkSecondary,
                modifier = Modifier.padding(horizontal = 4.dp).testTag("nudge_value_$key"),
            )
        }
        StepButton(FeatherPlus, R.string.ps_later, "nudge_plus_$key", line.nudge < max) { vm.nudge(line.slot, 1) }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, tag: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, focusShape = CircleShape).size(40.dp).clip(CircleShape).background(Area.SLATE.tint).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = if (active) Ink else InkMuted, modifier = Modifier.size(18.dp))
    }
}
