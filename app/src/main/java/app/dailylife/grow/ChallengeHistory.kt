package app.dailylife.grow

import androidx.compose.runtime.key
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.appearIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.ui.EmptyState
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Past challenges, newest first, as given (the view model keeps it to the last 60 days). */
@Composable
fun ChallengeHistory(entries: List<ChallengeEntry>) {
    Column(Modifier.fillMaxWidth().testTag("history"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.history_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        if (entries.isEmpty()) {
            EmptyState(
                FeatherStar, stringResource(R.string.empty_history_title), stringResource(R.string.empty_history_hint), tag = "history_empty",
            )
        }
        val format = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        entries.forEachIndexed { i, e -> key(e.date) {
            Row(
                Modifier.appearIn(i).slideInPlace().fillMaxWidth().padding(horizontal = 4.dp).testTag("history_item"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(e.date.format(format), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Text(e.text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(
                    stringResource(if (e.done) R.string.history_done else R.string.history_not_done),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (e.done) Slate else TextDisabled,
                )
            }
        } }
    }
}
