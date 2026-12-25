package app.dailylife.programme

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.Topic
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroFaint
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.iconOf

/** True when the current layout runs right to left, which is how the app shows Arabic. */
@Composable
internal fun isArabic(): Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl

@StringRes
internal fun topicLabel(topic: Topic): Int = when (topic) {
    Topic.SLEEP -> R.string.topic_sleep
    Topic.SCREENS -> R.string.topic_screens
    Topic.BODY -> R.string.topic_body
    Topic.MIND -> R.string.topic_mind
    Topic.SKILLS -> R.string.topic_skills
    Topic.PEOPLE -> R.string.topic_people
}

@StringRes
internal fun levelLabel(level: Level): Int = when (level) {
    Level.EASY -> R.string.level_easy
    Level.MEDIUM -> R.string.level_medium
    Level.HARD -> R.string.level_hard
}

/** "Sleep · Medium" style line for the hero card. */
@Composable
private fun topicAndLevel(p: Programme, level: Level): String {
    val topic = p.topic?.let { stringResource(topicLabel(it)) }
    val lvl = stringResource(levelLabel(level))
    return if (topic == null) lvl else stringResource(R.string.programme_meta, topic, lvl)
}

@Composable
private fun dayChipText(card: ActiveCard): String = when {
    card.progress.notStarted -> stringResource(R.string.programme_starts_tomorrow)
    card.progress.over -> stringResource(R.string.programme_finished_chip)
    else -> stringResource(R.string.programme_chip_day, card.progress.day, card.progress.days)
}

@Composable
private fun todayLine(card: ActiveCard, arabic: Boolean): String? {
    val task = card.task?.of(arabic) ?: return null
    return if (card.progress.todayDone) stringResource(R.string.programme_today_task_done, task)
    else stringResource(R.string.programme_today_task, task)
}

/** One bar per day: done solid, missed faint, today outlined, future fainter still. */
@Composable
fun DotStrip(runId: String, dots: List<DotState>, modifier: Modifier = Modifier) {
    val gap = if (dots.size > 14) 3.dp else 6.dp
    Row(modifier.fillMaxWidth().testTag("programme_dots_$runId"), horizontalArrangement = Arrangement.spacedBy(gap)) {
        dots.forEach { state ->
            val shape = RoundedCornerShape(percent = 50)
            val label = stringResource(
                when (state) {
                    DotState.DONE -> R.string.dot_done
                    DotState.MISSED -> R.string.dot_missed
                    DotState.TODAY -> R.string.dot_today
                    DotState.FUTURE -> R.string.dot_future
                },
            )
            val look = when (state) {
                DotState.DONE -> Modifier.background(OnHero, shape)
                DotState.MISSED -> Modifier.background(OnHeroSoft, shape)
                DotState.TODAY -> Modifier.border(2.dp, OnHero, shape)
                DotState.FUTURE -> Modifier.background(OnHeroFaint, shape)
            }
            Box(
                Modifier.weight(1f).height(12.dp).then(look)
                    .semantics { contentDescription = label }
                    .testTag("dot_${state.name.lowercase()}"),
            )
        }
    }
}

/** The first active run: a hero card in its area colour. */
@Composable
fun ProgrammeHero(card: ActiveCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = card.programme
    val arabic = isArabic()
    HeroCard(p.areaOf(), modifier.fillMaxWidth().tap(onClick).testTag("programme_card_${card.runId}")) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    topicAndLevel(p, card.level), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OnHeroMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    dayChipText(card), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OnHero,
                    modifier = Modifier.clip(CircleShape).background(OnHeroSoft).padding(horizontal = 12.dp, vertical = 6.dp).testTag("programme_chip_${card.runId}"),
                )
            }
            Text(p.title.of(arabic), style = MaterialTheme.typography.cardTitle.copy(fontSize = 22.sp), color = OnHero)
            todayLine(card, arabic)?.let {
                Text(it, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OnHeroMuted, modifier = Modifier.testTag("programme_task_${card.runId}"))
            }
            DotStrip(card.runId, card.dots, Modifier.padding(top = 4.dp))
            Text(
                stringResource(R.string.programme_stats, card.progress.done, card.progress.missed),
                fontSize = 13.sp, fontWeight = FontWeight.Medium, color = OnHero,
            )
        }
    }
}

/** Any further active run: a white row. */
@Composable
fun ProgrammeRow(card: ActiveCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = card.programme
    val area = p.areaOf()
    val arabic = isArabic()
    AppCard(modifier.fillMaxWidth().tap(onClick).testTag("programme_card_${card.runId}"), RowShapeA) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(p.iconOf(), area, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.title.of(arabic), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    todayLine(card, arabic) ?: dayChipText(card), fontSize = 13.sp, color = InkSecondary, maxLines = 2,
                    modifier = Modifier.testTag("programme_task_${card.runId}"),
                )
            }
            Text(
                stringResource(R.string.programme_done_of, card.progress.done, card.progress.days),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, color = area.strong,
            )
        }
    }
}

/** A programme in the library list. */
@Composable
fun LibraryRow(p: Programme, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val arabic = isArabic()
    val days = pluralStringResource(R.plurals.programme_days, p.days, p.days)
    val meta = p.topic?.let { stringResource(R.string.programme_meta, days, stringResource(topicLabel(it))) } ?: days
    AppCard(modifier.fillMaxWidth().tap(onClick).testTag("library_row_${p.id}"), RowShapeA) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(p.iconOf(), p.areaOf(), 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.title.of(arabic), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(stringResource(R.string.programme_library_sub, meta), fontSize = 13.sp, color = InkSecondary)
            }
        }
    }
}

/** "All" plus the topics present; the chosen one is black with white text. [selected] null means All. */
@Composable
fun TopicPills(topics: List<Topic>, selected: Topic?, onSelect: (Topic?) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoicePill(stringResource(R.string.topic_all), selected == null, "topic_ALL") { onSelect(null) }
        topics.forEach { t -> ChoicePill(stringResource(topicLabel(t)), selected == t, "topic_${t.name}") { onSelect(t) } }
    }
}

@Composable
internal fun ChoicePill(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Text(
        label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) OnAccent else Ink,
        modifier = Modifier.clip(shape).tap(onClick, role = Role.Tab, focusShape = shape)
            .background(if (on) Accent else Surface, shape).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { selected = on }
            .testTag(tag),
    )
}

/** Grow's two programme sections: My programmes (active runs) and Start a programme (topic pills and library). */
@Composable
fun ProgrammesSections(
    vm: ProgrammesViewModel,
    onOpenRun: (String) -> Unit,
    onOpenStart: (String) -> Unit,
) {
    val ui by vm.ui.collectAsState()
    // Coming back to the app (maybe days later) recomputes the day numbers.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var topicName by rememberSaveable { mutableStateOf<String?>(null) }
    val topic = ui.topics.firstOrNull { it.name == topicName }
    val shown = if (topic == null) ui.library else ui.library.filter { it.topic == topic }
    val activeIds = ui.active.associate { it.programme.id to it.runId }

    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.grow_programmes_title), style = MaterialTheme.typography.cardTitle, color = Ink)
            Text(
                stringResource(R.string.grow_programmes_count, ui.active.size, ProgrammeRules.MAX_ACTIVE),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                modifier = Modifier.testTag("programmes_count"),
            )
        }
        Column(Modifier.fillMaxWidth().testTag("programmes_active"), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
            ui.active.forEachIndexed { i, card ->
                if (i == 0) ProgrammeHero(card, { onOpenRun(card.runId) }) else ProgrammeRow(card, { onOpenRun(card.runId) })
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
        Text(
            stringResource(R.string.grow_start_programme), style = MaterialTheme.typography.cardTitle, color = Ink,
            modifier = Modifier.padding(horizontal = Spacing.Screen),
        )
        TopicPills(ui.topics, topic, { topicName = it?.name }, Modifier.padding(horizontal = Spacing.Screen))
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
            shown.forEach { p ->
                key(p.id) { LibraryRow(p, { activeIds[p.id]?.let(onOpenRun) ?: onOpenStart(p.id) }) }
            }
        }
    }
}
