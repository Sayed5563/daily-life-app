package app.dailylife.programme

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.StartCheck
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.iconOf
import java.time.Clock
import java.time.LocalTime
import java.time.ZonedDateTime

private const val NO_REMINDER = -1

/**
 * Start a programme: pick a level, when to begin and a reminder. If this programme is already running the page
 * hands over to that run ([onOpenRun]) instead; after a successful start it calls [onStarted].
 */
@Composable
fun StartScreen(
    programme: Programme,
    vm: ProgrammesViewModel,
    clock: Clock,
    onBack: () -> Unit,
    onOpenRun: (String) -> Unit,
    onStarted: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val area = programme.areaOf()
    val arabic = isArabic()
    val check = ProgrammeRules.canStart(programme.id, ui.active.map { it.programme.id })
    var started by rememberSaveable { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val existing = ui.active.firstOrNull { it.programme.id == programme.id }
    LaunchedEffect(existing?.runId, started) { if (existing != null && !started) onOpenRun(existing.runId) }

    var level by rememberSaveable { mutableStateOf(Level.MEDIUM) }
    var today by rememberSaveable {
        mutableStateOf(ProgrammeRules.defaultStartsToday(ZonedDateTime.now(clock), programme.nightly))
    }
    var reminder by rememberSaveable { mutableIntStateOf(programme.reminder?.let { it.hour * 60 + it.minute } ?: NO_REMINDER) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("start_screen")
            .padding(horizontal = Spacing.Screen, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.tap(onBack, role = Role.Button).testTag("start_back"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FeatherChevronLeft, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.start_back), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconCircle(programme.iconOf(), area, 56.dp)
            Text(programme.title.of(arabic), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = Ink)
            val days = pluralStringResource(R.plurals.programme_days, programme.days, programme.days)
            Text(
                programme.topic?.let { stringResource(R.string.programme_meta, days, stringResource(topicLabel(it))) } ?: days,
                fontSize = 15.sp, color = InkSecondary,
            )
            Text(programme.why.of(arabic), fontSize = 15.sp, color = Ink)
        }

        Text(stringResource(R.string.start_pick_level), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Level.values().forEach { l ->
                val on = l == level
                val shape = RoundedCornerShape(20.dp)
                val label = stringResource(levelLabel(l))
                Column(
                    Modifier.fillMaxWidth().tap(onClick = { level = l }, role = Role.RadioButton, focusShape = shape)
                        .clip(shape).background(if (on) area.tint else Surface, shape)
                        .then(if (on) Modifier.border(2.dp, area.strong, shape) else Modifier)
                        .padding(16.dp).semantics { selected = on }.testTag("start_level_${l.name}"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        if (on) "$label ✓" else label, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        color = if (on) area.strong else Ink,
                    )
                    Text(programme.levels.getValue(l).target.of(arabic), fontSize = 13.sp, color = if (on) area.strong else InkSecondary)
                }
            }
        }

        Text(stringResource(R.string.start_when), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoicePill(stringResource(R.string.start_choice_today), today, "start_today") { today = true }
            ChoicePill(stringResource(R.string.start_choice_tomorrow), !today, "start_tomorrow") { today = false }
        }

        ReminderRow(programme, reminder, onChange = { reminder = it })

        Text(
            stringResource(R.string.start_badge_rule, ProgrammeRules.badgeNeeded(programme.days), programme.days),
            fontSize = 13.sp, color = InkSecondary,
        )
        if (check == StartCheck.LIMIT_REACHED || refused) {
            Text(stringResource(R.string.start_blocked), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink, modifier = Modifier.testTag("start_blocked"))
        }
        PrimaryPill(
            stringResource(
                when {
                    !today -> R.string.start_go_tomorrow
                    programme.nightly -> R.string.start_go_tonight
                    else -> R.string.start_go_today
                },
            ),
            onClick = {
                if (!starting) {
                    starting = true
                    val r = if (reminder == NO_REMINDER) null else LocalTime.of(reminder / 60, reminder % 60)
                    scope.launch {
                        when (vm.start(programme.id, level, today, r)) {
                            StartCheck.OK -> {
                                started = true
                                onStarted()
                            }
                            StartCheck.LIMIT_REACHED -> {
                                refused = true
                                starting = false
                            }
                            // Already running: the effect above opens that run.
                            StartCheck.ALREADY_ACTIVE -> starting = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("start_go"),
            haptic = true,
            enabled = check == StartCheck.OK && !refused,
        )
    }
}

@Composable
private fun ReminderRow(programme: Programme, minutes: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    val area = programme.areaOf()
    val on = minutes != NO_REMINDER
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.start_reminder_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    stringResource(if (programme.nightly) R.string.start_reminder_sub_nightly else R.string.start_reminder_sub),
                    fontSize = 13.sp, color = InkSecondary,
                )
                if (on) {
                    Text(
                        stringResource(R.string.start_reminder_turn_off), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                        modifier = Modifier.tap({ onChange(NO_REMINDER) }, role = Role.Button).padding(top = 4.dp).testTag("start_reminder_off"),
                    )
                }
            }
            val shape = RoundedCornerShape(percent = 50)
            Text(
                if (on) String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60) else stringResource(R.string.start_reminder_off),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = area.strong,
                modifier = Modifier.tap(
                    onClick = {
                        val h = if (on) minutes / 60 else programme.reminder?.hour ?: 20
                        val m = if (on) minutes % 60 else programme.reminder?.minute ?: 0
                        TimePickerDialog(context, { _, hh, mm -> onChange(hh * 60 + mm) }, h, m, true).show()
                    },
                    role = Role.Button, focusShape = shape,
                ).clip(shape).background(area.tint, shape).padding(horizontal = 16.dp, vertical = 10.dp).testTag("start_reminder"),
            )
        }
    }
}
