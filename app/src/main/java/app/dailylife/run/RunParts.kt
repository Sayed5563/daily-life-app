package app.dailylife.run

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.cardTitle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.coroutines.delay

@Composable
internal fun rememberRunWords(): RunWords {
    val resources = LocalContext.current.resources
    return remember(resources) { RunWords(resources) }
}

/** Keeps "today" right while the page is open. */
@Composable
internal fun RunTicker(vm: RunViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.tick()
                delay(30_000)
            }
        }
    }
}

/** "Today", "Tomorrow", or the day itself. */
@Composable
internal fun runDay(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.wake_today)
    today.plusDays(1) -> stringResource(R.string.wake_tomorrow)
    else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0]))
}

@Composable
internal fun RunCard(title: String?, tag: String, content: @Composable () -> Unit) {
    AppCard(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.cardTitle, color = Ink)
            content()
        }
    }
}

@Composable
internal fun RunLink(text: String, tag: String, value: String = "", onClick: () -> Unit) {
    Row(
        Modifier.tap(onClick, role = Role.Button).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        Icon(FeatherChevronRight, null, tint = InkMuted, modifier = Modifier.size(18.dp))
    }
}

/** One of several to choose from, on the page itself. */
@Composable
internal fun RunChip(text: String, on: Boolean, tag: String, modifier: Modifier = Modifier, spoken: String = text, onClick: () -> Unit) {
    Box(
        modifier.tap(onClick, role = Role.RadioButton, focusShape = CircleShape).clip(CircleShape).background(if (on) Accent else Surface)
            .semantics { selected = on; contentDescription = spoken }.testTag(tag).padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (on) OnAccent else InkSecondary, maxLines = 1)
    }
}

@Composable
internal fun RunDays(chosen: Set<DayOfWeek>, onChange: (DayOfWeek) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in chosen
            val full = d.getDisplayName(TextStyle.FULL, locale)
            Box(
                Modifier.tap({ onChange(d) }, role = Role.Checkbox, focusShape = CircleShape).size(44.dp).clip(CircleShape).background(if (on) Accent else Surface)
                    .semantics { contentDescription = full; selected = on }.testTag("run_day_${d.value}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge, color = if (on) OnAccent else InkSecondary)
            }
        }
    }
}

/** The two halves of a line, such as a name and its number. */
@Composable
internal fun RunNumber(value: String, name: String, modifier: Modifier = Modifier, tag: String = "") {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.testTag(tag))
        Text(name, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
    }
}

@Composable
internal fun runsCount(n: Int): String = pluralStringResource(R.plurals.run_count, n, "$n")
