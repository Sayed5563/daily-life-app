package app.dailylife.me.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.run.RunChip
import app.dailylife.save.Look
import app.dailylife.save.rememberCalm
import app.dailylife.save.saveCalm
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.save.rememberLook
import app.dailylife.save.saveLook

internal val Look.text: Int get() = when (this) {
    Look.PHONE -> R.string.look_phone
    Look.LIGHT -> R.string.look_light
    Look.DARK -> R.string.look_dark
}

@Composable
fun LookScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val now = rememberLook()
    SettingsPage(stringResource(R.string.look_title), "look_screen", onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Look.entries.forEach { l -> RunChip(stringResource(l.text), l == now, "look_${l.name}", Modifier.fillMaxWidth()) { context.saveLook(l) } }
        }
        AppCard(Modifier.fillMaxWidth(), RowShapeA) {
            SwitchRow(stringResource(R.string.look_calm), stringResource(R.string.look_calm_sub), rememberCalm(), "look_calm") { context.saveCalm(it) }
        }
    }
}
