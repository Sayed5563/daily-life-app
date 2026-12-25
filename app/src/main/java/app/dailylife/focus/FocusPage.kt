package app.dailylife.focus

import app.dailylife.ui.keptState
import app.dailylife.ui.motion.growsInto
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.focus.FocusBlocks
import app.dailylife.core.focus.FocusPhase
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.focus.FocusState
import app.dailylife.core.settings.Feature
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.things.Thing
import app.dailylife.me.duration
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherPause
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherTarget
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Good
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.thin
import app.dailylife.wake.clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the focus page starts from when there is nothing yet: the three of the first alarm app. */
internal enum class FocusIdea(val label: Int, val plan: FocusPlan) {
    STUDY(R.string.focus_study, FocusPlan(false, 300, FocusBlocks(50, 10, 20, 4))),
    READING(R.string.focus_reading, FocusPlan(false, 60, FocusBlocks(25, 5, 15, 4))),
    PHONE(R.string.focus_phone, FocusPlan(true, 60)),
}

/** The focus tracker: what runs now, and today's time for every thing that has a goal or a limit. */
@Composable
fun FocusPage(container: AppContainer, onEdit: (String) -> Unit, onAdd: () -> Unit) {
    val tracker = container.focus
    val state by tracker.state.collectAsState()
    val settings by container.settings.settings.collectAsState(null)
    val s = settings ?: return
    val zone = s.place?.zone ?: container.clock.zone
    val scope = rememberCoroutineScope()
    val go = { block: suspend () -> Unit -> scope.launch { block() }; Unit }
    var now by remember { mutableStateOf(tracker.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, state.run) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Looking at the page answers the question whether it goes on.
            if (state.run?.phase == FocusPhase.FREE && Duration.between(state.run!!.seen, tracker.now()) > Duration.ofMinutes(5)) tracker.seen() else tracker.catchUp()
            while (true) {
                now = tracker.now()
                val ends = state.run?.ends
                if (state.run?.phase == FocusPhase.FOCUS && ends != null && now >= ends) tracker.rang()
                delay(500)
            }
        }
    }
    val things = s.things.filter { it.focus != null }
    val run = state.run
    if (run != null) RunCard(state, things.firstOrNull { it.id == run.thing }, now, tracker, go)
    val names = LocalContext.current
    if (things.isEmpty()) {
        EmptyCard(FeatherTarget, stringResource(R.string.focus_none), stringResource(R.string.focus_none_sub), "focus_none", Modifier.appearIn(0)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FocusIdea.entries.forEach { idea ->
                    SecondaryPill(stringResource(idea.label), Area.PRAYER, {
                        val thing = Thing(UUID.randomUUID().toString(), names.getString(idea.label), focus = idea.plan)
                        go { container.settings.update { it.copy(things = it.things + thing) } }
                    }, Modifier.fillMaxWidth().testTag("focus_idea_${idea.name}"))
                }
                PrimaryPill(stringResource(R.string.focus_own), onAdd, Modifier.fillMaxWidth().testTag("focus_add"), icon = FeatherPlus)
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            things.forEachIndexed { i, t ->
                key(t.id) { FocusRow(t, state, now, zone, run?.thing == t.id, { onEdit(t.id) }, { go { tracker.start(t.id) } }, Modifier.appearIn(i)) }
            }
        }
        SecondaryPill(stringResource(R.string.focus_own), Area.PRAYER, onAdd, Modifier.fillMaxWidth().testTag("focus_add"), icon = FeatherPlus)
    }
    if (shows(Feature.GAMING)) Gaming(container, s.gamingMinutes, zone)
}

@Composable
private fun RunCard(s: FocusState, thing: Thing?, now: Instant, tracker: FocusTracker, go: (suspend () -> Unit) -> Unit) {
    val r = s.run ?: return
    val over = r.phase == FocusPhase.BREAK && r.ends != null && now >= r.ends
    val left = r.ends?.let { Duration.between(now, it).coerceAtLeast(Duration.ZERO) }
    AppCard(Modifier.fillMaxWidth().testTag("focus_run")) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(thing?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink, textAlign = TextAlign.Center)
                Text(
                    stringResource(
                        when {
                            over -> R.string.focus_say_back
                            r.phase == FocusPhase.BREAK -> R.string.focus_break
                            r.phase == FocusPhase.PAUSED -> R.string.focus_paused
                            else -> R.string.focus_on
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge, color = if (r.phase == FocusPhase.BREAK) Good else AccentText, modifier = Modifier.testTag("focus_phase"),
                )
            }
            val shown = left ?: r.left ?: if (r.phase == FocusPhase.PAUSED) s.spans.lastOrNull { it.thing == r.thing }?.let { Duration.between(it.start, it.end) } ?: Duration.ZERO else Duration.between(r.since, now)
            Text(clock(shown), style = MaterialTheme.typography.thin(if (shown >= Duration.ofHours(1)) 64 else 84), color = Ink, maxLines = 1, modifier = Modifier.testTag("focus_clock"))
            val blocks = thing?.focus?.blocks
            if (blocks != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // The dots until the longer break.
                val done = (r.block - if (r.phase == FocusPhase.BREAK) 0 else 1).coerceAtLeast(0)
                val lit = if (done > 0 && done % blocks.longEvery == 0 && r.phase == FocusPhase.BREAK) blocks.longEvery else done % blocks.longEvery
                repeat(blocks.longEvery) { Box(Modifier.size(10.dp).clip(CircleShape).background(if (it < lit) Accent else ProgressTrack)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    r.phase == FocusPhase.BREAK -> {
                        PrimaryPill(stringResource(R.string.focus_next), { go { tracker.start(r.thing) } }, Modifier.weight(1f).testTag("focus_next"), icon = FeatherPlay, haptic = true)
                        SecondaryPill(stringResource(R.string.focus_longer), Area.PRAYER, { go { tracker.longerBreak() } }, Modifier.testTag("focus_longer"))
                    }
                    r.phase == FocusPhase.PAUSED -> PrimaryPill(stringResource(R.string.focus_resume), { go { tracker.resume() } }, Modifier.weight(1f).testTag("focus_resume"), icon = FeatherPlay, haptic = true)
                    else -> {
                        PrimaryPill(stringResource(R.string.focus_pause), { go { tracker.pause() } }, Modifier.weight(1f).testTag("focus_pause"), icon = FeatherPause, haptic = true)
                        if (r.phase == FocusPhase.FOCUS) SecondaryPill(stringResource(R.string.focus_to_break), Area.PRAYER, { go { tracker.endBlock() } }, Modifier.testTag("focus_to_break"))
                    }
                }
            }
            SecondaryPill(stringResource(R.string.focus_finish), Area.GAMING, { go { tracker.done() } }, Modifier.fillMaxWidth().testTag("focus_finish"))
        }
    }
}

@Composable
private fun FocusRow(t: Thing, s: FocusState, now: Instant, zone: ZoneId, running: Boolean, onEdit: () -> Unit, onStart: () -> Unit, modifier: Modifier) {
    val plan = t.focus ?: return
    val today = s.day(now, zone)
    val minutes = s.spent(t.id, today, now, zone).toMinutes().toInt()
    val over = plan.limit && minutes > plan.minutes
    val met = !plan.limit && minutes >= plan.minutes
    AppCard(modifier.fillMaxWidth(), RowShapeA) {
        Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.growsInto("today/thing/${t.id}").weight(1f).tap(onEdit, role = Role.Button, focusShape = RowShapeA).padding(18.dp).testTag("focus_thing_${t.id}"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(focusText(t, minutes), style = MaterialTheme.typography.bodyMedium, color = if (over) Area.GAMING.strong else if (met) Good else InkSecondary, modifier = Modifier.testTag("focus_text_${t.id}"))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(ProgressTrack)) {
                    Box(Modifier.fillMaxWidth((minutes.toFloat() / plan.minutes).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(if (over) Area.GAMING.strong else if (met) Good else Accent))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    // The week, today last.
                    for (back in 6L downTo 0) {
                        val ok = s.met(t.id, today.minusDays(back), now, zone)
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok == true) Good else if (ok == false) ProgressTrack else Inset))
                    }
                    val streak = s.streak(t.id, now, zone)
                    if (streak > 1) Text(pluralStringResource(R.plurals.focus_streak, streak, streak), style = MaterialTheme.typography.bodySmall, color = InkSecondary, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (!running) RoundButton(FeatherPlay, stringResource(R.string.focus_start, t.name), "focus_start_${t.id}", fill = Accent, tint = OnAccent, size = 52.dp, onClick = onStart)
        }
    }
}

/** "1h 20m of 5h", or "at most 1h: 20m so far". */
@Composable
internal fun focusText(t: Thing, minutes: Int): String {
    val plan = t.focus ?: return ""
    return stringResource(if (plan.limit) R.string.focus_of_limit else R.string.focus_of_goal, duration(minutes), duration(plan.minutes))
}

/** Only the number: the gaming rule on Today is what decides. */
@Composable
private fun Gaming(container: AppContainer, allowed: Int, zone: ZoneId) {
    val today = container.clock.instant().atZone(zone).toLocalDate()
    val used = keptState("used_$today") { container.logs.logs(today, today).map { l -> GamingBudget.used(l.limits.map { it.second }) } }.value ?: 0
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Row(Modifier.fillMaxWidth().padding(18.dp).testTag("focus_gaming"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconCircle(FeatherMonitor, Area.GAMING, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tile_gaming), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(stringResource(R.string.focus_of_limit, duration(used), duration(allowed)), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                Text(stringResource(R.string.focus_gaming_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }
        }
    }
}

/** Today's focus time of [t], for its line on the Today page; null without a goal or limit. */
@Composable
internal fun rememberFocusLine(container: AppContainer, t: Thing): String? {
    if (t.focus == null || !shows(Feature.FOCUS)) return null
    val state by container.focus.state.collectAsState()
    var now by remember { mutableStateOf(container.focus.now()) }
    LaunchedEffect(state) { while (true) { now = container.focus.now(); delay(20_000) } }
    val settings by container.settings.settings.collectAsState(null)
    val zone = settings?.place?.zone ?: container.clock.zone
    return focusText(t, state.spent(t.id, state.day(now, zone), now, zone).toMinutes().toInt())
}
