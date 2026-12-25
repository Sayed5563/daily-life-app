package app.dailylife.wake

import app.dailylife.ui.nav.Routes
import app.dailylife.ui.motion.growsInto
import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.Mark
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.Segments
import app.dailylife.ui.components.TabPage
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.Message
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherAlarm
import app.dailylife.ui.nav.FeatherBell
import app.dailylife.ui.nav.FeatherBellOff
import app.dailylife.ui.nav.FeatherLayers
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherScan
import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.nav.FeatherTrash
import app.dailylife.ui.nav.FeatherVolume
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.thin
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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

/** What an alarm that was just set will do: skipped comes first, so it is never a surprise in the morning. */
private fun setText(r: Resources, wake: WakeAlarms, id: Int, at: Instant?): String? {
    val alarm = wake.alarms.value.firstOrNull { it.id == id }
    val skipped = alarm?.let(wake::skipped)
    return if (skipped != null) skipText(r, wake, skipped)
    else at?.let { r.getString(R.string.wake_rings_in, lengthText(r, Duration.between(wake.now(), it))) }
}

@Composable
internal fun rememberSaid(wake: WakeAlarms): (id: Int, at: Instant?) -> Unit {
    val messages = LocalMessages.current
    val resources = LocalContext.current.resources
    return { id, at -> setText(resources, wake, id, at)?.let { messages.show(Message(it, mergeKey = null)) } }
}

enum class WakeTab { ALARMS, FOCUS, TIMER }

/** The Alarm page: the list, the focus tracker and the quick timer. [focus] is the tracker's own page. */
@Composable
fun WakePage(
    wake: WakeAlarms, onAdd: () -> Unit, onEdit: (Int) -> Unit, onSettings: () -> Unit,
    first: WakeTab? = null, onTab: (WakeTab) -> Unit = {}, focus: @Composable () -> Unit = {}, ideas: @Composable () -> Unit = {},
) {
    val tabs = WakeTab.entries.filter { (it != WakeTab.FOCUS || shows(Feature.FOCUS)) && (it != WakeTab.TIMER || shows(Feature.TIMER)) }
    var own by rememberSaveable { mutableStateOf(WakeTab.ALARMS) }
    val tab = (first ?: own).takeIf { it in tabs } ?: WakeTab.ALARMS
    val context = LocalContext.current
    val alarms by wake.alarms.collectAsState()
    val rules by wake.settings.rules.collectAsState()
    val now = rememberNow(wake)
    val next = remember(alarms, rules, now) { wake.next() }
    Box(Modifier.fillMaxSize()) {
        TabPage(
            stringResource(R.string.wake_title), "wake_list", bottom = if (tab == WakeTab.ALARMS) 104.dp else 32.dp,
            sub = when {
                tab != WakeTab.ALARMS -> null
                next == null -> stringResource(R.string.wake_none_set)
                else -> stringResource(R.string.wake_rings_in, lengthText(context.resources, Duration.between(now, next.second)))
            },
            subTag = "wake_rings_in",
            actions = { RoundButton(FeatherSettings, stringResource(R.string.wake_settings), "wake_settings_open", onClick = onSettings) },
        ) {
            if (tabs.size > 1) Segments(tabs, tab, "wake_tab", {
                stringResource(
                    when (it) {
                        WakeTab.ALARMS -> R.string.wake_title
                        WakeTab.FOCUS -> R.string.focus_title
                        WakeTab.TIMER -> R.string.timer_title
                    },
                )
            }) { own = it; onTab(it) }
            when (tab) {
                WakeTab.ALARMS -> AlarmList(wake, onAdd, onEdit, ideas)
                WakeTab.FOCUS -> focus()
                WakeTab.TIMER -> TimerTab(wake)
            }
        }
        if (tab == WakeTab.ALARMS && alarms.any { !it.timer }) {
            val add = stringResource(R.string.wake_add)
            Box(
                Modifier.align(Alignment.BottomEnd).padding(20.dp).growsInto(Routes.WAKE_NEW).tap(onAdd, haptic = true, role = Role.Button, focusShape = RoundedCornerShape(24.dp))
                    .size(64.dp).clip(RoundedCornerShape(24.dp)).background(Accent).semantics { contentDescription = add }.testTag("wake_add"),
                contentAlignment = Alignment.Center,
            ) { Icon(FeatherPlus, null, tint = OnAccent, modifier = Modifier.size(28.dp)) }
        }
    }
}

@Composable
private fun AlarmList(wake: WakeAlarms, onAdd: () -> Unit, onEdit: (Int) -> Unit, ideas: @Composable () -> Unit) {
    val context = LocalContext.current
    val all by wake.alarms.collectAsState()
    val rules by wake.settings.rules.collectAsState()
    val alarms = all.filter { !it.timer }
    val now = rememberNow(wake)
    // Worked out here and handed to each row, so the notes follow a change of the rules, and the clock, at once.
    val skips = remember(all, rules, now) { alarms.associate { it.id to wake.skipped(it) } }
    val said = rememberSaid(wake)
    val problems = rememberWakeProblems()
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
    ideas()
    if (shows(Feature.QUICK_ALARMS)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QUICK.forEach { minutes ->
            Box(
                Modifier.weight(1f).tap({ quick(wake, minutes)?.let { (id, at) -> said(id, at) } }, haptic = true, role = Role.Button, focusShape = RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp)).background(Surface).heightIn(min = 56.dp).testTag("wake_quick_$minutes"),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.wake_quick, minutes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink) }
        }
    }
    val profile = rules.profile
    if (profile != null && shows(Feature.PROFILES)) Mark(FeatherLayers, stringResource(R.string.wake_profile_on, profile.name), Area.PRAYER.strong, Modifier.padding(horizontal = 4.dp).testTag("wake_profile_on"))
    if (alarms.isEmpty()) {
        EmptyCard(FeatherAlarm, stringResource(R.string.wake_none), stringResource(R.string.wake_none_sub), "wake_none", Modifier.appearIn(0)) {
            PrimaryPill(stringResource(R.string.wake_add), onAdd, Modifier.testTag("wake_add"), icon = FeatherPlus)
        }
        return
    }
    val messages = LocalMessages.current
    val deleted = stringResource(R.string.msg_deleted)
    val undo = stringResource(R.string.msg_undo)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        alarms.sortedWith(compareBy({ it.time }, { it.id })).forEach { a ->
            key(a.id) {
                Swipe("wake_swipe_${a.id}", {
                    wake.delete(a.id)
                    messages.show(Message(deleted, undo, { wake.restore(a) }, "wake"))
                }) { AlarmRow(a, skips[a.id], wake, onEdit) { on -> said(a.id, wake.setOn(a.id, on)) } }
            }
        }
    }
}

private val QUICK = listOf(5, 10, 15)

/** An alarm that rings once, in [minutes] full minutes or a few seconds more. */
internal fun quick(wake: WakeAlarms, minutes: Int): Pair<Int, Instant?>? {
    val at = wake.now().plusSeconds(minutes * 60L + 59).atZone(ZoneId.systemDefault()).truncatedTo(ChronoUnit.MINUTES)
    val d = wake.settings.defaults.value
    val before = wake.alarms.value.map { it.id }.toSet()
    // Its gentle sound before would be playing at once.
    val rings = wake.save(WakeAlarm(0, LocalTime.of(at.hour, at.minute), snoozeMinutes = d.snoozeMinutes, extras = d.extras.copy(preMinutes = 0)))
    return wake.alarms.value.firstOrNull { it.id !in before }?.let { it.id to rings }
}

/** Pulled to the side it is deleted; Undo brings it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Swipe(tag: String, onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.4f })
    LaunchedEffect(state.currentValue) { if (state.currentValue != SwipeToDismissBoxValue.Settled) onDelete() }
    SwipeToDismissBox(
        state, modifier = Modifier.testTag(tag),
        backgroundContent = {
            val start = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().clip(RowShapeA).background(Area.GAMING.tint).padding(horizontal = 24.dp),
                contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(FeatherTrash, null, tint = Area.GAMING.strong, modifier = Modifier.size(24.dp)) }
        },
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmRow(a: WakeAlarm, skipped: WakeAlarms.Skipped?, wake: WakeAlarms, onEdit: (Int) -> Unit, onSwitch: (Boolean) -> Unit) {
    val resources = LocalContext.current.resources
    AppCard(Modifier.growsInto("wake/edit/${a.id}").fillMaxWidth(), RowShapeA) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.tap({ onEdit(a.id) }, focusShape = RowShapeA).weight(1f).alpha(if (a.on) 1f else 0.5f)
                    .padding(start = 20.dp, top = 14.dp, bottom = 14.dp).testTag("wake_alarm_${a.id}"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(a.time.format(WakeTime), style = MaterialTheme.typography.thin(if (hour24) 46 else 40), color = Ink, maxLines = 1)
                Text(
                    listOf(a.name, whenText(a, wake)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                )
                Marks(a)
            }
            val label = a.time.format(WakeTime)
            AppSwitch(a.on, onSwitch, Modifier.semantics { contentDescription = label }.testTag("wake_on_${a.id}"))
        }
        skipped?.let { s ->
            Notice(
                if (s.why == app.dailylife.core.wake.WakeSkip.QUIET) FeatherMoon else FeatherBellOff, skipText(resources, wake, s), "wake_skip_${a.id}",
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
        }
    }
}

/** Small signs of what is special about an alarm. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Marks(a: WakeAlarm) {
    val e = a.extras
    val marks = buildList {
        if (a.category != WakeCategory.PERSONAL) add(a.category.icon() to categoryName(a.category))
        if (a.important) add(FeatherStar to stringResource(R.string.wake_important))
        when (e.task) {
            WakeTaskKind.NONE -> Unit
            WakeTaskKind.QR -> add(FeatherScan to taskName(e.task))
            else -> add(FeatherActivity to taskName(e.task))
        }
        if (e.preMinutes > 0) add(FeatherBell to stringResource(R.string.wake_mark_before, e.preMinutes))
        if (e.after != null) add(FeatherVolume to stringResource(R.string.wake_after))
    }
    if (marks.isEmpty()) return
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        marks.forEach { (icon, text) -> Mark(icon, text) }
    }
}

@Composable
internal fun WakeSection(title: Int, sub: Int? = null, content: @Composable () -> Unit) {
    app.dailylife.ui.components.Group(stringResource(title), sub?.let { stringResource(it) }, content)
}
