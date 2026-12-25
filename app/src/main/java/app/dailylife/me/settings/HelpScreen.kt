package app.dailylife.me.settings

import app.dailylife.ui.motion.Reveal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.OpenRow
import app.dailylife.ui.motion.growsInto
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.setup.PermissionGuide
import app.dailylife.ui.theme.InkSecondary

/** Help & setup guide: the permission guide again, how to install an update, and why each permission exists. Plain text only. */
@Composable
fun HelpScreen(onSmooth: () -> Unit = {}, onBack: () -> Unit) {
    var showGuide by rememberSaveable { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.me_row_help), "help_settings", onBack) {
        Card {
            Text(stringResource(R.string.help_guide_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.help_guide_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Reveal(showGuide) { PermissionGuide(onDone = { showGuide = false }) }
            Reveal(!showGuide) {
                PillButton(stringResource(R.string.help_guide_button), "help_guide_button", Modifier.fillMaxWidth()) { showGuide = true }
            }
        }
        Card {
            Text(stringResource(R.string.help_install_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("help_install"))
            listOf(R.string.help_install_1, R.string.help_install_2, R.string.help_install_3, R.string.help_install_4).forEachIndexed { i, s ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    Text(stringResource(s), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Card {
            Text(stringResource(R.string.help_why_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("help_why"))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    R.string.help_why_notifications, R.string.help_why_alarms, R.string.help_why_location,
                    R.string.help_why_fullscreen, R.string.help_why_battery, R.string.help_why_accessibility,
                ).forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        AppCard(Modifier.growsInto(Routes.SETTINGS_SMOOTH).fillMaxWidth(), RowShapeA) {
            OpenRow(FeatherActivity, Area.PRAYER, stringResource(R.string.smooth_title), "", "help_smooth", last = true, sub = stringResource(R.string.smooth_row), onClick = onSmooth)
        }
        Card {
            Text(stringResource(R.string.help_fonts_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("help_fonts"))
            Text(stringResource(R.string.help_fonts_text), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
    }
}
