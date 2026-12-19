package app.dailylife.programme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.iconOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A round medal in the programme's area colour. */
@Composable
fun MiniMedal(area: Area, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(modifier.size(size).background(area.strong, CircleShape), contentAlignment = Alignment.Center) {
        Icon(FeatherStar, null, tint = OnHero, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
internal fun medalDate(date: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
}

/**
 * Every finished or stopped run, newest first. A finished run opens its Finished screen, a stopped one its page.
 * [onOpen] gets the run id and whether it finished.
 */
@Composable
fun HistoryScreen(vm: ProgrammesViewModel, onBack: () -> Unit, onOpen: (runId: String, finished: Boolean) -> Unit) {
    val items by vm.history.collectAsState()
    SettingsPage(stringResource(R.string.programme_history_title), "history_screen", onBack) {
        if (items.isEmpty()) {
            Text(stringResource(R.string.programme_history_empty), fontSize = 15.sp, color = InkSecondary, modifier = Modifier.testTag("history_empty"))
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEach { item -> HistoryRow(item) { onOpen(item.run.id, item.run.state == RunState.FINISHED) } }
            }
        }
    }
}

@Composable
private fun HistoryRow(item: HistoryItem, onClick: () -> Unit) {
    val run = item.run
    val p = run.programme
    val area = p.areaOf()
    val arabic = isArabic()
    val summary = when {
        run.state == RunState.FINISHED -> stringResource(R.string.programme_history_finished, item.doneCount, p.days)
        (run.stoppedDay ?: 0) < 1 -> stringResource(R.string.programme_history_stopped_early)
        else -> stringResource(R.string.programme_history_stopped, run.stoppedDay ?: 0, item.doneCount)
    }
    AppCard(Modifier.fillMaxWidth().tap(onClick).testTag("history_row_${run.id}"), RowShapeA) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (item.earned) MiniMedal(area) else IconCircle(p.iconOf(), area, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.title.of(arabic), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    stringResource(R.string.programme_meta, stringResource(levelLabel(run.level)), medalDate(item.endDate)),
                    fontSize = 13.sp, color = InkSecondary,
                )
                Text(summary, fontSize = 13.sp, color = InkSecondary, modifier = Modifier.testTag("history_summary_${run.id}"))
                if (item.earned) {
                    Text(p.badgeName.of(arabic), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = area.strong)
                }
            }
        }
    }
}
