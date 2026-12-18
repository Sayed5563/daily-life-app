package app.dailylife.me.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.me.MeViewModel
import app.dailylife.setup.LanguageChoices
import app.dailylife.ui.setAppLanguage

/** Language: saves the choice, then switches the per-app language the way Setup does. */
@Composable
fun LanguageScreen(vm: MeViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return
    SettingsPage(stringResource(R.string.lang_title), "language_settings", onBack) {
        LanguageChoices(u.settings.lang, 16.dp) { vm.setLanguage(it); setAppLanguage(it) }
    }
}
