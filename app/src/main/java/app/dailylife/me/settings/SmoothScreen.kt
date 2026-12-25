package app.dailylife.me.settings

import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LiteMode
import app.dailylife.ui.motion.PageSpeed
import app.dailylife.ui.motion.Smooth
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Good
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA

private const val FINE = 5
private const val SLOW = 15

@get:StringRes
private val String.pageName: Int? get() = when (this) {
    Routes.TODAY -> R.string.tab_today
    Routes.WAKE -> R.string.tab_alarm
    Routes.MEALS -> R.string.tab_meals
    Routes.RUN -> R.string.tab_run
    Routes.ME -> R.string.tab_me
    Routes.WEEK -> R.string.wk_title
    Routes.WAKE_NEW, Routes.WAKE_EDIT -> R.string.wake_change
    Routes.WAKE_SETTINGS -> R.string.wake_settings
    Routes.WAKE_HISTORY -> R.string.wake_history
    Routes.WAKE_LOOK -> R.string.wake_look
    Routes.RUN_LIVE -> R.string.run_going_on
    Routes.RUN_PLAN -> R.string.run_plan
    Routes.RUN_LOG -> R.string.run_log
    Routes.RUN_SETTINGS -> R.string.run_settings
    Routes.THING, Routes.THING_NEW, Routes.FOCUS_NEW -> R.string.things_title
    Routes.SETTINGS_LOOK -> R.string.look_title
    Routes.SETTINGS_FEATURES -> R.string.feat_title
    Routes.SETTINGS_SAVE -> R.string.save_title
    Routes.SETTINGS_PRAYER -> R.string.me_row_prayer
    Routes.SETTINGS_HELP -> R.string.me_row_help
    else -> null
}

/** Where the app is slow on this very phone, the slowest first. Nothing leaves the phone unless the user sends it. */
@Composable
fun SmoothScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var pages by remember { mutableStateOf(Smooth.log.all().filter { it.enough }.sortedByDescending { it.slowPercent }) }
    SettingsPage(stringResource(R.string.smooth_title), "smooth_screen", onBack) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.smooth_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
            if (LiteMode.on) Text(stringResource(R.string.smooth_lite), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong)
            if (pages.isEmpty()) {
                EmptyCard(FeatherActivity, stringResource(R.string.smooth_none), stringResource(R.string.smooth_none_sub), "smooth_none")
                return@Column
            }
            AppCard(Modifier.fillMaxWidth(), RowShapeA) { Column(Modifier.padding(vertical = 8.dp)) { pages.forEach { Speed(it) } } }
            PrimaryPill(stringResource(R.string.smooth_send), {
                val phone = "${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${view.display?.refreshRate?.toInt() ?: 0} Hz"
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Smooth.report(phone))
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            }, Modifier.fillMaxWidth().testTag("smooth_send"))
            SecondaryPill(stringResource(R.string.smooth_clear), Area.PRAYER, { Smooth.clear(context); pages = emptyList() }, Modifier.fillMaxWidth().testTag("smooth_clear"))
        }
    }
}

@Composable
private fun Speed(p: PageSpeed) {
    val (word, color) = when {
        p.slowPercent < FINE -> R.string.smooth_fine to Good
        p.slowPercent < SLOW -> R.string.smooth_some to Area.AMBER.strong
        else -> R.string.smooth_slow to Area.GAMING.strong
    }
    val name = p.page.pageName?.let { stringResource(it) } ?: p.page
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).testTag("smooth_${p.page}_${p.opening}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (p.opening) stringResource(R.string.smooth_opening, name) else name, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(stringResource(R.string.smooth_line, p.slowPercent, p.worstMs), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        Text(stringResource(word), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color)
    }
}
