package app.dailylife.me.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.things.GamingBudget
import app.dailylife.me.MeViewModel
import app.dailylife.me.duration
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.statNumber

/** How much gaming a day, and whether it waits until one thing is done. */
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
        Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gs_wait), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.gs_wait_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary, modifier = Modifier.padding(top = 4.dp))
                }
                AppSwitch(s.gamingWaits, vm::setGamingWaits, Modifier.testTag("gaming_waits"))
            }
        }
    }
}
