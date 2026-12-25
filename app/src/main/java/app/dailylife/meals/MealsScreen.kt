package app.dailylife.meals

import app.dailylife.ui.nav.Routes
import app.dailylife.ui.motion.growsInto
import java.time.LocalTime
import java.time.Duration
import app.dailylife.ui.theme.thin
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.Good
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.AccentSoft
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherLightbulb
import app.dailylife.ui.nav.FeatherFood
import app.dailylife.ui.nav.FeatherFile
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.components.TabPage
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.ProgressRing
import app.dailylife.ui.components.OpenRow
import app.dailylife.ui.components.EmptyCard
import app.dailylife.me.duration
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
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
fun MealsScreen(vm: MealsViewModel, onAdvice: () -> Unit, onFiles: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { vm.tick(); delay(10_000) } } }
    val kept by vm.book.collectAsState()
    val now by vm.today.collectAsState()
    val time by vm.time.collectAsState()
    val book = kept
    val today = now
    TabPage(
        stringResource(R.string.meals_title), "meals_screen", if (book != null && today != null && book.hasPlan) time?.let { nextLine(book, today, it) } else null, "meals_next_line",
        actions = { if (book?.hasPlan == true) RoundButton(FeatherFile, stringResource(R.string.meals_files), "meals_files", onClick = onFiles) },
    ) {
        if (book == null || today == null) return@TabPage
        val date = vm.shownDay() ?: today
        val plan = book.planFor(date)?.plan
        val day = book.day(date)
        if (plan == null || day == null) {
            NoPlan(vm)
            return@TabPage
        }
        Week(book, today, date, Modifier.appearIn(0)) { vm.picked.value = it.takeIf { d -> d < today } }
        DateBar(date, today, minOf(book.firstDay ?: today, today.minusDays(BACK_DAYS)), stringResource(R.string.meals_count, book.eaten(date), plan.meals.size)) {
            vm.picked.value = it.takeIf { d -> d < today }
        }
        val next = if (date == today) time?.let { book.next(today, it) }?.id else null
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            plan.meals.forEachIndexed { i, m ->
                key(date, m.id) { MealCard(m, day, m.id == next, { vm.choose(date, m.id, it) }, { vm.toggleEaten(date, m.id) }, Modifier.appearIn(i + 1)) }
            }
        }
        if (plan.advice.isNotEmpty() || plan.notes.isNotEmpty() || plan.picture != null) AppCard(Modifier.fillMaxWidth(), RowShapeA) {
            OpenRow(
                FeatherLightbulb, Area.AMBER, stringResource(R.string.meals_advice), if (plan.advice.isNotEmpty()) "${day.ticked.size}/${plan.advice.size}" else "",
                "meals_advice", last = true, modifier = Modifier.growsInto(Routes.MEALS_ADVICE), onClick = onAdvice,
            )
        }
    }
}

/** "Next: Lunch in 40 min". */
@Composable
private fun nextLine(book: MealBook, today: LocalDate, time: LocalTime): String {
    val next = book.next(today, time) ?: return stringResource(R.string.meals_all_eaten)
    val minutes = Duration.between(time, next.time).toMinutes().toInt() + 1
    return if (time > next.time.plusHours(1) && next.time < LocalTime.of(23, 0)) stringResource(R.string.meals_late_line, next.name.shown())
    else if (time >= next.time) stringResource(R.string.meals_now_line, next.name.shown()) else stringResource(R.string.meals_next_line, next.name.shown(), duration(minutes))
}

private const val BACK_DAYS = 60L

@Composable
private fun NoPlan(vm: MealsViewModel) {
    val file by vm.file.collectAsState()
    val add = rememberAddFile(vm)
    EmptyCard(FeatherFood, stringResource(R.string.meals_none), stringResource(R.string.meals_no_plan), "meals_none", Modifier.appearIn(0)) {
        PrimaryPill(stringResource(R.string.meals_add_plan), add, Modifier.fillMaxWidth().testTag("meals_add_plan"), icon = FeatherPlus, enabled = file != MealsFile.Busy)
        FileResult(file)
    }
}

@Composable
private fun DateBar(date: LocalDate, today: LocalDate, first: LocalDate, count: String, onPick: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Arrow(FeatherChevronLeft, stringResource(R.string.meals_day_before), date > first, "meals_before") { onPick(date.minusDays(1)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(dayName(date, today), style = MaterialTheme.typography.cardTitle, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.testTag("meals_date"))
            Text(count, style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag("meals_day_count"))
        }
        Arrow(FeatherChevronRight, stringResource(R.string.meals_day_after), date < today, "meals_after") { onPick(date.plusDays(1)) }
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, enabled = enabled, role = Role.Button, focusShape = CircleShape).size(48.dp).alpha(if (enabled) 1f else 0.3f).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Ink) }
}

/** One meal. A tap on it shows the options; the choice stays in sight. The circle at its end ticks it. */
@Composable
private fun MealCard(meal: Meal, day: MealDay, next: Boolean, onChoose: (Int) -> Unit, onEaten: () -> Unit, modifier: Modifier = Modifier) {
    val choice = day.chosen[meal.id]
    val eaten = meal.id in day.eaten
    var open by rememberSaveable { mutableStateOf(false) }
    val motion = LocalMotion.current
    AppCard(modifier.fillMaxWidth().then(if (motion.reduced) Modifier else Modifier.animateContentSize(tween(motion.screen))).testTag("meal_${meal.id}"), RowShapeA) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap({ open = !open }, role = Role.Button, focusShape = RowShapeA).heightIn(min = 76.dp).padding(start = 20.dp, top = 14.dp, bottom = 14.dp)
                    .testTag("meal_open_${meal.id}"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(meal.time.format(Clock24), style = MaterialTheme.typography.thin(26, 300), color = if (next) AccentText else if (eaten) InkMuted else Ink)
                Column(Modifier.weight(1f)) {
                    Text(meal.name.shown(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        if (choice == null) stringResource(R.string.meals_options, meal.options.size) else stringResource(R.string.meals_option, choice + 1),
                        style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("meal_state_${meal.id}"),
                    )
                }
            }
            val label = if (choice == null) stringResource(R.string.meals_choose) else stringResource(R.string.meals_eaten)
            Box(
                // Nothing is chosen yet, so there is nothing to tick: it opens the choice.
                Modifier.tap({ if (choice == null) open = true else onEaten() }, haptic = true, role = if (choice == null) Role.Button else Role.Checkbox, focusShape = CircleShape)
                    .semantics { contentDescription = "$label: ${meal.time}"; if (choice != null) toggleableState = ToggleableState(eaten) }
                    .size(68.dp).testTag("meal_check_${meal.id}"),
                contentAlignment = Alignment.Center,
            ) { CheckCircle(eaten, Good, Surface, if (next) Accent else InkMuted, Modifier.graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }) }
        }
        if (open || choice != null) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            meal.options.forEachIndexed { i, text -> if (open || i == choice && !eaten) Option(meal.id, i, text, i == choice) { onChoose(i) } }
            if (choice != null && (open || next)) {
                if (eaten) SecondaryPill(stringResource(R.string.meals_not_eaten), Area.SLATE, onEaten, Modifier.fillMaxWidth().testTag("meal_eaten_${meal.id}"), haptic = true)
                else PrimaryPill(stringResource(R.string.meals_eaten), onEaten, Modifier.fillMaxWidth().testTag("meal_eaten_${meal.id}"), icon = FeatherCheck, haptic = true)
            }
        }
    }
}

@Composable
private fun Option(meal: String, index: Int, text: String, chosen: Boolean, onChoose: () -> Unit) {
    val foods = Foods.of(text)
    val style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)
    Column(
        Modifier.tap(onChoose, haptic = true, role = Role.RadioButton, focusShape = RoundedCornerShape(16.dp)).semantics { selected = chosen }
            .fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (chosen) AccentSoft else Inset).padding(16.dp).testTag("option_${meal}_$index"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.meals_option, index + 1), style = MaterialTheme.typography.labelLarge,
            color = if (chosen) AccentText else InkSecondary,
        )
        foods.dish?.let { Text("$it:", style = style.copy(fontWeight = FontWeight.SemiBold), color = Ink, modifier = Modifier.fillMaxWidth()) }
        // Every word is the plan's own: the text is only cut into lines.
        foods.items.forEach { Text(it.joinToString(Foods.OR), style = style, color = Ink, modifier = Modifier.fillMaxWidth()) }
    }
}

/** The last seven days as rings; a tap opens that day. */
@Composable
private fun Week(book: MealBook, today: LocalDate, shown: LocalDate, modifier: Modifier, onPick: (LocalDate) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    AppCard(modifier.fillMaxWidth().testTag("meals_week")) {
        Column(Modifier.padding(vertical = 18.dp, horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth()) {
                book.lastSeven(today).forEach { d ->
                    val all = book.planFor(d)?.plan?.meals?.size ?: 0
                    val n = book.eaten(d)
                    val label = "${dayName(d, today)}: ${stringResource(R.string.meals_count, n, all)}"
                    Column(
                        Modifier.weight(1f).tap({ onPick(d) }, role = Role.Button).testTag("week_$d").clearAndSetSemantics { contentDescription = label },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                            color = if (d == shown) AccentText else InkSecondary, fontWeight = if (d == shown) FontWeight.Bold else null,
                        )
                        ProgressRing(if (all > 0) n.toFloat() / all else 0f, Area.GROW, 38.dp, 4.dp, track = if (d == shown) AccentSoft else ProgressTrack, arc = if (n == all) Good else Accent) {
                            Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = Ink)
                        }
                    }
                }
            }
            Text(
                stringResource(R.string.meals_row, book.fullDaysInRow(today)), style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                modifier = Modifier.padding(horizontal = 8.dp).testTag("meals_row"),
            )
        }
    }
}
