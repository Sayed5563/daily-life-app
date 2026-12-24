package app.dailylife.wake

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.me.duration
import app.dailylife.me.settings.SettingsPage
import app.dailylife.setup.TimeCard
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.Message
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkFill
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.statNumber
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle

/** What stands in the alarm's way now; looked at again each time the user comes back from the phone's settings. */
@Composable
internal fun rememberWakeProblems(): List<WakeProblem> {
    val context = LocalContext.current
    var problems by remember { mutableStateOf(WakeChecks.problems(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) problems = WakeChecks.problems(context) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return problems
}

/** Says when the alarm that was just set will ring: a wrong time or day shows at once. */
@Composable
private fun rememberRingsIn(wake: WakeAlarms): (Instant?) -> Unit {
    val messages = LocalMessages.current
    val resources = LocalContext.current.resources
    return { at ->
        if (at != null) {
            // Rounded up: 7:00 set at 6:58:30 is "in 2 minutes".
            val minutes = ((Duration.between(wake.now(), at).seconds + 59) / 60).toInt()
            val days = minutes / (24 * 60)
            val text = when {
                days > 0 -> resources.getString(R.string.dur_dh, days, minutes / 60 % 24)
                minutes < 60 -> resources.getString(R.string.dur_m, minutes)
                minutes % 60 == 0 -> resources.getString(R.string.dur_h, minutes / 60)
                else -> resources.getString(R.string.dur_hm, minutes / 60, minutes % 60)
            }
            messages.show(Message(resources.getString(R.string.wake_rings_in, text), mergeKey = null))
        }
    }
}

@Composable
fun WakeListScreen(wake: WakeAlarms, sounds: WakeSounds, onAdd: () -> Unit, onEdit: (Int) -> Unit, onLog: () -> Unit, onBack: () -> Unit) {
    val alarms by wake.alarms.collectAsState()
    val problems = rememberWakeProblems()
    val context = LocalContext.current
    val ringsIn = rememberRingsIn(wake)
    SettingsPage(stringResource(R.string.wake_title), "wake_list", onBack) {
        if (problems.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.wake_problems), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Area.GAMING.strong)
            problems.forEach { p ->
                Column(
                    Modifier.fillMaxWidth().clip(RowShapeA).background(Area.GAMING.tint).padding(16.dp).testTag("wake_problem_${p.name}"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column {
                        Text(stringResource(p.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text(stringResource(p.sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    }
                    PrimaryPill(stringResource(R.string.wake_fix), { WakeChecks.fix(context, p) }, Modifier.testTag("wake_fix_${p.name}"))
                }
            }
        }
        if (alarms.isEmpty()) {
            Text(
                stringResource(R.string.wake_none), style = MaterialTheme.typography.bodyLarge, color = InkSecondary, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag("wake_none"),
            )
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            alarms.sortedWith(compareBy({ it.time }, { it.id })).forEach { a ->
                AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                    Row(
                        Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            Modifier.tap({ onEdit(a.id) }, focusShape = RowShapeA).weight(1f).alpha(if (a.on) 1f else 0.5f)
                                .padding(start = 20.dp, top = 16.dp, bottom = 16.dp).testTag("wake_alarm_${a.id}"),
                        ) {
                            Text(a.time.format(WakeTime), style = MaterialTheme.typography.statNumber, color = Ink)
                            Text(
                                listOf(a.name, whenText(a, wake)).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                            )
                        }
                        val label = a.time.format(WakeTime)
                        AppSwitch(
                            a.on, { on -> ringsIn(wake.setOn(a.id, on)) },
                            Modifier.semantics { contentDescription = label }.testTag("wake_on_${a.id}"),
                        )
                    }
                }
            }
        }
        PrimaryPill(stringResource(R.string.wake_add), onAdd, Modifier.fillMaxWidth().testTag("wake_add"), icon = FeatherPlus)
        WakeFiles(wake, sounds)
        SecondaryPill(stringResource(R.string.wake_log), Area.PRAYER, onLog, Modifier.fillMaxWidth().padding(bottom = 24.dp).testTag("wake_log_open"))
    }
}

/** "Every day", "Mon, Fri", "Today", "Tomorrow", or "Snoozed until 07:05". */
@Composable
private fun whenText(alarm: WakeAlarm, wake: WakeAlarms): String {
    val zone = ZoneId.systemDefault()
    val snoozed = alarm.snoozedUntil
    val locale = LocalConfiguration.current.locales[0]
    return when {
        alarm.on && snoozed != null -> stringResource(R.string.wake_snoozed, snoozed.atZone(zone).toLocalTime().format(WakeTime))
        alarm.days.size == 7 -> stringResource(R.string.wake_every_day)
        !alarm.once -> alarm.days.sorted().map { it.getDisplayName(TextStyle.SHORT, locale) }.joinToString(stringResource(R.string.list_separator))
        !alarm.on -> stringResource(R.string.wake_once)
        else -> {
            val today = wake.now().atZone(zone).toLocalDate()
            val day = wake.due(alarm)?.atZone(zone)?.toLocalDate()
            stringResource(if (day != null && day > today) R.string.wake_tomorrow else R.string.wake_today)
        }
    }
}

/** Adds an alarm, or changes [id]. */
@Composable
fun WakeEditScreen(wake: WakeAlarms, sounds: WakeSounds, id: Int?, onDone: () -> Unit) {
    // Read once: deleting it must not empty the page while it slides away.
    val initial = remember(id) { wake.alarms.value.firstOrNull { it.id == id } }
    if (id != null && initial == null) {
        LaunchedEffect(id) { onDone() }
        return
    }
    var time by rememberSaveable { mutableStateOf((initial?.time ?: LocalTime.of(7, 0)).toString()) }
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(DayOfWeek.entries.joinToString("") { if (initial != null && it in initial.days) "1" else "0" }) }
    var snooze by rememberSaveable { mutableIntStateOf(initial?.snoozeMinutes ?: WakeAlarm.SNOOZE_DEFAULT) }
    var extras by rememberSaveable { mutableStateOf((initial?.extras ?: WakeExtras()).toJson()) }
    val focus = LocalFocusManager.current
    val messages = LocalMessages.current
    val ringsIn = rememberRingsIn(wake)

    SettingsPage(stringResource(if (initial == null) R.string.wake_new else R.string.wake_change), "wake_edit", onDone) {
        TimeCard(Modifier.fillMaxWidth(), R.string.wake_time, LocalTime.parse(time), dark = false, tag = "wake_time") { time = it.toString() }
        WakeSection(R.string.wake_days, if ('1' in days) null else R.string.wake_days_none) {
            val locale = LocalConfiguration.current.locales[0]
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DayOfWeek.entries.forEachIndexed { i, d ->
                    val on = days[i] == '1'
                    val full = d.getDisplayName(TextStyle.FULL, locale)
                    Box(
                        Modifier.tap({ days = days.replaceRange(i, i + 1, if (on) "0" else "1") }, role = Role.Checkbox, focusShape = CircleShape)
                            .size(44.dp).clip(CircleShape).background(if (on) InkFill else Surface)
                            .semantics { contentDescription = full; selected = on }.testTag("wake_day_${d.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge, color = if (on) OnHero else InkSecondary)
                    }
                }
            }
        }
        WakeSection(R.string.wake_name) {
            BasicTextField(
                value = name, onValueChange = { name = it.take(WakeBackup.MAX_NAME) }, singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink), cursorBrush = SolidColor(Area.PRAYER.strong),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().testTag("wake_name"),
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().clip(RowShapeA).background(Surface).padding(horizontal = 20.dp, vertical = 18.dp)) {
                        if (name.isEmpty()) Text(stringResource(R.string.wake_name_hint), style = MaterialTheme.typography.titleMedium, color = InkMuted)
                        field()
                    }
                },
            )
        }
        WakeSection(R.string.wake_snooze) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val step = WakeAlarm.SNOOZE_STEP
                SecondaryPill(stringResource(R.string.gs_less, step), Area.PRAYER, { snooze -= step }, Modifier.testTag("wake_less"), enabled = snooze > WakeAlarm.SnoozeRange.first)
                Text(
                    duration(snooze), style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).testTag("wake_minutes"),
                )
                SecondaryPill(stringResource(R.string.gs_more, step), Area.PRAYER, { snooze += step }, Modifier.testTag("wake_more"), enabled = snooze < WakeAlarm.SnoozeRange.last)
            }
        }
        WakeOptions(sounds, wakeExtras(extras)) { extras = it.toJson() }
        Column(Modifier.imePadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryPill(
                stringResource(R.string.wake_save),
                {
                    ringsIn(
                        wake.save(
                            WakeAlarm(
                                initial?.id ?: 0, LocalTime.parse(time), name.trim(),
                                DayOfWeek.entries.filterIndexed { i, _ -> days[i] == '1' }.toSet(), snoozeMinutes = snooze,
                                extras = wakeExtras(extras),
                            ),
                        ),
                    )
                    onDone()
                },
                Modifier.fillMaxWidth().testTag("wake_save"),
            )
            if (initial != null) {
                val deleted = stringResource(R.string.msg_deleted)
                val undo = stringResource(R.string.msg_undo)
                SecondaryPill(
                    stringResource(R.string.wake_delete), Area.GAMING,
                    {
                        wake.delete(initial.id)
                        messages.show(Message(deleted, undo, { wake.restore(initial) }, "wake"))
                        onDone()
                    },
                    Modifier.fillMaxWidth().testTag("wake_delete"),
                )
            }
        }
    }
}

@Composable
internal fun WakeSection(title: Int, sub: Int? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            if (sub != null) Text(stringResource(sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        content()
    }
}
