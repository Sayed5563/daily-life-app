package app.dailylife.wake

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.day.WakeIdea
import app.dailylife.core.day.WakeReason
import app.dailylife.core.day.morningAhead
import app.dailylife.core.day.wakeIdeas
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.run.RunRecord
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Feature
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.run.RunState
import app.dailylife.run.RunUi
import app.dailylife.save.lookPrefs
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.keptState
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.combine

private const val CLOSED = "ideas_closed"

internal class Ideas(val morning: PrayerDay, val runs: Boolean, val times: List<WakeIdea>)

internal fun ideasFor(now: Instant, s: AppSettings, state: RunState, runs: List<RunRecord>, rings: List<Instant>): Ideas? {
    val place = s.place ?: return null
    val here = now.atZone(place.zone)
    fun day(n: Long) = PrayerSchedule.day(here.toLocalDate().plusDays(n), place.coordinates, place.zone, s.nudges, s.highLat)
    val morning = morningAhead(here, day(0), day(1)) ?: return null
    val runDay = s.shows(Feature.RUNNING) && RunUi(state, runs, here.toLocalDate()).run { next != null && nextDate == morning.date }
    return Ideas(morning, runDay, wakeIdeas(here, morning, state.choices.usual.takeIf { runDay }, rings)).takeIf { it.times.isNotEmpty() }
}

/** In the evening, when nothing wakes the user for Fajr or for a morning run: times to choose from. Only a tap sets an alarm. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WakeIdeasCard(container: AppContainer) {
    if (!shows(Feature.WAKE_IDEAS)) return
    val wake = container.wake
    val known by keptState("wake_ideas") { combine(container.settings.settings, container.runs.state, container.runs.runs) { s, r, l -> Triple(s, r, l) } }
    val alarms by wake.alarms.collectAsState()
    val rules by wake.settings.rules.collectAsState()
    val now = rememberNow(wake)
    val said = rememberSaid(wake)
    val prefs = LocalContext.current.applicationContext.lookPrefs
    var closed by remember { mutableLongStateOf(prefs.getLong(CLOSED, Long.MIN_VALUE)) }
    val (s, state, runs) = known ?: return
    val ideas = remember(known, alarms, rules, now) { ideasFor(now, s, state, runs, wake.rings()) } ?: return
    val day = ideas.morning.date.toEpochDay()
    if (closed == day) return
    AppCard(Modifier.fillMaxWidth().testTag("wake_ideas"), RowShapeA) {
        Column(Modifier.padding(start = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(top = 14.dp)) {
                    Text(stringResource(R.string.idea_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                    val fajr = ideas.morning[PrayerSlot.FAJR]
                    val text = stringResource(R.string.idea_fajr, wakeClock(fajr.start.toInstant()), wakeClock(fajr.end.toInstant()))
                    Text(if (ideas.runs) "$text\n${stringResource(R.string.idea_run_day)}" else text, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                }
                val close = stringResource(R.string.start_close)
                Box(
                    Modifier.tap({ prefs.edit().putLong(CLOSED, day).apply(); closed = day }, role = Role.Button, focusShape = CircleShape).size(48.dp)
                        .semantics { contentDescription = close }.testTag("ideas_close"), contentAlignment = Alignment.Center,
                ) { Icon(FeatherX, null, tint = InkMuted, modifier = Modifier.size(18.dp)) }
            }
            FlowRow(Modifier.padding(end = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ideas.times.forEach { idea ->
                    val name = stringResource(
                        when (idea.reason) {
                            WakeReason.FAJR -> R.string.slot_fajr
                            WakeReason.SUNRISE -> R.string.idea_sunrise
                            WakeReason.RUN -> R.string.idea_run
                        },
                    )
                    SecondaryPill("$name ${wakeClock(idea.at.toInstant())}", Area.PRAYER, {
                        val d = wake.settings.defaults.value
                        val before = wake.alarms.value.map { it.id }.toSet()
                        // Once, by the phone's own clock, which can be on another one than the city.
                        val time = idea.at.withZoneSameInstant(ZoneId.systemDefault()).toLocalTime()
                        val at = wake.save(WakeAlarm(0, LocalTime.of(time.hour, time.minute), name = name, snoozeMinutes = d.snoozeMinutes, extras = d.extras))
                        wake.alarms.value.firstOrNull { it.id !in before }?.let { said(it.id, at) }
                    }, Modifier.testTag("idea_${idea.reason.name}"), haptic = true)
                }
            }
        }
    }
}

private fun wakeClock(at: Instant): String = at.atZone(ZoneId.systemDefault()).toLocalTime().format(WakeTime)
