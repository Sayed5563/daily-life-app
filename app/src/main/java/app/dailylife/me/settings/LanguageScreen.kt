package app.dailylife.me.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.dailylife.R
import app.dailylife.core.settings.Lang
import app.dailylife.me.MeViewModel
import app.dailylife.setup.ChoiceCard
import app.dailylife.ui.setAppLanguage

/** Language: saves the choice, then switches the per-app language the way Setup does. */
@Composable
fun LanguageScreen(vm: MeViewModel, onBack: () -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return
    SettingsPage(stringResource(R.string.lang_title), "language_settings", onBack) {
        ChoiceCard(u.settings.lang == Lang.EN, "lang_en", { vm.setLanguage(Lang.EN); setAppLanguage(Lang.EN) }) { m ->
            Text(stringResource(R.string.language_english), style = MaterialTheme.typography.titleLarge, modifier = m)
        }
        ChoiceCard(u.settings.lang == Lang.AR, "lang_ar", { vm.setLanguage(Lang.AR); setAppLanguage(Lang.AR) }) { m ->
            Text(stringResource(R.string.language_arabic), style = MaterialTheme.typography.titleLarge, modifier = m)
        }
    }
}
