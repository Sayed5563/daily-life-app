package app.dailylife.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.core.stats.WeekNumbers
import app.dailylife.core.stats.WeekReview
import app.dailylife.run.kmText
import app.dailylife.run.runsCount
import app.dailylife.me.settings.SettingsPage
import app.dailylife.today.MorningRow
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.ProgressRing
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.StatTile
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.growsInto
import app.dailylife.ui.motion.rememberCount
import app.dailylife.ui.nav.FeatherAlarm
import app.dailylife.ui.nav.FeatherCalendarCheck
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherFood
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherRun
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.heroNumber
import app.dailylife.wake.WakeTime
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** One week beside the week before. [back]: how many weeks ago. */
@OptIn(ExperimentalCoroutinesApi::class)
class WeekViewModel(private val container: AppContainer) : ViewModel() {
    val back = MutableStateFlow(0)

    val week: StateFlow<WeekReview?> = combine(back, container.settings.settings.map { it.place?.zone ?: container.clock.zone }.distinctUntilChanged()) { b, z -> b to z }
        .flatMapLatest { (back, zone) ->
            val today = LocalDate.now(container.clock.withZone(zone))
            val monday = WeekReview.mondayOf(today).minusWeeks(back.toLong())
            combine(
                container.logs.logs(monday.minusWeeks(1), monday.plusDays(6)), container.runs.runs, container.meals.book, container.wake.settings.history,
            ) { logs, runs, meals, wake -> WeekReview.of(monday, today, logs.prayers, runs, meals, wake, zone) }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun older() { if (back.value < WEEKS) back.value++ }
    fun newer() { if (back.value > 0) back.value-- }

    companion object { const val WEEKS = 52 }
}

/** More, fewer or the same as the week before; null when there is nothing to compare with. */
@Composable
private fun versus(diff: Int?): String? = when {
    diff == null -> null
    diff > 0 -> stringResource(R.string.wk_more, "$diff")
    diff < 0 -> stringResource(R.string.wk_fewer, "${-diff}")
    else -> stringResource(R.string.wk_same)
}

@Composable
fun WeekScreen(vm: WeekViewModel, onBack: () -> Unit) {
    val week by vm.week.collectAsState()
    val back by vm.back.collectAsState()
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0])
    SettingsPage(stringResource(R.string.wk_title), "week_screen", onBack) {
        val w = week ?: return@SettingsPage
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(FeatherChevronLeft, stringResource(R.string.wk_older), "week_older", onClick = vm::older)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${w.monday.format(dayMonth)} – ${w.monday.plusDays(6).format(dayMonth)}", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.testTag("week_range"))
                    if (w.now.last < w.monday.plusDays(6)) Text(stringResource(R.string.wk_so_far), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, textAlign = TextAlign.Center)
                }
                if (back > 0) RoundButton(FeatherChevronRight, stringResource(R.string.wk_newer), "week_newer", onClick = vm::newer)
                else androidx.compose.foundation.layout.Spacer(Modifier.size(48.dp))
            }
            if (w.now.isEmpty) EmptyCard(FeatherCalendarCheck, stringResource(R.string.wk_none), stringResource(R.string.wk_none_sub), "week_none") else Numbers(w.now, w.before)
        }
    }
}

@Composable
private fun Numbers(n: WeekNumbers, b: WeekNumbers?) {
    HeroCard(Area.PRAYER, Modifier.fillMaxWidth().appearIn(0).testTag("wk_prayers")) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.me_hero_title), style = MaterialTheme.typography.labelLarge, color = PrayerPale)
                Text(stringResource(R.string.tile_prayers_value, rememberCount(n.prayers), n.prayersOf), style = MaterialTheme.typography.heroNumber, color = OnHero)
                versus(b?.let { n.prayers - it.prayers })?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = PrayerPale, modifier = Modifier.testTag("wk_prayers_vs")) }
            }
            ProgressRing(n.prayers.toFloat() / n.prayersOf.coerceAtLeast(1), Area.PRAYER, 88.dp, 9.dp, track = OnHeroSoft, arc = OnHero) {
                Icon(FeatherMoon, null, tint = OnHero, modifier = Modifier.size(28.dp))
            }
        }
    }
    val meals = shows(Feature.MEALS) && n.mealsOf > 0
    val runs = shows(Feature.RUNNING)
    if (runs || meals) Row(Modifier.height(IntrinsicSize.Min).appearIn(1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (runs) StatTile(
            FeatherRun, Area.PRAYER, stringResource(R.string.tab_run), if (n.km > 0) stringResource(R.string.run_km, kmText(n.km)) else runsCount(n.runs), null,
            Modifier.weight(1f).fillMaxHeight(), tag = "wk_runs",
            extra = listOfNotNull(
                if (n.km > 0) runsCount(n.runs) else duration(n.runMinutes).takeIf { n.runMinutes > 0 },
                if (b == null) null else if (n.km > 0 || b.km > 0) kmDiff(n.km - b.km) else versus(n.runs - b.runs),
            ).joinToString("\n").ifEmpty { null },
        )
        if (meals) StatTile(
            FeatherFood, Area.PRAYER, stringResource(R.string.tab_meals), stringResource(R.string.tile_prayers_value, n.meals, n.mealsOf), n.meals.toFloat() / n.mealsOf,
            Modifier.weight(1f).fillMaxHeight(), tag = "wk_meals", extra = versus(b?.takeIf { it.mealsOf > 0 }?.let { n.meals - it.meals }),
        )
    }
    AppCard(Modifier.fillMaxWidth().appearIn(2).testTag("wk_wake")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val up = n.upAt
            Line(
                FeatherAlarm, stringResource(R.string.wk_up), up?.format(WakeTime) ?: "—",
                if (up == null) stringResource(R.string.wk_up_none)
                else b?.upAt?.let { was ->
                    val minutes = Duration.between(was, up).toMinutes().toInt()
                    when {
                        minutes < 0 -> pluralStringResource(R.plurals.wk_earlier, -minutes, -minutes)
                        minutes > 0 -> pluralStringResource(R.plurals.wk_later, minutes, minutes)
                        else -> stringResource(R.string.wk_same)
                    }
                } ?: stringResource(R.string.wk_up_sub),
            )
            Line(FeatherMoon, stringResource(R.string.wk_snoozes), "${n.snoozes}", versus(b?.let { n.snoozes - it.snoozes }))
        }
    }
    if (b == null) Text(stringResource(R.string.wk_first), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
}

@Composable
private fun kmDiff(km: Double): String = when ((km * 10).roundToInt()) {
    0 -> stringResource(R.string.wk_same)
    in 1..Int.MAX_VALUE -> stringResource(R.string.wk_more, stringResource(R.string.run_km, kmText(km)))
    else -> stringResource(R.string.wk_fewer, stringResource(R.string.run_km, kmText(-km)))
}

@Composable
private fun Line(icon: ImageVector, title: String, value: String, sub: String?) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        app.dailylife.ui.components.IconCircle(icon, Area.PRAYER, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        Text(value, style = MaterialTheme.typography.titleLarge, color = Ink, modifier = Modifier.widthIn(min = 32.dp), textAlign = TextAlign.End)
    }

/** On Today, on Sundays: the week is over, and here is how it went. */
@Composable
fun WeekRow(vm: WeekViewModel, onOpen: () -> Unit) {
    val n = vm.week.collectAsState().value?.now ?: return
    if (n.isEmpty) return
    val runs = stringResource(R.string.wk_card_runs, runsCount(n.runs))
    val text = listOfNotNull(stringResource(R.string.wk_card_prayers, "${n.prayers}", "${n.prayersOf}"), runs.takeIf { n.runs > 0 && shows(Feature.RUNNING) }).joinToString(" · ")
    AppCard(Modifier.growsInto(Routes.WEEK).fillMaxWidth().testTag("week_card")) {
        MorningRow(FeatherCalendarCheck, Area.PRAYER, stringResource(R.string.wk_title), text, "week_row", "week_row_text", onOpen)
    }
}
