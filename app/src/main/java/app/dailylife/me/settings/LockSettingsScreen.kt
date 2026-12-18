package app.dailylife.me.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.me.MeViewModel
import app.dailylife.setup.AppRow
import app.dailylife.setup.TimeCard
import app.dailylife.ui.theme.CardShadow
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextSecondary
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Night lock: on/off, bedtime and wake time, and which apps lock (browsers are never offered). */
@Composable
fun LockSettingsScreen(vm: MeViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadAppsOnce() }
    val state by vm.ui.collectAsState()
    val u = state ?: return
    val lock = u.settings.lock
    // Inside the lock window nothing that weakens the lock can be changed (the view model refuses it too).
    val guarded = u.lockGuardedUntil != null
    SettingsPage(stringResource(R.string.me_row_lock), "lock_settings", onBack) {
        u.lockGuardedUntil?.let { wake ->
            Text(
                stringResource(R.string.ls_guarded, wake.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))),
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.testTag("ls_guarded"),
            )
        }
        Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ls_enabled), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ls_enabled_sub), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Switch(
                    checked = lock.enabled, onCheckedChange = vm::setLockEnabled, enabled = !(guarded && lock.enabled),
                    colors = SwitchDefaults.colors(checkedTrackColor = Slate, checkedThumbColor = Surface, uncheckedTrackColor = TabSelected, uncheckedThumbColor = Surface, uncheckedBorderColor = TabSelected),
                    modifier = Modifier.testTag("lock_enabled"),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeCard(Modifier.weight(1f), R.string.night_bedtime, lock.bedtime, dark = true, tag = "bedtime", enabled = !guarded, onPick = vm::setBedtime)
            TimeCard(Modifier.weight(1f), R.string.night_wake, lock.wake, dark = false, tag = "wake", enabled = !guarded, onPick = vm::setWake)
        }
        Text(stringResource(R.string.night_apps), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        if (vm.apps.isEmpty()) {
            Text(stringResource(R.string.night_no_apps), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        } else {
            Column(Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow)) {
                vm.apps.forEachIndexed { i, app ->
                    val on = app.pkg in lock.lockedPackages
                    AppRow(app, on, enabled = !(guarded && on)) { vm.toggleApp(app.pkg, it) }
                    if (i < vm.apps.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(ProgressTrack))
                }
            }
        }
    }
}
