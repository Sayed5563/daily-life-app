package app.dailylife.run

import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.DailyLifeApp
import app.dailylife.R
import app.dailylife.core.settings.Lang
import app.dailylife.core.train.Felt
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.Move
import app.dailylife.core.train.Phase
import app.dailylife.core.train.Place
import app.dailylife.core.train.Slot
import app.dailylife.core.train.TrainStep
import app.dailylife.core.train.Workout
import app.dailylife.core.train.fit
import app.dailylife.core.train.rung
import app.dailylife.core.train.with
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherPause
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.thin
import kotlinx.coroutines.delay

@Composable
internal fun workoutName(w: Workout): String = when (w) {
    Workout.A -> stringResource(R.string.train_name, stringResource(R.string.train_a))
    Workout.B -> stringResource(R.string.train_name, stringResource(R.string.train_b))
    Workout.GYM -> stringResource(R.string.train_gym_name)
}

/** "8", "10 on each side", "20 sec". */
@Composable
internal fun amount(slot: Slot, place: Place): String {
    val r = slot.rung(place)
    val n = "${slot.fit(place).target}"
    val text = if (r.held) stringResource(R.string.train_sec, n) else n
    return if (r.sides) stringResource(R.string.train_amount_side, text) else text
}

/** The next workout: which one, when, and the way in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainCard(vm: RunViewModel, ui: RunUi, canStart: Boolean, onHow: (Move) -> Unit, onOpen: () -> Unit) {
    val active by vm.workout.collectAsState()
    val messages = LocalMessages.current
    val undo = stringResource(R.string.msg_undo)
    val saved = stringResource(R.string.train_at_gym_done)
    if (active != null) return RunCard(stringResource(R.string.train_going_on), "train_active") {
        Text(stringResource(R.string.train_going_on_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        PrimaryPill(stringResource(R.string.run_open), onOpen, Modifier.fillMaxWidth().testTag("train_open"))
    }
    val choices = ui.state.choices.train
    val places = remember(choices) { choices.known }
    val bodies = showsBodies(LocalContext.current)
    RunCard(null, "train_next") {
        val where = stringResource(R.string.train_where)
        FlowRow(Modifier.semantics { contentDescription = where }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RunChip(stringResource(R.string.train_where_home), !choices.gym, "train_at_home") { vm.choose { it.copy(train = it.train.copy(gym = false)) } }
            RunChip(stringResource(R.string.train_where_gym), choices.gym, "train_in_gym") { vm.choose { it.copy(train = it.train.copy(gym = true)) } }
        }
        Column {
            Text(
                runDay(ui.trainDate, ui.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AccentText,
                modifier = Modifier.testTag("train_when"),
            )
            Text(workoutName(ui.workout), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.testTag("train_what"))
            val minutes = remember(ui.workout, ui.rounds, choices) { LiveWorkout.minutes(ui.workout, ui.rounds, places, choices.noRow) }
            Text(
                if (ui.rounds == 2) stringResource(R.string.train_length_two, "$minutes") else stringResource(R.string.train_length, "$minutes", "${ui.rounds}"),
                style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag("train_length"),
            )
        }
        if (ui.trainedToday) Notice(FeatherCheck, stringResource(R.string.train_done_today), "train_done_today", area = Area.GROW)
        else if (ui.longTomorrow) Notice(FeatherClock, stringResource(R.string.train_long_tomorrow), "train_long")
        Column(Modifier.testTag("train_list"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ui.workout.with(choices.noRow).flatMap { it.toList() }.forEach { slot ->
                val place = slot.fit(places[slot])
                val move = slot.rung(place).move
                val threeD = bodies && body(move) != null
                Row(
                    Modifier.tap({ onHow(move) }, role = Role.Button, focusShape = RoundedCornerShape(12.dp)).fillMaxWidth().heightIn(min = 48.dp).testTag("train_how_${move.name}"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(moveName(move)), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
                    Text(stringResource(if (threeD) R.string.train_see else R.string.train_see_how), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = AccentText)
                    Text(amount(slot, place), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = InkSecondary)
                }
            }
        }
        if (ui.strength != null) Text(stringResource(R.string.train_in_plan), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("train_in_plan"))
        BigButton(stringResource(R.string.train_start), FeatherPlay, canStart, "train_start") { vm.startWorkout(); onOpen() }
        if (!ui.trainedToday) SecondaryPill(
            stringResource(R.string.train_at_gym), RunArea, { vm.gym { r -> messages.show(saved, undo, null) { vm.remove(r) } } }, Modifier.testTag("train_gym"), haptic = true,
        )
        Text(stringResource(R.string.train_rule), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
    }
}

/** The workout itself, one thing at a time, and at the end how it was. [onDone]: it was saved or thrown away. */
@Composable
fun TrainLiveScreen(vm: RunViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val active by vm.workout.collectAsState()
    val ui by vm.ui.collectAsState()
    val a = active
    // Also at the end, for its last words.
    if (a != null) ui?.let { Voice(vm, it.state.choices) }
    if (a != null && !a.ended) KeepOn()
    val title = when { a == null -> stringResource(R.string.run_title); a.ended -> stringResource(R.string.train_over); else -> workoutName(a.workout.workout) }
    SettingsPage(title, "train_live", onBack) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                a == null -> Text(stringResource(R.string.train_none), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
                a.ended -> HowWasIt(vm, a.workout, onDone)
                else -> Now(vm, a.workout)
            }
        }
    }
}

/** Moves the workout forward while it is on screen, and speaks. */
@Composable
private fun Voice(vm: RunViewModel, choices: RunChoices) {
    val app = LocalContext.current.applicationContext as? DailyLifeApp
    val lang = if (LocalConfiguration.current.locales[0].language == "ar") Lang.AR else Lang.EN
    val coach = remember(lang) { app?.let { RunCoach(it, lang) { it.container.wake.isRinging } } }
    LaunchedEffect(coach, choices) { coach?.choices = choices }
    DisposableEffect(coach) {
        val tell: ((LiveWorkout, List<app.dailylife.core.train.TrainCue>) -> Unit)? = coach?.let { c -> { w, cues -> c.tell(w, cues) } }
        coach?.choices = choices
        vm.train { onCues = tell; again() }
        onDispose {
            vm.train { if (onCues === tell) onCues = null }
            coach?.close()
        }
    }
    LaunchedEffect(vm) {
        while (true) {
            vm.train { tick() }
            if (app?.container?.wake?.isRinging == true) coach?.hush()
            delay(200)
        }
    }
}

/** The screen stays on: nobody wants to wake a phone with a hand on the floor. */
@Composable
private fun KeepOn() {
    val view = LocalView.current
    val window = remember(view) { generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.window } ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Now(vm: RunViewModel, w: LiveWorkout) {
    val step = w.current ?: return
    var ending by rememberSaveable { mutableStateOf(false) }
    val slot = step.slot
    val rung = slot?.rung(w.place(slot))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when (step.phase) {
                Phase.WARM -> stringResource(R.string.train_warm)
                Phase.REST -> stringResource(R.string.train_rest)
                else -> "${stringResource(R.string.train_round, "${step.round}", "${w.rounds}")} · ${stringResource(R.string.train_step_of, "${step.set + 1}", "${w.sets}")}"
            },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AccentText, modifier = Modifier.testTag("train_where"),
        )
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Inset)) {
            Box(Modifier.fillMaxWidth((w.step.toFloat() / w.steps.size).coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Accent))
        }
    }
    val picture = stringResource(R.string.train_picture)
    val bodies = showsBodies(LocalContext.current)
    if (film(step.move) != null || bodies) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Surface).padding(8.dp)) {
        MoveDrawing(step.move, rung?.slow == true, !w.paused, Modifier.fillMaxWidth().height(224.dp).semantics { contentDescription = picture }.testTag("train_picture"), threeD = true)
    }
    val name = stringResource(moveName(step.move))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            if (step.phase == Phase.REST) stringResource(R.string.train_then, name) else listOfNotNull(name, if (rung?.slow == true) stringResource(R.string.train_slowly) else null).joinToString(" · "),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.testTag("train_move"),
        )
        if (step.phase != Phase.REST) Text(
            listOfNotNull(stringResource(moveTip(step.move)), body(step.move)?.note?.takeIf { bodies }?.let { stringResource(it) }, if (rung?.slow == true) stringResource(R.string.train_slow_tip) else null).joinToString(" "),
            style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag("train_tip"),
        )
    }
    Count(w, step)
    if (ending) return Column(Modifier.testTag("train_end_ask"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.train_end_ask), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink)
        SecondaryPill(stringResource(R.string.train_end_yes), Area.GAMING, { vm.train { end() } }, Modifier.fillMaxWidth().testTag("train_end_yes"))
        SecondaryPill(stringResource(R.string.train_keep_going), RunArea, { ending = false }, Modifier.fillMaxWidth().testTag("train_end_no"))
    }
    when {
        w.paused -> BigButton(stringResource(R.string.train_resume), FeatherPlay, true, "train_resume") { vm.train { resume() } }
        step.phase == Phase.WORK && step.seconds == null -> BigButton(stringResource(R.string.train_done), FeatherCheck, true, "train_did") { vm.train { next() } }
        step.phase == Phase.WORK -> BigButton(stringResource(R.string.train_pause), FeatherPause, true, "train_pause") { vm.train { pause() } }
        else -> BigButton(
            stringResource(when (step.phase) { Phase.REST -> R.string.train_skip_rest; Phase.READY -> R.string.train_start_now; else -> R.string.train_next }), FeatherPlay, true, "train_go",
        ) { vm.train { next() } }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (slot != null && rung != null) {
            val at = slot.rungs.indexOf(rung)
            if (at > 0) SecondaryPill(stringResource(R.string.train_easier), RunArea, { vm.train { change(false) } }, Modifier.testTag("train_easier"))
            if (at < slot.rungs.lastIndex) SecondaryPill(stringResource(R.string.train_harder), RunArea, { vm.train { change(true) } }, Modifier.testTag("train_harder"))
            if (slot == Slot.ROW) SecondaryPill(stringResource(R.string.train_no_row), RunArea, { vm.train { row(true) } }, Modifier.testTag("train_no_row"))
            if (slot == Slot.SNOW && w.workout == Workout.A) SecondaryPill(stringResource(R.string.train_use_row), RunArea, { vm.train { row(false) } }, Modifier.testTag("train_use_row"))
            SecondaryPill(stringResource(R.string.train_skip), RunArea, { vm.train { skip() } }, Modifier.testTag("train_skip"))
        } else if (step.phase == Phase.WARM) SecondaryPill(stringResource(R.string.train_skip), RunArea, { vm.train { skip() } }, Modifier.testTag("train_skip"))
        if (!w.paused && !(step.phase == Phase.WORK && step.seconds != null)) SecondaryPill(stringResource(R.string.train_pause), RunArea, { vm.train { pause() } }, Modifier.testTag("train_pause"))
        SecondaryPill(stringResource(R.string.train_end), Area.GAMING, { ending = true }, Modifier.testTag("train_end"))
    }
}

/** How many times, or how many seconds are left. */
@Composable
private fun Count(w: LiveWorkout, step: TrainStep) {
    val target = step.slot?.let { w.place(it).target }
    val left = w.secondsLeft
    val number = if (left != null) (if (left >= 60) clockText(left) else "$left") else "$target"
    val sides = step.slot?.let { it.rung(w.place(it)).sides } == true
    val unit = when {
        step.phase == Phase.READY -> listOfNotNull(stringResource(R.string.train_ready), side(step))
        left != null -> listOfNotNull(if (left >= 60) null else stringResource(R.string.train_seconds), side(step))
        else -> listOfNotNull(pluralStringResource(R.plurals.train_times, target ?: 0), if (sides) stringResource(R.string.train_each_side) else null)
    }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().testTag("train_count").clearAndSetSemantics { contentDescription = "$number $unit" }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(number, style = MaterialTheme.typography.thin(84, 300), color = if (step.phase == Phase.WORK) AccentText else Ink, maxLines = 1)
        Text(unit, style = MaterialTheme.typography.titleLarge, color = InkSecondary)
    }
}

@Composable
private fun side(step: TrainStep): String? = when (step.side) {
    1 -> stringResource(R.string.train_first_side)
    2 -> stringResource(R.string.train_second_side)
    else -> null
}

@Composable
private fun HowWasIt(vm: RunViewModel, w: LiveWorkout, onDone: () -> Unit) {
    val messages = LocalMessages.current
    var leaving by rememberSaveable { mutableStateOf(false) }
    val saved = stringResource(R.string.train_saved)
    RunCard(null, "train_finish") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RunNumber(clockText((w.elapsed / 1000).toInt()), stringResource(R.string.train_time), Modifier.weight(1f))
            RunNumber(stringResource(R.string.train_step_of, "${w.done.size}", "${w.sets}"), stringResource(R.string.train_sets), Modifier.weight(1f), "train_sets")
        }
        if (!w.enough) Text(stringResource(R.string.train_too_short), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("train_too_short"))
    }
    if (w.enough) {
        Text(stringResource(R.string.train_how), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink)
        Feeling(R.string.train_easy, R.string.train_easy_sub, "train_easy") { vm.saveWorkout(Felt.EASY) { messages.show(saved); onDone() } }
        Feeling(R.string.train_good, R.string.train_good_sub, "train_good") { vm.saveWorkout(Felt.GOOD) { messages.show(saved); onDone() } }
        Feeling(R.string.train_hard, R.string.train_hard_sub, "train_hard") { vm.saveWorkout(Felt.HARD) { messages.show(saved); onDone() } }
    }
    if (!w.finished) SecondaryPill(stringResource(R.string.train_keep_going), RunArea, { vm.train { goOn() } }, Modifier.fillMaxWidth().testTag("train_go_on"))
    if (!leaving) SecondaryPill(stringResource(R.string.train_leave), Area.GAMING, { leaving = true }, Modifier.fillMaxWidth().testTag("train_leave"))
    else RunCard(stringResource(R.string.train_leave_ask), "train_leave_ask") {
        SecondaryPill(stringResource(R.string.train_leave), Area.GAMING, { vm.train { clear() }; onDone() }, Modifier.fillMaxWidth().testTag("train_leave_yes"))
        SecondaryPill(stringResource(R.string.run_throw_no), RunArea, { leaving = false }, Modifier.fillMaxWidth().testTag("train_leave_no"))
    }
}

@Composable
private fun Feeling(name: Int, sub: Int, tag: String, onClick: () -> Unit) = Column(
    Modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = RowShapeA).fillMaxWidth().heightIn(min = 76.dp).clip(RowShapeA).background(Surface)
        .padding(horizontal = 20.dp, vertical = 14.dp).testTag(tag),
    verticalArrangement = Arrangement.Center,
) {
    Text(stringResource(name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink)
    Text(stringResource(sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
}
