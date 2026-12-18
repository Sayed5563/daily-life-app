package app.dailylife.me

import app.dailylife.ui.motion.AnimatedCount
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.pillContentColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.stats.Habit
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.theme.FeatureShape
import app.dailylife.ui.theme.HeroShadow
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.HeatEmpty
import app.dailylife.ui.theme.HeatMid
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The colour of a Stats heat level: 3 is Slate, 0 is the empty cell. */
internal fun heatColor(level: Int): Color = when (level) {
    3 -> Slate
    2 -> HeatMid
    1 -> TabSelected
    else -> HeatEmpty
}

@Composable
private fun habitName(h: Habit) = stringResource(
    when (h) {
        Habit.PRAYERS -> R.string.habit_prayers
        Habit.READING -> R.string.habit_reading
        Habit.CHALLENGE -> R.string.habit_challenge
        Habit.SKILLS -> R.string.habit_skills
    },
)

/** The month grid with habit chips (each with its streak), month arrows and a legend. */
@Composable
internal fun HeatMap(u: MeUi, vm: MeViewModel) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    Column(
        Modifier.fillMaxWidth().floatingCard(FeatureShape, HeroShadow).padding(20.dp).testTag("heat_map"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ArrowButton(FeatherChevronLeft, R.string.me_prev_month, "heat_prev", enabled = true, onClick = vm::previousMonth)
            Text(
                u.month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                style = MaterialTheme.typography.titleMedium, color = TextPrimary, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("heat_month"),
            )
            ArrowButton(FeatherChevronRight, R.string.me_next_month, "heat_next", enabled = !u.isCurrentMonth, onClick = vm::nextMonth)
        }
        val streak = u.streaks[u.habit] ?: 0
        if (streak > 0) {
            AnimatedCount(streak) { shown ->
                Text(
                    "🔥 " + pluralStringResource(R.plurals.me_streak, shown, shown),
                    style = MaterialTheme.typography.labelMedium, color = TextSecondary,
                    modifier = Modifier.testTag("heat_streak"),
                )
            }
        }
        PillSelector(
            options = Habit.entries, selected = u.habit, onSelect = vm::chooseHabit,
            pillColor = Slate, cornerRadius = 50.dp, trackColor = ProgressTrack, tag = { "heat_chip_${it.name}" },
        ) { h, selected -> HabitChip(h, selected, u.streaks[h] ?: 0) }
        Grid(u, locale)
        Legend()
    }
}

@Composable
private fun ArrowButton(icon: ImageVector, label: Int, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, enabled = enabled, focusShape = CircleShape).size(40.dp).clip(CircleShape).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = if (enabled) TextPrimary else TextDisabled)
    }
}

@Composable
private fun HabitChip(h: Habit, selected: Boolean, streak: Int) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(habitName(h), style = MaterialTheme.typography.labelMedium, color = pillContentColor(selected, Surface, TextSecondary))
        if (streak > 0) {
            AnimatedCount(streak) { shown ->
                Text(
                    shown.toString(), style = MaterialTheme.typography.labelSmall, color = pillContentColor(selected, Slate, Surface),
                    modifier = Modifier.clip(CircleShape).background(pillContentColor(selected, Surface, HeatMid)).padding(horizontal = 6.dp)
                        .testTag("streak_${h.name}"),
                )
            }
        }
    }
}

@Composable
private fun Grid(u: MeUi, locale: Locale) {
    val first = u.month.atDay(1)
    val lead = first.dayOfWeek.value - 1 // Monday first
    val days = u.month.lengthOfMonth()
    val rows = (lead + days + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall, color = TextSecondary,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(rows) { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { c ->
                    val day = r * 7 + c - lead + 1
                    val date = if (day in 1..days) u.month.atDay(day) else null
                    if (date == null) {
                        Box(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        val level = u.cells[date] ?: 0
                        val future = date.isAfter(u.today)
                        val desc = stringResource(R.string.me_heat_cell, date.toString(), level)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (future) HeatEmpty else heatColor(level))
                                .let { if (date == u.today) it.border(2.dp, Slate, RoundedCornerShape(8.dp)) else it }
                                .semantics { contentDescription = desc; stateDescription = level.toString() }
                                .testTag("heat_cell_$date"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend() {
    Row(
        Modifier.fillMaxWidth().testTag("heat_legend"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.me_legend_less), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        (0..3).forEach { level -> Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(heatColor(level))) }
        Text(stringResource(R.string.me_legend_more), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
