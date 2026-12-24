package app.dailylife.me.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.dailylife.R
import app.dailylife.core.things.GamingBudget
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.me.MeViewModel
import app.dailylife.me.duration
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.statNumber

/** How much gaming a day, whether it waits until one thing is done, and the apps that stay closed until Play. */
@Composable
fun GamingScreen(vm: MeViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val s = (state ?: return ScreenSkeleton()).settings
    SettingsPage(stringResource(R.string.tile_gaming), "gaming_settings", onBack) {
        Card {
            Text(stringResource(R.string.gs_time), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.gs_time_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            Text(duration(s.gamingMinutes), style = MaterialTheme.typography.statNumber, modifier = Modifier.testTag("gaming_minutes"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryPill(stringResource(R.string.gs_less, GamingBudget.STEP), Area.GAMING, { vm.changeGaming(-GamingBudget.STEP) }, Modifier.weight(1f).testTag("gaming_less"), enabled = s.gamingMinutes > GamingBudget.Range.first)
                SecondaryPill(stringResource(R.string.gs_more, GamingBudget.STEP), Area.GAMING, { vm.changeGaming(GamingBudget.STEP) }, Modifier.weight(1f).testTag("gaming_more"), enabled = s.gamingMinutes < GamingBudget.Range.last)
            }
        }
        SwitchCard(R.string.gs_wait, R.string.gs_wait_sub, s.gamingWaits, "gaming_waits", vm::setGamingWaits)
        SwitchCard(R.string.gs_close, R.string.gs_close_sub, s.gamingClosed, "gaming_closed", vm::setGamingClosed)
        if (s.gamingClosed) {
            LaunchedEffect(Unit) { vm.loadAppsOnce() }
            val context = LocalContext.current
            var serviceOn by remember { mutableStateOf(isLockServiceEnabled(context)) }
            // Coming back from the phone's settings.
            LifecycleResumeEffect(Unit) {
                serviceOn = isLockServiceEnabled(context)
                onPauseOrDispose { }
            }
            if (!serviceOn) {
                Column(
                    Modifier.fillMaxWidth().clip(RowShapeA).background(Area.AMBER.tint).padding(20.dp).testTag("gaming_service_off"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.gs_service), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.gs_service_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    PrimaryPill(stringResource(R.string.perm_open_settings), {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
            }
            Text(stringResource(R.string.gs_apps), style = MaterialTheme.typography.labelLarge, color = InkSecondary)
            LockableApps(vm, s.gamingApps, onToggle = vm::toggleGamingApp)
        }
    }
}

@Composable
private fun SwitchCard(title: Int, sub: Int, on: Boolean, tag: String, onChange: (Boolean) -> Unit) = Card {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary, modifier = Modifier.padding(top = 4.dp))
        }
        AppSwitch(on, onChange, Modifier.testTag(tag))
    }
}
