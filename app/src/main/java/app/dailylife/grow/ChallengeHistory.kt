package app.dailylife.grow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.ui.EmptyState
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.cardTitle
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Past challenges, newest first, as given (the view model keeps it to the last 60 days). */
@Composable
fun ChallengeHistory(entries: List<ChallengeEntry>) {
    Column(Modifier.fillMaxWidth().testTag("history"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.history_title), style = MaterialTheme.typography.cardTitle, color = Ink)
        if (entries.isEmpty()) {
            EmptyState(
                FeatherStar, stringResource(R.string.empty_history_title), stringResource(R.string.empty_history_hint), tag = "history_empty", area = Area.GROW,
            )
        }
        val format = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        entries.forEachIndexed { i, e -> key(e.date) {
            AppCard(Modifier.appearIn(i).slideInPlace().fillMaxWidth().testTag("history_item"), RowShapeA) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (e.done) IconCircle(FeatherCheck, Area.GROW, 36.dp) else IconCircle(FeatherX, Area.SLATE, 36.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(e.text, style = MaterialTheme.typography.titleMedium, color = Ink)
                        if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                        Text(
                            "${e.date.format(format)} · " + stringResource(if (e.done) R.string.history_done else R.string.history_not_done),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (e.done) Area.GROW.strong else InkMuted,
                        )
                    }
                }
            }
        } }
    }
}
