package app.dailylife.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.learn.LearnBadge
import app.dailylife.programme.HistoryItem
import app.dailylife.programme.MiniMedal
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.programme.isArabic
import app.dailylife.programme.levelLabel
import app.dailylife.programme.medalDate
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.cardTitle

/** The Badges card: one medal per earned run (name, level, date), then one per finished Learn path, an empty line if none at all, and the way to the history. */
@Composable
fun BadgesCard(vm: ProgrammesViewModel, learnBadges: List<LearnBadge>, onOpenHistory: () -> Unit) {
    val history by vm.history.collectAsState()
    val earned = history.filter { it.earned }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.me_badges_title), style = MaterialTheme.typography.cardTitle, color = Ink,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        AppCard(Modifier.fillMaxWidth().testTag("badges"), RowShapeA) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (earned.isEmpty() && learnBadges.isEmpty()) {
                    Text(stringResource(R.string.me_badges_empty), fontSize = 15.sp, color = InkSecondary, modifier = Modifier.testTag("badges_empty"))
                } else {
                    earned.forEach { BadgeRow(it) }
                    learnBadges.forEach { LearnBadgeRow(it) }
                }
                Row(
                    Modifier.fillMaxWidth().tap(onOpenHistory).testTag("badges_all"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        stringResource(R.string.me_badges_all), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(FeatherChevronRight, null, tint = InkMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgeRow(item: HistoryItem) {
    val p = item.run.programme
    val arabic = isArabic()
    Row(
        Modifier.fillMaxWidth().testTag("badge_${item.run.id}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MiniMedal(p.areaOf(), size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.badgeName.of(arabic), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.testTag("badge_name_${item.run.id}"))
            Text(
                stringResource(R.string.programme_meta, stringResource(levelLabel(item.run.level)), medalDate(item.endDate)),
                fontSize = 13.sp, color = InkSecondary, modifier = Modifier.testTag("badge_meta_${item.run.id}"),
            )
        }
    }
}

@Composable
private fun LearnBadgeRow(badge: LearnBadge) {
    Row(
        Modifier.fillMaxWidth().testTag("learn_badge_${badge.pathId}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MiniMedal(badge.area, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                badge.title.of(isArabic()), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink,
                modifier = Modifier.testTag("learn_badge_name_${badge.pathId}"),
            )
            Text(
                stringResource(R.string.learn_badge_meta, medalDate(badge.date)),
                fontSize = 13.sp, color = InkSecondary, modifier = Modifier.testTag("learn_badge_meta_${badge.pathId}"),
            )
        }
    }
}
