package app.dailylife.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.wake.WakeAlarms
import app.dailylife.wake.WakeTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle

/** The next alarm, the meals and the run, in one card. */
@Composable
internal fun MorningCard(
    now: LocalDateTime, alarm: @Composable (LocalDate) -> Unit, meals: @Composable (LocalDateTime) -> Unit, run: @Composable () -> Unit, modifier: Modifier = Modifier,
) {
    AppCard(modifier.fillMaxWidth().testTag("morning")) {
        alarm(now.toLocalDate())
        Divider()
        meals(now)
        Divider()
        run()
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().padding(start = 78.dp).height(1.dp).background(Canvas))

/** One line of the card, which opens its page. */
@Composable
internal fun MorningRow(icon: ImageVector, area: Area, title: String, text: String, tag: String, textTag: String, onOpen: () -> Unit) {
    Row(
        Modifier.tap(onOpen, role = Role.Button).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconCircle(icon, area, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag(textTag))
        }
        Icon(FeatherChevronRight, null, tint = InkMuted)
    }
}

/** When the next alarm rings. */
@Composable
fun MorningAlarm(wake: WakeAlarms, today: LocalDate, onOpen: () -> Unit) {
    val alarms by wake.alarms.collectAsState()
    val next = alarms.mapNotNull { a -> wake.due(a)?.let { a to it } }.minByOrNull { it.second }
    val text = if (next == null) stringResource(R.string.wake_none_set) else {
        val at = next.second.atZone(ZoneId.systemDefault())
        val day = when (at.toLocalDate()) {
            today -> stringResource(R.string.wake_today)
            today.plusDays(1) -> stringResource(R.string.wake_tomorrow)
            else -> at.dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0])
        }
        listOf("$day ${at.toLocalTime().format(WakeTime)}", next.first.name).filter { it.isNotBlank() }.joinToString(" · ")
    }
    MorningRow(FeatherClock, Area.PRAYER, stringResource(R.string.wake_next), text, "next_alarm", "next_alarm_time", onOpen)
}
