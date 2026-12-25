package app.dailylife.programme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import java.time.LocalTime
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.areaOf

/** The state of a calendar day, readable by tests: DONE, MISSED, TODAY or FUTURE. */
val CalendarDayState = SemanticsPropertyKey<String>("CalendarDayState")
private var SemanticsPropertyReceiver.calendarDayState by CalendarDayState

private val HeaderShape32 = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)

/**
 * One run: header, today card with Done, the honest calendar, notes and Stop. Past days can't be changed.
 * When the run is finished and its Finished screen hasn't been seen, [onFinished] is called once to show it.
 */
@Composable
fun ProgrammeScreen(vm: ProgrammeViewModel, onBack: () -> Unit, onFinished: () -> Unit) {
    val ui by vm.ui.collectAsState()
    // Coming back to the app (maybe days later) recomputes the day and finishes a run whose last day has passed.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refresh() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val run = ui.run
    var stopping by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(run?.state, run?.finishSeen) {
        if (run != null && run.state == RunState.FINISHED && !run.finishSeen) onFinished()
        else if (run != null && run.state == RunState.STOPPED && stopping) onBack()
    }
    val progress = ui.progress
    if (run == null || progress == null) {
        Box(Modifier.fillMaxSize().room().testTag("programme_screen"))
        return
    }

    val p = run.programme
    val area = p.areaOf()
    val arabic = isArabic()
    val active = run.state == RunState.ACTIVE
    var sheet by rememberSaveable { mutableStateOf(false) }
    var confirmStop by rememberSaveable { mutableStateOf(false) }
    var viewDay by rememberSaveable { mutableStateOf<Int?>(null) }
    val todayRecord = run.days[progress.day]

    Column(
        Modifier.fillMaxSize().room().verticalScroll(rememberScrollState()).testTag("programme_screen"),
    ) {
        Header(ui, area, onBack)
        Column(Modifier.padding(horizontal = Spacing.Screen, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (active) {
                if (ui.today != null) {
                    TodayCard(
                        day = progress.day, today = ui.today!!, area = area, arabic = arabic, done = progress.todayDone,
                        onDone = { vm.setDone(true); sheet = true },
                        onUndo = { vm.setDone(false) },
                        onNote = { sheet = true },
                    )
                } else if (progress.notStarted) {
                    AppCard(Modifier.fillMaxWidth().testTag("programme_starts_tomorrow")) {
                        Text(
                            stringResource(R.string.programme_starts_tomorrow_card), fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            color = Ink, modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            }
            if (active) {
                ReminderRow(
                    p, run.reminder?.let { it.hour * 60 + it.minute } ?: NO_REMINDER,
                    onChange = { vm.setReminder(if (it == NO_REMINDER) null else LocalTime.of(it / 60, it % 60)) },
                    tag = "programme_reminder",
                )
            }
            CalendarCard(ui, area) { viewDay = it }
            if (ui.notes.isNotEmpty()) NotesSection(ui, area, vm.photos, arabic)
            if (active) {
                Text(
                    stringResource(R.string.programme_stop), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().tap({ confirmStop = true }, role = Role.Button).padding(12.dp).testTag("programme_stop"),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (sheet && active && ui.today != null) {
        NoteSheet(
            day = progress.day, area = area, initialNote = todayRecord?.note, initialPhoto = todayRecord?.photo, photos = vm.photos,
            onSave = { note, photo -> vm.saveNote(note, photo); sheet = false },
            onDismiss = { sheet = false },
        )
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(R.string.programme_stop_title)) },
            text = { Text(stringResource(R.string.programme_stop_body)) },
            confirmButton = {
                TextButton({ confirmStop = false; stopping = true; vm.stop() }, Modifier.testTag("programme_stop_confirm")) {
                    Text(stringResource(R.string.programme_stop_confirm), color = Ink)
                }
            },
            dismissButton = {
                TextButton({ confirmStop = false }, Modifier.testTag("programme_stop_cancel")) {
                    Text(stringResource(R.string.programme_cancel), color = InkSecondary)
                }
            },
        )
    }
    viewDay?.let { d ->
        val record = run.days[d]
        AlertDialog(
            onDismissRequest = { viewDay = null },
            title = { Text(stringResource(R.string.note_sheet_title, d)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("day_view")) {
                    val bmp = rememberPhoto(vm.photos, record?.photo, 800)
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), stringResource(R.string.note_photo_desc, d), contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    Text(
                        record?.note ?: stringResource(R.string.programme_no_note), color = if (record?.note == null) InkSecondary else Ink,
                        modifier = Modifier.testTag("day_view_note"),
                    )
                }
            },
            confirmButton = {
                TextButton({ viewDay = null }, Modifier.testTag("day_view_close")) { Text(stringResource(R.string.note_close), color = Ink) }
            },
        )
    }
}

@Composable
private fun Header(ui: ProgrammeUi, area: Area, onBack: () -> Unit) {
    val run = ui.run!!
    val progress = ui.progress!!
    val p = run.programme
    val arabic = isArabic()
    val topic = p.topic?.let { stringResource(topicLabel(it)) }
    val days = pluralStringResource(R.plurals.programme_days, p.days, p.days)
    val level = stringResource(levelLabel(run.level))
    val meta = listOfNotNull(topic, level, days).joinToString(" · ")
    // Days that have fully happened (plus today if ticked), so "3 / 4" on day 5 reads honestly.
    val elapsed = when (run.state) {
        RunState.ACTIVE -> if (progress.notStarted) 0 else (progress.day - 1 + if (progress.todayDone) 1 else 0).coerceAtMost(p.days)
        RunState.STOPPED -> (run.stoppedDay ?: 0).coerceAtMost(p.days)
        RunState.FINISHED -> p.days
    }
    Column(
        Modifier.fillMaxWidth().background(area.fill, HeaderShape32).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.tap(onBack, role = Role.Button).padding(vertical = 4.dp).testTag("programme_back"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FeatherChevronLeft, contentDescription = null, tint = OnHeroMuted, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.start_back), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OnHeroMuted)
        }
        Text(meta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = OnHeroMuted)
        Text(p.title.of(arabic), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = OnHero)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.programme_ratio, ui.doneCount, elapsed), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = OnHero,
                    modifier = Modifier.testTag("programme_ratio"),
                )
                Text(stringResource(R.string.programme_days_so_far), fontSize = 13.sp, color = OnHeroMuted)
            }
            val chip = when {
                run.state == RunState.FINISHED -> stringResource(R.string.programme_finished_chip)
                run.state == RunState.STOPPED -> stringResource(R.string.programme_stopped_chip)
                progress.notStarted -> stringResource(R.string.programme_starts_tomorrow)
                else -> stringResource(R.string.programme_chip_day, progress.day, progress.days)
            }
            Text(
                chip, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = OnHero,
                modifier = Modifier.clip(CircleShape).background(OnHeroSoft).padding(horizontal = 12.dp, vertical = 6.dp).testTag("programme_day_chip"),
            )
        }
    }
}

@Composable
private fun TodayCard(
    day: Int, today: TodayContent, area: Area, arabic: Boolean, done: Boolean,
    onDone: () -> Unit, onUndo: () -> Unit, onNote: () -> Unit,
) {
    AppCard(Modifier.fillMaxWidth().testTag("programme_today")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.programme_today_label, day), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = area.strong)
            Text(today.task.of(arabic), fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.testTag("programme_task"))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(area.tint).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.programme_why_label), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = area.strong)
                Text(today.why.of(arabic), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Canvas).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.programme_tip_label), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkSecondary)
                Text(today.tip.of(arabic), fontSize = 15.sp, color = Ink)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryPill(
                    stringResource(if (done) R.string.programme_done_check else R.string.programme_done),
                    onClick = if (done) onUndo else onDone, haptic = true,
                    modifier = Modifier.weight(1f).testTag("programme_done"),
                )
                SecondaryPill(
                    stringResource(R.string.programme_add_note), area, onClick = onNote,
                    modifier = Modifier.weight(1f).testTag("programme_note"),
                )
            }
            if (done) {
                Text(
                    stringResource(R.string.programme_undo), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().tap(onUndo, role = Role.Button).padding(6.dp).testTag("programme_undo"),
                )
            }
        }
    }
}

@Composable
private fun CalendarCard(ui: ProgrammeUi, area: Area, onOpenDay: (Int) -> Unit) {
    val run = ui.run!!
    val p = run.programme
    AppCard(Modifier.fillMaxWidth().testTag("programme_calendar")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.programme_calendar_title, p.days), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            ui.cells.chunked(7).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { cell -> DayTile(cell, area, onOpenDay, Modifier.weight(1f)) }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                stringResource(R.string.programme_legend, ProgrammeRules.badgeNeeded(p.days), p.days),
                fontSize = 13.sp, color = InkSecondary, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun DayTile(cell: CalendarCell, area: Area, onOpenDay: (Int) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val look = when (cell.state) {
        DotState.DONE -> Modifier.background(area.fill, shape)
        DotState.MISSED -> Modifier.drawBehind {
            drawRoundRect(
                InkMuted, cornerRadius = CornerRadiusOf(12.dp.toPx()),
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
            )
        }
        DotState.TODAY -> Modifier.background(area.tint, shape).border(2.dp, area.strong, shape)
        DotState.FUTURE -> Modifier.background(Canvas, shape)
    }
    val color = when (cell.state) {
        DotState.DONE -> OnHero
        DotState.TODAY -> area.strong
        else -> InkSecondary
    }
    val past = cell.state == DotState.DONE || cell.state == DotState.MISSED
    val label = stringResource(
        when (cell.state) {
            DotState.DONE -> R.string.dot_done
            DotState.MISSED -> R.string.dot_missed
            DotState.TODAY -> R.string.dot_today
            DotState.FUTURE -> R.string.dot_future
        },
    )
    Box(
        modifier.height(44.dp).then(if (past) Modifier.tap({ onOpenDay(cell.day) }, role = Role.Button, focusShape = shape) else Modifier)
            .clip(shape).then(look)
            .semantics(mergeDescendants = true) {
                calendarDayState = cell.state.name
                contentDescription = "${cell.day} $label"
            }
            .testTag("calendar_day_${cell.day}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(cell.day.toString(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

private fun CornerRadiusOf(px: Float) = CornerRadius(px, px)

@Composable
private fun NotesSection(ui: ProgrammeUi, area: Area, photos: PhotoStore, arabic: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.programme_notes_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        ui.notes.forEach { d ->
            val firstLine = d.note?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
            val head = firstLine ?: stringResource(R.string.programme_note_done)
            AppCard(Modifier.fillMaxWidth().testTag("note_row_${d.day}"), RoundedCornerShape(20.dp)) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    val bmp = rememberPhoto(photos, d.photo, 160)
                    val thumb = RoundedCornerShape(12.dp)
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), stringResource(R.string.note_photo_desc, d.day), contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(thumb),
                        )
                    } else {
                        Box(Modifier.size(48.dp).clip(thumb).background(area.tint), contentAlignment = Alignment.Center) {
                            Text(if (d.done) "✓" else "·", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = area.strong)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(R.string.programme_note_row_title, d.day, head), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            d.note?.let { "“$it”" } ?: stringResource(R.string.programme_no_note), fontSize = 13.sp, color = InkSecondary,
                            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("note_text_${d.day}"),
                        )
                    }
                }
            }
        }
    }
}
