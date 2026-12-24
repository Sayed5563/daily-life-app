package app.dailylife.meals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.dailylife.R
import app.dailylife.core.meals.Foods
import app.dailylife.core.meals.Meal
import app.dailylife.core.meals.MealBook
import app.dailylife.core.meals.MealDay
import app.dailylife.me.settings.SettingsPage
import app.dailylife.today.CheckCircle
import app.dailylife.today.Clock24
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.cardTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.coroutines.delay

/** The day the pages show: the picked one, or today. */
@Composable
internal fun MealsViewModel.shownDay(): LocalDate? = picked.collectAsState().value ?: today.collectAsState().value

@Composable
internal fun dayName(date: LocalDate, today: LocalDate?): String {
    val text = date.format(DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0]))
    return if (date == today) stringResource(R.string.meals_today, text) else text
}

/** One day of the plan: what to choose from, what was eaten, and how the week went. */
@Composable
fun MealsScreen(vm: MealsViewModel, onAdvice: () -> Unit, onFiles: () -> Unit, onBack: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { vm.tick(); delay(10_000) } } }
    val kept by vm.book.collectAsState()
    val now by vm.today.collectAsState()
    SettingsPage(stringResource(R.string.meals_title), "meals_screen", onBack) {
        val book = kept ?: return@SettingsPage
        val today = now ?: return@SettingsPage
        val date = vm.shownDay() ?: today
        val plan = book.planFor(date)?.plan
        val day = book.day(date)
        if (plan == null || day == null) {
            NoPlan(vm)
            return@SettingsPage
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            DateBar(date, today, minOf(book.firstDay ?: today, today.minusDays(BACK_DAYS))) { vm.picked.value = it.takeIf { d -> d < today } }
            Text(
                stringResource(R.string.meals_count, book.eaten(date), plan.meals.size), style = MaterialTheme.typography.bodyLarge,
                color = InkSecondary, modifier = Modifier.testTag("meals_day_count"),
            )
            plan.meals.forEach { m ->
                key(date, m.id) { MealCard(m, day, { vm.choose(date, m.id, it) }, { vm.toggleEaten(date, m.id) }) }
            }
            Week(book, today) { vm.picked.value = it.takeIf { d -> d < today } }
            if (plan.advice.isNotEmpty() || plan.notes.isNotEmpty() || plan.picture != null) {
                LinkRow(stringResource(R.string.meals_advice), "${day.ticked.size}/${plan.advice.size}".takeIf { plan.advice.isNotEmpty() }, "meals_advice", onAdvice)
            }
            LinkRow(stringResource(R.string.meals_files), null, "meals_files", onFiles)
        }
    }
}

private const val BACK_DAYS = 60L

@Composable
private fun NoPlan(vm: MealsViewModel) {
    val file by vm.file.collectAsState()
    val add = rememberAddFile(vm)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.meals_no_plan), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        PrimaryPill(stringResource(R.string.meals_add_plan), add, Modifier.fillMaxWidth().testTag("meals_add_plan"), enabled = file != MealsFile.Busy)
        FileResult(file)
    }
}

@Composable
private fun DateBar(date: LocalDate, today: LocalDate, first: LocalDate, onPick: (LocalDate) -> Unit) {
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Arrow(FeatherChevronLeft, stringResource(R.string.meals_day_before), date > first, "meals_before") { onPick(date.minusDays(1)) }
            Text(
                dayName(date, today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f).testTag("meals_date"),
            )
            Arrow(FeatherChevronRight, stringResource(R.string.meals_day_after), date < today, "meals_after") { onPick(date.plusDays(1)) }
        }
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, enabled = enabled, role = Role.Button, focusShape = CircleShape).size(48.dp).alpha(if (enabled) 1f else 0.3f).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Ink) }
}

/** One meal. A tap on its name shows the options; the choice stays in sight. */
@Composable
private fun MealCard(meal: Meal, day: MealDay, onChoose: (Int) -> Unit, onEaten: () -> Unit) {
    val choice = day.chosen[meal.id]
    val eaten = meal.id in day.eaten
    var open by rememberSaveable { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth().testTag("meal_${meal.id}")) {
        Row(
            Modifier.tap({ open = !open }, role = Role.Button).fillMaxWidth().padding(20.dp).testTag("meal_open_${meal.id}"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CheckCircle(eaten, Area.GROW.strong, OnHero, InkMuted)
            Column(Modifier.weight(1f)) {
                Text(meal.name.shown(), style = MaterialTheme.typography.cardTitle, color = Ink)
                Text(
                    listOf(
                        meal.time.format(Clock24),
                        if (choice == null) stringResource(R.string.meals_options, meal.options.size) else stringResource(R.string.meals_option, choice + 1),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("meal_state_${meal.id}"),
                )
            }
            Text(
                stringResource(if (open) R.string.meals_close else if (choice == null) R.string.meals_choose else R.string.meals_change),
                style = MaterialTheme.typography.labelLarge, color = Area.GROW.strong,
            )
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            meal.options.forEachIndexed { i, text -> if (open || i == choice) Option(meal.id, i, text, i == choice) { onChoose(i) } }
            if (choice != null) {
                SecondaryPill(
                    stringResource(if (eaten) R.string.meals_not_eaten else R.string.meals_eaten), if (eaten) Area.SLATE else Area.GROW, onEaten,
                    Modifier.fillMaxWidth().testTag("meal_eaten_${meal.id}"), haptic = true,
                )
            }
        }
        if (open || choice != null) Box(Modifier.height(20.dp))
    }
}

@Composable
private fun Option(meal: String, index: Int, text: String, chosen: Boolean, onChoose: () -> Unit) {
    val foods = Foods.of(text)
    val style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)
    Column(
        Modifier.tap(onChoose, haptic = true, role = Role.RadioButton, focusShape = RoundedCornerShape(16.dp)).semantics { selected = chosen }
            .fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (chosen) Area.GROW.tint else Canvas).padding(16.dp).testTag("option_${meal}_$index"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.meals_option, index + 1), style = MaterialTheme.typography.labelLarge,
            color = if (chosen) Area.GROW.strong else InkSecondary,
        )
        foods.dish?.let { Text("$it:", style = style.copy(fontWeight = FontWeight.SemiBold), color = Ink, modifier = Modifier.fillMaxWidth()) }
        // Every word is the plan's own: the text is only cut into lines.
        foods.items.forEach { Text(it.joinToString(Foods.OR), style = style, color = Ink, modifier = Modifier.fillMaxWidth()) }
    }
}

/** The last seven days; a tap opens that day. */
@Composable
private fun Week(book: MealBook, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    AppCard(Modifier.fillMaxWidth().testTag("meals_week")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.meals_week), style = MaterialTheme.typography.cardTitle, color = Ink)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                book.lastSeven(today).forEach { d ->
                    val all = book.planFor(d)?.plan?.meals?.size ?: 0
                    val n = book.eaten(d)
                    val label = "${dayName(d, today)}: ${stringResource(R.string.meals_count, n, all)}"
                    Column(
                        Modifier.tap({ onPick(d) }, role = Role.Button).width(40.dp).testTag("week_$d").clearAndSetSemantics { contentDescription = label },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("$n", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        Box(Modifier.size(20.dp, 56.dp).clip(RoundedCornerShape(6.dp)).background(Area.GROW.tint), contentAlignment = Alignment.BottomCenter) {
                            if (n > 0) Box(Modifier.width(20.dp).fillMaxHeight(n.toFloat() / all).background(Area.GROW.strong))
                        }
                        Text(
                            d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                            color = if (d == today) Area.GROW.strong else InkSecondary,
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.meals_row, book.fullDaysInRow(today)), style = MaterialTheme.typography.bodyLarge, color = Ink,
                modifier = Modifier.testTag("meals_row"),
            )
        }
    }
}

@Composable
private fun LinkRow(title: String, value: String?, tag: String, onOpen: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Row(
            Modifier.tap(onOpen, role = Role.Button, focusShape = RowShapeA).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Icon(FeatherChevronRight, null, tint = InkMuted)
        }
    }
}
