package app.dailylife.wake

import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.components.FoldRow
import app.dailylife.core.wake.WakeTaskKind
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeSkip
import app.dailylife.me.duration
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.Choices
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.components.Wheel
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.Message
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherBellOff
import app.dailylife.ui.nav.FeatherCopy
import app.dailylife.ui.nav.FeatherEye
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.cardTitle
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.format.TextStyle

/** Adds an alarm, or changes [id]: a sheet with Cancel and Save always in reach. */
@Composable
fun WakeEditScreen(wake: WakeAlarms, sounds: WakeSounds, id: Int?, onDone: () -> Unit) {
    // Read once: deleting it must not empty the page while it slides away.
    val initial = remember(id) { wake.alarms.value.firstOrNull { it.id == id && !it.timer } }
    if (id != null && initial == null) {
        LaunchedEffect(id) { onDone() }
        return
    }
    val context = LocalContext.current
    val resources = context.resources
    val defaults = remember { wake.settings.defaults.value }
    var hour by rememberSaveable { mutableIntStateOf(initial?.time?.hour ?: 7) }
    var minute by rememberSaveable { mutableIntStateOf(initial?.time?.minute ?: 0) }
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(DayOfWeek.entries.joinToString("") { if (initial != null && it in initial.days) "1" else "0" }) }
    var snooze by rememberSaveable { mutableIntStateOf(initial?.snoozeMinutes ?: defaults.snoozeMinutes) }
    var extras by rememberSaveable { mutableStateOf((initial?.extras ?: defaults.extras).toJson()) }
    var important by rememberSaveable { mutableStateOf(initial?.important ?: false) }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: WakeCategory.PERSONAL) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val messages = LocalMessages.current
    val said = rememberSaid(wake)

    val alarm = WakeAlarm(
        initial?.id ?: 0, LocalTime.of(hour, minute), name.trim(), DayOfWeek.entries.filterIndexed { i, _ -> days[i] == '1' }.toSet(),
        snoozeMinutes = snooze, extras = wakeExtras(extras), important = important, category = category,
    )
    // A second quick tap, while the page closes, must not make a second alarm.
    var closing by remember { mutableStateOf(false) }
    fun save(a: WakeAlarm) {
        if (closing) return
        closing = true
        val before = wake.alarms.value.map { it.id }.toSet()
        val at = wake.save(a)
        said(if (a.id != 0) a.id else wake.alarms.value.firstOrNull { it.id !in before }?.id ?: 0, at)
        onDone()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().testTag("wake_edit")) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(44.dp, 5.dp).clip(CircleShape).background(InkMuted.copy(alpha = 0.4f)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                HeadButton(stringResource(R.string.wake_cancel), "wake_cancel", InkSecondary, onDone)
                Text(
                    stringResource(if (initial == null) R.string.wake_new else R.string.wake_change), style = MaterialTheme.typography.cardTitle, color = Ink,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1,
                )
                HeadButton(stringResource(R.string.wake_save), "wake_save", AccentText) { save(alarm) }
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.Screen, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 16.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Wheel(
                            0..23, 0..59, hour, minute, "wake_time", firstLabel = stringResource(R.string.wheel_hours), secondLabel = stringResource(R.string.wheel_minutes),
                        ) { h, m -> hour = h; minute = m }
                        val now = rememberNow(wake)
                        val (at, skipped) = remember(alarm, now) { wake.draft(alarm) }
                        val about = listOfNotNull(
                            if (hour24) null else alarm.time.format(WakeTime),
                            at?.let { stringResource(R.string.wake_rings_in, lengthText(resources, Duration.between(now, it))) },
                        ).joinToString(" · ")
                        if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag("wake_draft"))
                        Text(
                            stringResource(R.string.wake_type_time), style = MaterialTheme.typography.labelLarge, color = AccentText,
                            modifier = Modifier.tap({
                                TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, hour24).show()
                            }, role = Role.Button).padding(horizontal = 16.dp, vertical = 10.dp).testTag("wake_type_time"),
                        )
                        if (skipped != null) Notice(if (skipped.why == WakeSkip.QUIET) FeatherMoon else FeatherBellOff, skipText(resources, wake, skipped), "wake_draft_skip")
                    }
                }
                WakeSection(R.string.wake_days, if ('1' in days) null else R.string.wake_days_none) {
                    val locale = LocalConfiguration.current.locales[0]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DayOfWeek.entries.forEachIndexed { i, d ->
                            val on = days[i] == '1'
                            val full = d.getDisplayName(TextStyle.FULL, locale)
                            Box(
                                Modifier.tap({ days = days.replaceRange(i, i + 1, if (on) "0" else "1") }, haptic = true, role = Role.Checkbox, focusShape = CircleShape)
                                    .size(42.dp).clip(CircleShape).background(if (on) Accent else Inset)
                                    .semantics { contentDescription = full; selected = on }.testTag("wake_day_${d.name}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge, color = if (on) OnAccent else InkSecondary)
                            }
                        }
                    }
                }
                WakeSoundOption(sounds, alarm.extras) { extras = it.toJson() }
                // A code that cannot be scanned has to be seen; nothing else opens this by itself.
                var more by rememberSaveable { mutableStateOf(alarm.extras.task == WakeTaskKind.QR && !cameraAllowed(context)) }
                AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                    FoldRow(FeatherSettings, Area.PRAYER, stringResource(R.string.wake_more_options), if (more) null else moreText(alarm), more, "wake_more_options") { focus.clearFocus(); more = !more }
                }
                if (more) {
                    WakeSection(R.string.wake_name) {
                        TextInput(name, { name = it.take(WakeBackup.MAX_NAME) }, stringResource(R.string.wake_name_hint), "wake_name") { focus.clearFocus() }
                        Choices(WakeCategory.entries, category, "wake_category", { categoryName(it) }) { category = it }
                    }
                    if (shows(Feature.QUIET_HOURS)) AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                        SwitchRow(stringResource(R.string.wake_important), stringResource(R.string.wake_important_sub), important, "wake_important") { important = it }
                    }
                    WakeSection(R.string.wake_snooze) {
                        Choices(SNOOZES + listOf(snooze).filter { it !in SNOOZES }, snooze, "wake_snooze_for", { duration(it) }) { snooze = it }
                    }
                    WakeMoreOptions(sounds, wakeExtras(extras)) { extras = it.toJson() }
                    if (initial != null) SecondaryPill(
                        stringResource(R.string.wake_copy), Area.SLATE, { save(alarm.copy(id = 0)) }, Modifier.fillMaxWidth().testTag("wake_copy"), icon = FeatherCopy,
                    )
                }
                Column(Modifier.navigationBarsPadding().padding(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryPill(stringResource(R.string.wake_preview), Area.PRAYER, { focus.clearFocus(); preview = true }, Modifier.fillMaxWidth().testTag("wake_preview"), icon = FeatherEye)
                    PrimaryPill(stringResource(R.string.wake_save), { save(alarm) }, Modifier.fillMaxWidth().testTag("wake_save_below"))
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
        if (preview) WakePreview(wake, sounds, alarm) { preview = false }
    }
}

/** What is set behind "More options", so nothing there is forgotten. */
@Composable
private fun moreText(a: WakeAlarm): String = listOfNotNull(
    a.name.ifEmpty { null },
    stringResource(R.string.wake_important).takeIf { a.important && shows(Feature.QUIET_HOURS) },
    stringResource(R.string.wake_snooze_for, duration(a.snoozeMinutes)),
    a.extras.task.takeIf { it != WakeTaskKind.NONE }?.let { "${stringResource(R.string.wake_task)}: ${taskName(it)}" },
    stringResource(R.string.wake_fade).takeIf { a.extras.fadeSeconds > 0 },
    stringResource(R.string.wake_before).takeIf { a.extras.preMinutes > 0 },
    stringResource(R.string.wake_after).takeIf { a.extras.after != null },
).joinToString(" · ")

private val SNOOZES = listOf(5, 10, 15, 20)

@Composable
private fun HeadButton(text: String, tag: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(Modifier.tap(onClick, role = Role.Button).heightIn(min = 48.dp).padding(horizontal = 12.dp).testTag(tag), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

/** One line of text in the app's own style. */
@Composable
internal fun TextInput(value: String, onChange: (String) -> Unit, hint: String, tag: String, onDone: () -> Unit) {
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink), cursorBrush = SolidColor(Accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().testTag(tag),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().clip(RowShapeA).background(Inset).padding(horizontal = 18.dp, vertical = 16.dp)) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.titleMedium, color = InkMuted)
                field()
            }
        },
    )
}
