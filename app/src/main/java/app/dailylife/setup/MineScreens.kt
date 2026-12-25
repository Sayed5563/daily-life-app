package app.dailylife.setup

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Goal
import app.dailylife.core.plan.MakeItMine
import app.dailylife.core.programme.Level
import app.dailylife.learn.areaOf
import app.dailylife.learn.iconOf
import app.dailylife.me.templateName
import app.dailylife.programme.isArabic
import app.dailylife.programme.levelLabel
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.GlassPill
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherCreditCard
import app.dailylife.ui.nav.FeatherGraduationCap
import app.dailylife.ui.nav.FeatherLightbulb
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherSmartphone
import app.dailylife.ui.nav.FeatherUsers
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.CardShadowA
import app.dailylife.ui.theme.HeroShapeA
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.SlateRail
import app.dailylife.ui.theme.SlateShadow
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.softShadow
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The page in Me: the same three questions and plan as first setup. Leaving before Start changes nothing. */
@Composable
fun MineFlow(vm: MineViewModel, onClose: () -> Unit) {
    val m = vm.maker
    BackHandler(enabled = vm.step > 0) { vm.back() }
    Column(Modifier.fillMaxSize().room().navigationBarsPadding().testTag("mine_root")) {
        TopBar(vm.step + 1, MINE_STEPS) { if (vm.step > 0) vm.back() else onClose() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (m.ready) when (vm.step) {
                0 -> GoalsStep(m)
                1 -> WeekStep(m)
                2 -> LevelStep(m)
                else -> PlanStep(m)
            }
        }
        if (m.ready) MineFooter(m, vm.step, vm.step, MINE_STEPS, vm::next, { vm.start(onClose) }, R.string.plan_leave, onClose)
    }
}

/** The footer of the four "Make it mine" steps: [question] says which one, [step] of [steps] where the dots are. */
@Composable
internal fun MineFooter(
    m: PlanMaker, question: Int, step: Int, steps: Int, onNext: () -> Unit,
    onStart: () -> Unit, @StringRes leave: Int, onLeave: () -> Unit,
) {
    val isPlan = question == MINE_STEPS - 1
    val label = if (isPlan) R.string.plan_start else R.string.setup_continue
    StepFooter(
        step, steps, stringResource(label), enabled = true, onClick = if (isPlan) onStart else onNext,
        second = stringResource(if (isPlan) leave else R.string.setup_skip),
        onSecond = {
            when (question) {
                0 -> m.skipGoals()
                1 -> m.skipWeek()
                2 -> m.skipLevel()
            }
            if (isPlan) onLeave() else onNext()
        },
    )
}

@Composable
private fun StepColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

// ── What do you want? ──────────────────────────────────────────────────────────────────────────

private class GoalLook(@StringRes val label: Int, val icon: ImageVector, val area: Area)

private fun Goal.look() = when (this) {
    Goal.LESS_PHONE -> GoalLook(R.string.goal_less_phone, FeatherSmartphone, Area.GAMING)
    Goal.BETTER_SLEEP -> GoalLook(R.string.goal_better_sleep, FeatherMoon, Area.CYAN)
    Goal.GET_FIT -> GoalLook(R.string.goal_get_fit, FeatherActivity, Area.GROW)
    Goal.READ_MORE -> GoalLook(R.string.goal_read_more, FeatherBookOpen, Area.READING)
    Goal.STUDY_BETTER -> GoalLook(R.string.goal_study_better, FeatherGraduationCap, Area.PRAYER)
    Goal.LEARN_NEW -> GoalLook(R.string.goal_learn_new, FeatherLightbulb, Area.FOCUS)
    Goal.SAVE_MONEY -> GoalLook(R.string.goal_save_money, FeatherCreditCard, Area.AMBER)
    Goal.FAMILY -> GoalLook(R.string.goal_family, FeatherUsers, Area.READING)
}

@Composable
internal fun GoalsStep(m: PlanMaker) = StepColumn {
    StepTitle(R.string.goals_title, stringResource(R.string.goals_sub))
    Goal.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { g -> GoalTile(g, g in m.goals, Modifier.weight(1f)) { m.tapGoal(g) } }
        }
    }
}

@Composable
private fun GoalTile(g: Goal, on: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val look = g.look()
    Column(
        modifier.tap(onTap, role = Role.Checkbox, focusShape = RowShapeA).semantics { selected = on }.testTag("goal_${g.name}")
            .softShadow(CardShadowA, RowShapeA).clip(RowShapeA).background(Surface)
            .then(if (on) Modifier.border(2.dp, Accent, RowShapeA) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IconCircle(look.icon, look.area, 40.dp)
            if (on) Tick()
        }
        // Two lines' room in every tile, so a long Arabic name does not make its row taller than the others.
        Text(stringResource(look.label), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = Ink, maxLines = 2)
    }
}

@Composable
internal fun Tick() {
    Box(Modifier.size(24.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
        Icon(FeatherCheck, contentDescription = null, tint = OnAccent, modifier = Modifier.size(14.dp))
    }
}

// ── Your week ──────────────────────────────────────────────────────────────────────────────────

private class DayOption(val template: DayTemplate, val tag: String, @StringRes val name: Int, @StringRes val desc: Int?)

private val DayOptions = listOf(
    DayOption(DayTemplate.STUDENT, "day_student", R.string.day_student, R.string.day_student_desc),
    DayOption(DayTemplate.WORKER, "day_worker", R.string.day_worker, R.string.day_worker_desc),
    DayOption(DayTemplate.WEEKEND, "day_weekend", R.string.week_free_most, R.string.day_weekend_desc),
    DayOption(DayTemplate.EMPTY, "day_empty", R.string.day_empty, null),
)

@Composable
internal fun WeekStep(m: PlanMaker) = StepColumn {
    StepTitle(R.string.week_title, stringResource(R.string.week_sub))
    DayOptions.forEach { o ->
        TextChoice(m.day == o.template, o.tag, stringResource(o.name), o.desc?.let { stringResource(it) }, dashed = o.template == DayTemplate.EMPTY) {
            m.chooseDay(o.template)
        }
    }
    if (MakeItMine.hasBusyDays(m.day)) {
        AppCard(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("busy_card")) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.week_busy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
                    Text(stringResource(R.string.week_busy_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d -> DayCircle(d, d in m.busy, Modifier.weight(1f)) { m.tapBusy(d) } }
                }
            }
        }
    }
}

@Composable
private fun DayCircle(d: DayOfWeek, on: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val full = d.getDisplayName(TextStyle.FULL, locale)
    Box(
        modifier.aspectRatio(1f).tap(onTap, role = Role.Checkbox, focusShape = CircleShape)
            .semantics { selected = on; contentDescription = full }.testTag("busy_${d.name}")
            .clip(CircleShape).background(if (on) Accent else Canvas),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            d.getDisplayName(TextStyle.NARROW_STANDALONE, locale), fontSize = 14.sp, fontWeight = FontWeight.Bold,
            color = if (on) OnAccent else InkSecondary, modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun TextChoice(selected: Boolean, tag: String, title: String, sub: String?, dashed: Boolean = false, onClick: () -> Unit) {
    ChoiceCard(selected, tag, onClick, dashed) { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
    }
}

// ── How hard should it be? ─────────────────────────────────────────────────────────────────────

@Composable
internal fun LevelStep(m: PlanMaker) = StepColumn {
    StepTitle(R.string.hard_title, stringResource(R.string.hard_sub))
    Level.entries.forEach { l ->
        val desc = when (l) {
            Level.EASY -> R.string.hard_easy_desc
            Level.MEDIUM -> R.string.hard_medium_desc
            Level.HARD -> R.string.hard_hard_desc
        }
        TextChoice(m.levelOrEasy == l, "level_${l.name}", stringResource(levelLabel(l)), stringResource(desc)) { m.chooseLevel(l) }
    }
}

// ── Here is your plan ──────────────────────────────────────────────────────────────────────────

private enum class Sheet { PROGRAMME, PATH }

@Composable
internal fun PlanStep(m: PlanMaker) {
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val arabic = isArabic()
    val comma = if (arabic) "، " else ", "
    StepColumn {
        val goals = m.goals.map { stringResource(it.look().label) }
        StepTitle(
            R.string.plan_title,
            if (goals.isEmpty()) stringResource(R.string.plan_sub) else stringResource(R.string.plan_sub_for, goals.joinToString(comma)),
        )
        ProgrammeCard(m, arabic) { sheet = Sheet.PROGRAMME }
        if (m.failed) {
            Text(stringResource(R.string.start_failed), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink, modifier = Modifier.testTag("plan_failed"))
        }
        PathCard(m, arabic) { sheet = Sheet.PATH }
        WeekCard(m, comma)
    }
    when (sheet) {
        Sheet.PROGRAMME -> PickSheet(
            R.string.plan_pick_programme, m.programme?.id,
            m.programmeOptions.map { Triple(it.id, it.title.of(arabic), pluralStringResource(R.plurals.programme_days, it.days, it.days)) },
            onPick = m::pickProgramme, onClose = { sheet = null },
        )
        Sheet.PATH -> PickSheet(
            R.string.plan_pick_path, m.path?.id,
            m.pathOptions.map { Triple(it.id, it.title.of(arabic), it.description.of(arabic)) },
            onPick = m::pickPath, onClose = { sheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun ProgrammeCard(m: PlanMaker, arabic: Boolean, onChange: () -> Unit) {
    val p = m.programme
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).softShadow(SlateShadow, HeroShapeA).clip(HeroShapeA).background(SlateRail)
            .padding(20.dp).testTag("plan_programme"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (p == null) stringResource(R.string.plan_programme)
                else stringResource(R.string.plan_programme_days, pluralStringResource(R.plurals.programme_days, p.days, p.days)),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SlateMuted, modifier = Modifier.weight(1f),
            )
            if (!m.full) {
                GlassPill(stringResource(if (p == null) R.string.plan_choose else R.string.plan_change), onChange, Modifier.testTag("plan_programme_change"))
            }
        }
        Text(
            p?.title?.of(arabic) ?: stringResource(R.string.plan_no_programme),
            fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = OnHero, modifier = Modifier.testTag("plan_programme_title"),
        )
        Text(
            when {
                m.full -> stringResource(R.string.start_blocked)
                p == null -> stringResource(R.string.plan_no_programme_sub)
                else -> stringResource(
                    R.string.plan_level_target, stringResource(levelLabel(m.levelOrEasy)), p.levels.getValue(m.levelOrEasy).target.of(arabic),
                )
            },
            fontSize = 15.sp, lineHeight = 22.sp, color = SlateMuted,
        )
    }
}

@Composable
private fun PathCard(m: PlanMaker, arabic: Boolean, onChange: () -> Unit) {
    val p = m.path
    val area = p?.areaOf() ?: Area.PRAYER
    AppCard(Modifier.fillMaxWidth().testTag("plan_path")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconCircle(p?.iconOf() ?: FeatherGraduationCap, area, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    p?.title?.of(arabic) ?: stringResource(R.string.plan_no_path), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.testTag("plan_path_title"),
                )
                Text(
                    if (p == null) stringResource(R.string.plan_no_path_sub)
                    else stringResource(
                        R.string.plan_path_meta, pluralStringResource(R.plurals.learn_lessons_count, p.lessons.size, p.lessons.size),
                        p.lessons.firstOrNull()?.minutes ?: 0,
                    ),
                    style = MaterialTheme.typography.bodySmall, color = InkSecondary,
                )
            }
            Text(
                stringResource(if (p == null) R.string.plan_choose else R.string.plan_change), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Area.PRAYER.strong,
                modifier = Modifier.tap(onChange, role = Role.Button).padding(vertical = 14.dp).testTag("plan_path_change"),
            )
        }
    }
}

@Composable
private fun WeekCard(m: PlanMaker, comma: String) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    AppCard(Modifier.fillMaxWidth().testTag("plan_week")) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.week_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Ink)
            val week = m.week
            DayOfWeek.entries.groupBy { week[it] ?: DayTemplate.EMPTY }.forEach { (t, days) ->
                PlanRow(templateName(t), days.joinToString(comma) { it.getDisplayName(TextStyle.SHORT_STANDALONE, locale) }, "plan_week_${t.name}")
            }
            val hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
            PlanRow(
                stringResource(R.string.me_row_lock),
                if (m.shownLock.enabled) stringResource(R.string.plan_lock_times, m.shownLock.bedtime.format(hhmm), m.shownLock.wake.format(hhmm)) else stringResource(R.string.me_off),
                "plan_lock",
            )
        }
    }
}

@Composable
private fun PlanRow(name: String, value: String, tag: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(name, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        Text(value, fontSize = 15.sp, lineHeight = 22.sp, color = InkSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f).testTag(tag))
    }
}

/** Every option as a choice row, and "Not now" last. One tap picks and closes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(
    @StringRes title: Int, chosen: String?, options: List<Triple<String, String, String>>, onPick: (String?) -> Unit, onClose: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Canvas) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp).testTag("pick_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(title), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
            options.forEach { (id, name, sub) -> TextChoice(id == chosen, "pick_$id", name, sub) { onPick(id); onClose() } }
            TextChoice(chosen == null, "pick_none", stringResource(R.string.plan_none), null, dashed = true) { onPick(null); onClose() }
        }
    }
}
