package app.dailylife.programme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.areaOf
import app.dailylife.ui.theme.iconOf

/**
 * One compact card per active run for the Today dashboard. Day numbers are recomputed whenever Today comes back to the
 * front (and at 04:00, inside the view model), so a card never shows yesterday's task. Done goes through the
 * repository exactly as on the programme page: today only, with the 04:00 cutoff.
 */
@Composable
fun ProgrammeTodayCards(vm: ProgrammesViewModel, onOpenRun: (String) -> Unit, modifier: Modifier = Modifier) {
    val ui by vm.ui.collectAsState()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (ui.active.isEmpty()) return
    var noteFor by rememberSaveable { mutableStateOf<String?>(null) }
    Column(modifier.fillMaxWidth().testTag("today_programmes"), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
        ui.active.forEach { card ->
            TodayProgrammeCard(
                card, onOpen = { onOpenRun(card.runId) },
                onToggle = {
                    if (card.progress.todayDone) vm.setDone(card.runId, false)
                    else { vm.setDone(card.runId, true); noteFor = card.runId }
                },
            )
        }
    }
    val noteCard = ui.active.firstOrNull { it.runId == noteFor && it.task != null }
    if (noteCard != null) {
        NoteSheet(
            day = noteCard.progress.day, area = noteCard.programme.areaOf(), initialNote = noteCard.todayNote,
            initialPhoto = noteCard.todayPhoto, photos = vm.photos,
            onSave = { note, photo -> vm.saveNote(noteCard.runId, note, photo); noteFor = null },
            onDismiss = { noteFor = null },
        )
    }
}

@Composable
private fun TodayProgrammeCard(card: ActiveCard, onOpen: () -> Unit, onToggle: () -> Unit) {
    val p = card.programme
    val area = p.areaOf()
    val arabic = isArabic()
    val p0 = card.progress
    val line = when {
        p0.notStarted -> stringResource(R.string.programme_starts_tomorrow)
        card.task == null -> stringResource(R.string.programme_finished_chip)
        else -> card.task.of(arabic)
    }
    val dayText = when {
        p0.notStarted -> null
        card.task == null -> null
        else -> stringResource(R.string.programme_chip_day, p0.day, p0.days)
    }
    AppCard(Modifier.fillMaxWidth().testTag("today_programme_${card.runId}"), RowShapeA) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(onOpen), horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconCircle(p.iconOf(), area, 48.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.title.of(arabic), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                    if (dayText != null) {
                        Text(dayText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = area.strong, modifier = Modifier.testTag("today_programme_day_${card.runId}"))
                    }
                    Text(line, fontSize = 13.sp, color = InkSecondary, maxLines = 2, modifier = Modifier.testTag("today_programme_task_${card.runId}"))
                }
            }
            // Before the run begins and after its last day there is nothing to tick.
            if (card.task != null) DoneCircle(p0.todayDone, area, card.runId, onToggle)
        }
    }
}

@Composable
private fun DoneCircle(done: Boolean, area: Area, runId: String, onToggle: () -> Unit) {
    val label = stringResource(if (done) R.string.programme_undo else R.string.programme_done)
    Box(
        Modifier.size(48.dp).tap(onToggle, haptic = true, role = Role.Button, focusShape = CircleShape)
            .semantics { contentDescription = label }.testTag("today_programme_done_$runId"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).then(if (done) Modifier.background(area.strong) else Modifier.border(2.dp, area.strong, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(FeatherCheck, null, tint = OnHero, modifier = Modifier.size(18.dp))
        }
    }
}
