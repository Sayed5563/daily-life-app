package app.dailylife.me

import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import app.dailylife.ui.motion.AnimatedCount
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.pillContentColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.heatLevel
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import app.dailylife.ui.motion.tap
import app.dailylife.core.stats.Habit
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherChevronRight
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Marks a heat-map cell with the area whose colour scale it is drawn in (read by tests). */
internal val HeatAreaKey = SemanticsPropertyKey<String>("HeatArea")
private var SemanticsPropertyReceiver.heatArea by HeatAreaKey

/** The colour scale a habit's heat map is drawn in. */
internal fun Habit.area(): Area = when (this) {
    Habit.PRAYERS -> Area.PRAYER
    Habit.READING -> Area.READING
    Habit.CHALLENGE -> Area.GROW
    Habit.SKILLS -> Area.FOCUS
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

/** The daily challenge and skills are no longer in the app; what was logged stays saved. */
internal val ShownHabits = listOf(Habit.PRAYERS, Habit.READING)

/** The month grid with habit chips (each with its streak), month arrows and a legend. */
@Composable
internal fun HeatMap(u: MeUi, vm: MeViewModel) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    AppCard(Modifier.fillMaxWidth().testTag("heat_map")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ArrowButton(FeatherChevronLeft, R.string.me_prev_month, "heat_prev", enabled = true, onClick = vm::previousMonth)
                Text(
                    u.month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                    style = MaterialTheme.typography.titleMedium, color = Ink, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("heat_month"),
                )
                ArrowButton(FeatherChevronRight, R.string.me_next_month, "heat_next", enabled = !u.isCurrentMonth, onClick = vm::nextMonth)
            }
            PillSelector(
                options = ShownHabits, selected = u.habit, onSelect = vm::chooseHabit,
                pillColor = Accent, cornerRadius = 50.dp, trackColor = Canvas, tag = { "heat_chip_${it.name}" },
            ) { h, selected -> HabitChip(h, selected, u.streaks[h] ?: 0) }
            Grid(u, locale)
            Legend(u.habit.area())
        }
    }
}

@Composable
private fun ArrowButton(icon: ImageVector, label: Int, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, enabled = enabled, focusShape = CircleShape).size(40.dp).clip(CircleShape).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = if (enabled) Ink else InkMuted)
    }
}

@Composable
private fun HabitChip(h: Habit, selected: Boolean, streak: Int) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(habitName(h), style = MaterialTheme.typography.labelMedium, color = pillContentColor(selected, OnAccent, InkSecondary))
        if (streak > 0) {
            AnimatedCount(streak) { shown ->
                Text(
                    shown.toString(), style = MaterialTheme.typography.labelSmall, color = pillContentColor(selected, Accent, OnAccent),
                    modifier = Modifier.clip(CircleShape).background(pillContentColor(selected, OnAccent, h.area().fill)).padding(horizontal = 6.dp)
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
    val motion = LocalMotion.current
    // One clock for the first showing: the squares fade in one after another, all within 380 ms.
    val opening = remember { Animatable(if (motion.staggers) 0f else OPEN_MS) }
    LaunchedEffect(Unit) { opening.animateTo(OPEN_MS, tween(OPEN_MS.toInt(), easing = LinearEasing)) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach { d ->
                Text(
                    d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall, color = InkSecondary,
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
                        val area = u.habit.area()
                        val desc = stringResource(R.string.me_heat_cell, date.toString(), level)
                        val shown = if (future) 0 else level
                        val colour by animateColorAsState(area.heatLevel(shown), motion.tween(Motion.SCREEN), label = "heat")
                        val pop = rememberPop(shown, u.month to u.habit)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f)
                                .graphicsLayer {
                                    alpha = ((opening.value - (day - 1) * OPEN_STEP_MS) / OPEN_FADE_MS).coerceIn(0f, 1f)
                                    scaleX = pop.value
                                    scaleY = pop.value
                                }
                                .clip(RoundedCornerShape(8.dp)).drawBehind { drawRect(colour) }
                                .let { if (date == u.today) it.border(2.dp, Ink, RoundedCornerShape(8.dp)) else it }
                                .semantics { contentDescription = desc; stateDescription = level.toString(); heatArea = area.name }
                                .testTag("heat_cell_$date"),
                        )
                    }
                }
            }
        }
    }
}

private const val OPEN_MS = 380f
private const val OPEN_STEP_MS = 8f
private const val OPEN_FADE_MS = 130f

/** A small pop when a square gains colour while it is on show; a new month or habit ([scope]) starts quietly. */
@Composable
private fun rememberPop(level: Int, scope: Any): Animatable<Float, AnimationVector1D> {
    val motion = LocalMotion.current
    val pop = remember { Animatable(1f) }
    val last = remember(scope) { intArrayOf(level) }
    LaunchedEffect(level, scope) {
        val grew = level > last[0]
        last[0] = level
        if (grew && !motion.reduced) {
            pop.snapTo(0.8f)
            pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 700f))
        } else {
            pop.snapTo(1f)
        }
    }
    return pop
}

@Composable
private fun Legend(area: Area) {
    Row(
        Modifier.fillMaxWidth().testTag("heat_legend"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.me_legend_less), style = MaterialTheme.typography.labelSmall, color = InkSecondary)
        (0..3).forEach { level -> Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(area.heatLevel(level))) }
        Text(stringResource(R.string.me_legend_more), style = MaterialTheme.typography.labelSmall, color = InkSecondary)
    }
}
