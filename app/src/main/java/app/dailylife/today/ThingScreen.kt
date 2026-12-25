package app.dailylife.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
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
import app.dailylife.core.focus.FocusBlocks
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.settings.Feature
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.Choices
import app.dailylife.ui.components.PlusMinus
import app.dailylife.ui.nav.shows
import app.dailylife.core.things.Thing
import app.dailylife.core.things.ThingTimer
import app.dailylife.me.duration
import app.dailylife.me.settings.SettingsPage
import app.dailylife.setup.TimeCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle

private const val MAX_NAME = 60

/** Adds a thing, or changes [initial]: its name, any time or one time, with or without a timer, and its days. */
@Composable
fun ThingScreen(initial: Thing?, onSave: (Thing) -> Unit, onDelete: () -> Unit, onBack: () -> Unit, startFocus: Boolean = false) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var timed by rememberSaveable { mutableStateOf(initial?.time != null) }
    var time by rememberSaveable { mutableStateOf((initial?.time ?: LocalTime.of(17, 0)).toString()) }
    var withTimer by rememberSaveable { mutableStateOf(initial?.minutes != null) }
    var minutes by rememberSaveable { mutableIntStateOf(initial?.minutes ?: ThingTimer.DEFAULT) }
    // 0 no focus time, 1 a goal, 2 a limit.
    var aim by rememberSaveable { mutableIntStateOf(initial?.focus?.let { if (it.limit) 2 else 1 } ?: if (startFocus) 1 else 0) }
    var aimMinutes by rememberSaveable { mutableIntStateOf(initial?.focus?.minutes ?: 60) }
    var blockFocus by rememberSaveable { mutableIntStateOf(if (initial?.focus == null) 25 else initial.focus?.blocks?.focus ?: 0) }
    // One letter per chosen day, Monday first: survives a rotation as plain text.
    var days by rememberSaveable { mutableStateOf(DayOfWeek.entries.joinToString("") { if (initial == null || it in initial.days) "1" else "0" }) }
    val focus = LocalFocusManager.current
    val ready = name.isNotBlank() && '1' in days

    SettingsPage(stringResource(if (initial == null) R.string.thing_new else R.string.thing_change), "thing_page", onBack) {
        Question(R.string.thing_what) {
            BasicTextField(
                value = name, onValueChange = { name = it.take(MAX_NAME) }, singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Ink), cursorBrush = SolidColor(Area.PRAYER.strong),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().testTag("thing_name"),
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().clip(RowShapeA).background(Surface).padding(horizontal = 20.dp, vertical = 18.dp)) {
                        if (name.isEmpty()) Text(stringResource(R.string.thing_hint), style = MaterialTheme.typography.titleMedium, color = InkMuted)
                        field()
                    }
                },
            )
        }
        Question(R.string.thing_when) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Option(!timed, R.string.thing_any, R.string.thing_any_sub, "thing_any") { focus.clearFocus(); timed = false }
                Option(timed, R.string.thing_set, R.string.thing_set_sub, "thing_set") { focus.clearFocus(); timed = true }
            }
            Reveal(timed) {
                TimeCard(Modifier.fillMaxWidth().padding(top = 12.dp), R.string.thing_time, LocalTime.parse(time), dark = false, tag = "thing_time") { time = it.toString() }
            }
        }
        Question(R.string.thing_long) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Option(!withTimer, R.string.thing_no_timer, R.string.thing_no_timer_sub, "thing_no_timer") { focus.clearFocus(); withTimer = false }
                Option(withTimer, R.string.thing_timer, R.string.thing_timer_sub, "thing_timer") { focus.clearFocus(); withTimer = true }
            }
            Reveal(withTimer) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val step = ThingTimer.STEP
                    SecondaryPill(stringResource(R.string.gs_less, step), Area.PRAYER, { minutes -= step }, Modifier.testTag("thing_less"), enabled = minutes > ThingTimer.Range.first)
                    Text(
                        duration(minutes), style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).testTag("thing_minutes"),
                    )
                    SecondaryPill(stringResource(R.string.gs_more, step), Area.PRAYER, { minutes += step }, Modifier.testTag("thing_more"), enabled = minutes < ThingTimer.Range.last)
                }
            }
        }
        if (shows(Feature.FOCUS)) Question(R.string.focus_title) {
            AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Choices(listOf(0, 1, 2), aim, "thing_aim", { stringResource(listOf(R.string.focus_aim_none, R.string.focus_aim_goal, R.string.focus_aim_limit)[it]) }) { focus.clearFocus(); aim = it }
                    if (aim > 0) {
                        val step = FocusPlan.STEP
                        PlusMinus(
                            stringResource(R.string.focus_a_day, duration(aimMinutes)), "thing_aim_minutes", aimMinutes > FocusPlan.Range.first, aimMinutes < FocusPlan.Range.last,
                            stringResource(R.string.gs_less, step), stringResource(R.string.gs_more, step),
                        ) { aimMinutes = (aimMinutes + it * step).coerceIn(FocusPlan.Range) }
                        Text(stringResource(R.string.focus_blocks_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                        Choices((listOf(0) + BLOCKS.map { it.focus } + blockFocus).distinct(), blockFocus, "thing_blocks", {
                            if (it == 0) stringResource(R.string.focus_no_blocks) else stringResource(R.string.focus_block, it, blocks(it, initial)!!.pause)
                        }) { blockFocus = it }
                    }
                }
            }
        }
        Question(R.string.thing_days) {
            val locale = LocalConfiguration.current.locales[0]
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DayOfWeek.entries.forEachIndexed { i, d ->
                    val on = days[i] == '1'
                    val full = d.getDisplayName(TextStyle.FULL, locale)
                    Box(
                        Modifier.tap({ days = days.replaceRange(i, i + 1, if (on) "0" else "1") }, role = Role.Checkbox, focusShape = CircleShape)
                            .size(44.dp).clip(CircleShape).background(if (on) Accent else Surface)
                            .semantics { contentDescription = full; selected = on }.testTag("thing_day_${d.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge,
                            color = if (on) OnAccent else InkSecondary,
                        )
                    }
                }
            }
        }
        Column(Modifier.imePadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryPill(
                stringResource(if (initial == null) R.string.thing_add else R.string.add_save),
                {
                    onSave(
                        Thing(
                            initial?.id.orEmpty(), name.trim(), if (timed) LocalTime.parse(time) else null,
                            DayOfWeek.entries.filterIndexed { i, _ -> days[i] == '1' }.toSet(),
                            if (withTimer) minutes else null,
                            if (aim == 0) null else FocusPlan(aim == 2, aimMinutes, blocks(blockFocus, initial)),
                        ),
                    )
                },
                Modifier.fillMaxWidth().testTag("thing_save"), enabled = ready,
            )
            if (initial != null) SecondaryPill(stringResource(R.string.thing_delete), Area.GAMING, onDelete, Modifier.fillMaxWidth().testTag("thing_delete"))
        }
    }
}

private val BLOCKS = listOf(FocusBlocks(25, 5, 15, 4), FocusBlocks(50, 10, 20, 4), FocusBlocks(90, 15, 30, 2))

/** The blocks of [focus] minutes: the thing's own when it already has some of that length. */
private fun blocks(focus: Int, initial: Thing?): FocusBlocks? =
    if (focus == 0) null else initial?.focus?.blocks?.takeIf { it.focus == focus } ?: BLOCKS.firstOrNull { it.focus == focus } ?: FocusBlocks(focus)

@Composable
private fun Question(title: Int, content: @Composable () -> Unit) {
    Column {
        Text(
            stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        content()
    }
}

@Composable
private fun Option(on: Boolean, title: Int, sub: Int, tag: String, onClick: () -> Unit) {
    val shape = RowShapeA
    Row(
        Modifier.tap(onClick, role = Role.RadioButton, focusShape = shape).fillMaxWidth().clip(shape).background(Surface)
            .border(2.dp, if (on) Area.PRAYER.strong else Surface, shape).semantics { selected = on }
            .padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(stringResource(sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        CheckCircle(on, Accent, OnAccent, InkMuted)
    }
}
