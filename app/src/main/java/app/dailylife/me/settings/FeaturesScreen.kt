package app.dailylife.me.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.cardTitle
import kotlinx.coroutines.launch

/** The name, what it is, and for one that rings, blocks or notifies: what hiding it turns off. */
private val Feature.texts: Triple<Int, Int, Int?>
    get() = when (this) {
        Feature.MEALS -> Triple(R.string.tab_meals, R.string.feat_meals, null)
        Feature.RUNNING -> Triple(R.string.tab_run, R.string.feat_run, R.string.feat_run_off)
        Feature.WORKOUTS -> Triple(R.string.feat_workouts_name, R.string.feat_workouts, null)
        Feature.THINGS -> Triple(R.string.things_title, R.string.feat_things, R.string.feat_things_off)
        Feature.GAMING -> Triple(R.string.tile_gaming, R.string.feat_gaming, R.string.feat_gaming_off)
        Feature.NIGHT_LOCK -> Triple(R.string.me_row_lock, R.string.feat_lock, R.string.feat_lock_off)
        Feature.FOCUS -> Triple(R.string.focus_title, R.string.feat_focus, R.string.feat_focus_off)
        Feature.TIMER -> Triple(R.string.timer_title, R.string.feat_timer, R.string.feat_timer_off)
        Feature.QUICK_ALARMS -> Triple(R.string.feat_quick_name, R.string.feat_quick, null)
        Feature.PROFILES -> Triple(R.string.wake_profiles, R.string.feat_profiles, R.string.feat_profiles_off)
        Feature.QUIET_HOURS -> Triple(R.string.wake_quiet, R.string.feat_quiet, R.string.feat_quiet_off)
        Feature.HISTORY -> Triple(R.string.wake_history, R.string.feat_history, null)
        Feature.RINGING_LOOK -> Triple(R.string.wake_look, R.string.feat_look, null)
        Feature.QR_TASK -> Triple(R.string.wake_task_qr, R.string.feat_qr, R.string.feat_qr_off)
        Feature.MONTH -> Triple(R.string.feat_month_name, R.string.feat_month, null)
        Feature.TODAY_ALARM -> Triple(R.string.wake_next, R.string.feat_today_alarm, null)
        Feature.TODAY_MEALS -> Triple(R.string.feat_today_meals_name, R.string.feat_today_meals, null)
        Feature.TODAY_START -> Triple(R.string.feat_today_start_name, R.string.feat_today_start, null)
        Feature.TODAY_WEEK -> Triple(R.string.feat_today_week_name, R.string.feat_today_week, null)
        Feature.WAKE_IDEAS -> Triple(R.string.idea_title, R.string.feat_ideas, null)
        Feature.TODAY_RUN -> Triple(R.string.feat_today_run_name, R.string.feat_today_run, null)
    }

private val GROUPS = listOf(
    R.string.feat_pages to listOf(Feature.MEALS, Feature.RUNNING, Feature.WORKOUTS),
    R.string.feat_alarm to listOf(
        Feature.WAKE_IDEAS, Feature.FOCUS, Feature.TIMER, Feature.QUICK_ALARMS, Feature.PROFILES, Feature.QUIET_HOURS, Feature.HISTORY, Feature.RINGING_LOOK, Feature.QR_TASK,
    ),
    R.string.feat_today to listOf(Feature.TODAY_START, Feature.TODAY_WEEK, Feature.TODAY_ALARM, Feature.TODAY_MEALS, Feature.TODAY_RUN, Feature.THINGS, Feature.GAMING, Feature.NIGHT_LOCK, Feature.MONTH),
)

/** A switch for every extra. The alarm itself, the prayers and the settings are always there. */
@Composable
fun FeaturesScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val switch = remember { FeatureSwitch(context, container) }
    val settings by container.settings.settings.collectAsState(null)
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val words = LocalContext.current.resources
    var asking by rememberSaveable { mutableStateOf<Feature?>(null) }
    val s = settings ?: return
    val hide = { f: Feature ->
        scope.launch {
            val done = switch.hide(f)
            messages.show(words.getString(if (done) R.string.feat_hidden else R.string.feat_not_now, words.getString(f.texts.first)))
        }
        Unit
    }
    SettingsPage(stringResource(R.string.feat_title), "features_screen", onBack) {
        Text(stringResource(R.string.feat_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        GROUPS.forEach { (title, features) ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.cardTitle, color = Ink, modifier = Modifier.padding(horizontal = 4.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    // A page that is hidden has no line on Today either.
                    val gone = setOfNotNull(Feature.TODAY_MEALS.takeIf { Feature.MEALS in s.hidden }, Feature.TODAY_RUN.takeIf { Feature.RUNNING in s.hidden }, Feature.WORKOUTS.takeIf { Feature.RUNNING in s.hidden })
                    (features - gone).forEach { f ->
                        val (name, sub, off) = f.texts
                        SwitchRow(stringResource(name), stringResource(sub), f !in s.hidden, "feature_${f.name}") { on ->
                            when {
                                on -> scope.launch {
                                    switch.show(f)
                                    if (off != null && f != Feature.QR_TASK && f != Feature.RUNNING) messages.show(words.getString(R.string.feat_back, words.getString(name)))
                                }
                                off != null -> asking = f
                                else -> hide(f)
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.feat_always), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.padding(bottom = 24.dp))
    }
    asking?.let { f ->
        val (name, _, off) = f.texts
        AlertDialog(
            { asking = null }, title = { Text(stringResource(R.string.feat_ask, stringResource(name))) },
            text = { Text(stringResource(off!!) + " " + stringResource(R.string.feat_keeps), modifier = Modifier.testTag("feature_what")) },
            confirmButton = { TextButton({ asking = null; hide(f) }, Modifier.testTag("feature_yes")) { Text(stringResource(R.string.feat_yes), color = Area.GAMING.strong) } },
            dismissButton = { TextButton({ asking = null }, Modifier.testTag("feature_no")) { Text(stringResource(R.string.wake_cancel), color = InkSecondary) } },
        )
    }
}
