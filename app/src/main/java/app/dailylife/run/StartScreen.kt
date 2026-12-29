package app.dailylife.run

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.train.Hold
import app.dailylife.core.train.Lately
import app.dailylife.core.train.PushUps
import app.dailylife.core.train.RunNow
import app.dailylife.core.train.StartAnswers
import app.dailylife.core.train.StartPoint
import app.dailylife.core.train.Workout
import app.dailylife.core.train.rung
import app.dailylife.core.train.startPoint
import app.dailylife.core.train.with
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherHeart
import app.dailylife.ui.nav.FeatherRun
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.thin

/** One question, and what can be said to it. */
private enum class Ask(val text: Int, val sub: Int?, val answers: List<Int>) {
    RUN(R.string.start_q_run, R.string.start_q_run_sub, listOf(R.string.start_run_0, R.string.start_run_1, R.string.start_run_2, R.string.start_run_3, R.string.start_run_4)),
    LATELY(R.string.start_q_lately, null, listOf(R.string.start_lately_0, R.string.start_lately_1, R.string.start_lately_2, R.string.start_lately_3)),
    PUSH(R.string.start_q_push, R.string.start_q_guess, listOf(R.string.start_push_0, R.string.start_push_1, R.string.start_push_2, R.string.start_push_3)),
    HOLD(R.string.start_q_hold, R.string.start_q_guess, listOf(R.string.start_hold_0, R.string.start_hold_1, R.string.start_hold_2, R.string.start_hold_3)),
    PAIN(R.string.start_q_pain, null, listOf(R.string.start_pain_0, R.string.start_pain_1)),
}

/** The runs of the user's own plan begin where that plan says, and hidden workouts need no start. */
private fun asks(ui: RunUi): List<Ask> = when {
    !ui.asksStart -> emptyList()
    else -> listOfNotNull(Ask.RUN, Ask.LATELY).filter { !ui.state.usesMarathon } + listOf(Ask.PUSH, Ask.HOLD).filter { ui.workouts } + Ask.PAIN
}

private fun answers(said: List<Int>, asks: List<Ask>): StartAnswers {
    fun of(a: Ask) = said.getOrNull(asks.indexOf(a))
    return StartAnswers(
        of(Ask.RUN)?.let(RunNow.entries::get), of(Ask.LATELY)?.let(Lately.entries::get), of(Ask.PUSH)?.let(PushUps.entries::get), of(Ask.HOLD)?.let(Hold.entries::get),
        of(Ask.PAIN) == 1,
    )
}

/** On the page of the runs, until the user has answered or does not want to. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StartCard(vm: RunViewModel, ui: RunUi, onOpen: () -> Unit) = RunCard(stringResource(R.string.start_title), "start_card") {
    Text(stringResource(R.string.start_card_text, "${asks(ui).size}"), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryPill(stringResource(R.string.start_open), onOpen, Modifier.testTag("start_open"))
        SecondaryPill(stringResource(R.string.start_later), RunArea, { vm.startLater() }, Modifier.testTag("start_later"))
    }
}

/** A few quick questions, one at a time, and then a place to begin that the user can still change. */
@Composable
fun StartScreen(vm: RunViewModel, onDone: () -> Unit) {
    val shown by vm.ui.collectAsState()
    var said by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var shift by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(said.isNotEmpty()) { said = said.dropLast(1); shift = 0 }
    SettingsPage(stringResource(R.string.start_title), "start_screen", onDone) {
        val ui = shown ?: return@SettingsPage
        val asks = asks(ui)
        val ask = asks.getOrNull(said.size)
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (ask != null) Question(ask, said.size, asks.size) { said = said + it } else if (asks.isNotEmpty()) Result(vm, ui, answers(said, asks), shift, { shift += it }, onDone)
            if (said.isNotEmpty()) SecondaryPill(stringResource(R.string.start_before), RunArea, { said = said.dropLast(1); shift = 0 }, Modifier.testTag("start_before"))
        }
    }
}

@Composable
private fun Question(ask: Ask, at: Int, of: Int, onAnswer: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.start_step, "${at + 1}", "$of"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AccentText,
            modifier = Modifier.testTag("start_step"),
        )
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Inset)) {
            Box(Modifier.fillMaxWidth((at + 1f) / of).fillMaxHeight().clip(CircleShape).background(Accent))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(ask.text), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.testTag("start_question"))
        ask.sub?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge, color = InkSecondary) }
    }
    ask.answers.forEachIndexed { i, text ->
        Box(
            Modifier.tap({ onAnswer(i) }, haptic = true, role = Role.Button, focusShape = RowShapeA).fillMaxWidth().heightIn(min = 68.dp).clip(RowShapeA).background(Surface)
                .padding(horizontal = 20.dp, vertical = 14.dp).testTag("start_${ask.name}_$i"),
            contentAlignment = Alignment.CenterStart,
        ) { Text(stringResource(text), style = MaterialTheme.typography.titleLarge, color = Ink) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Result(vm: RunViewModel, ui: RunUi, a: StartAnswers, shift: Int, onShift: (Int) -> Unit, onDone: () -> Unit) {
    val messages = LocalMessages.current
    val undo = stringResource(R.string.msg_undo)
    val done = stringResource(R.string.start_done)
    val point = startPoint(a, shift)
    RunCard(null, "start_result") {
        Text(stringResource(R.string.start_result), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AccentText)
        point.week?.let { week ->
            Text(stringResource(R.string.start_week, "$week"), style = MaterialTheme.typography.thin(64, 200), color = Ink, modifier = Modifier.testTag("start_week"))
            Fact(stringResource(R.string.run_kind_easy), stringResource(R.string.run_min, "${StarterPlan.easy(week)}"))
            Fact(stringResource(R.string.run_kind_long), stringResource(R.string.run_min, "${StarterPlan.long(week)}"))
        }
        if (point.places.isNotEmpty()) Workout.A.with(ui.state.choices.train.noRow).flatMap { it.toList() }.forEach { slot ->
            val place = point.places.getValue(slot)
            Fact(stringResource(moveName(slot.rung(place).move)), amount(slot, place))
        }
        ui.progress.week?.number?.takeIf { point.week != null && it != point.week && !ui.state.usesMarathon }?.let {
            Text(stringResource(R.string.start_now_at, "$it"), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("start_now_at"))
        }
    }
    val far = a.run
    val often = a.lately
    when {
        a.pain -> Notice(FeatherHeart, stringResource(R.string.start_note_pain), "start_note_pain", area = Area.AMBER)
        far != null && far <= RunNow.TEN_MINUTES -> Notice(FeatherRun, stringResource(R.string.start_note_walk), "start_note_walk")
        far != null && far >= RunNow.FIVE_KM && often != null && often <= Lately.FEW -> Notice(FeatherRun, stringResource(R.string.start_note_lower), "start_note_lower")
    }
    BigButton(stringResource(R.string.start_here), FeatherCheck, true, "start_here") {
        val before = ui.state.choices
        vm.beginAt(point)
        messages.show(done, undo, null) { vm.undoStart(before) }
        onDone()
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryPill(stringResource(R.string.train_easier), RunArea, { onShift(-1) }, Modifier.testTag("start_easier"), enabled = moves(a, shift, -1, point))
        SecondaryPill(stringResource(R.string.train_harder), RunArea, { onShift(1) }, Modifier.testTag("start_harder"), enabled = moves(a, shift, 1, point))
    }
    Text(stringResource(R.string.start_guess), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
}

private fun moves(a: StartAnswers, shift: Int, by: Int, now: StartPoint) = startPoint(a, shift + by) != now

@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(name, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
    Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = InkSecondary)
}
