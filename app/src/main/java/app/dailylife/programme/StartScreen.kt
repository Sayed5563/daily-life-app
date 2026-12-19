package app.dailylife.programme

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
    var failed by remember { mutableStateOf(false) }
    // Not while this screen's own start is under way: the new run appears in the list before the start has answered.
    LaunchedEffect(existing?.runId, started, starting) { if (existing != null && !started && !starting) onOpenRun(existing.runId) }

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
        if (failed) {
            Text(stringResource(R.string.start_failed), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink, modifier = Modifier.testTag("start_failed"))
        }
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
                    failed = false
                    val r = if (reminder == NO_REMINDER) null else LocalTime.of(reminder / 60, reminder % 60)
                    scope.launch {
                        when (vm.start(programme.id, level, today, r)) {
                            StartOutcome.OK -> {
                                started = true
                                onStarted()
                            }
                            StartOutcome.LIMIT_REACHED -> {
                                refused = true
                                starting = false
                            }
                            // Already running: the effect above opens that run.
                            StartOutcome.ALREADY_ACTIVE -> starting = false
                            StartOutcome.FAILED -> {
                                failed = true
                                starting = false
                            }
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
