package app.dailylife.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.learn.LearnPath
import app.dailylife.programme.isArabic
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.QuizRight
import app.dailylife.ui.theme.QuizRightText
import app.dailylife.ui.theme.QuizRightTint
import app.dailylife.ui.theme.QuizWrong
import app.dailylife.ui.theme.QuizWrongText
import app.dailylife.ui.theme.QuizWrongTint
import app.dailylife.ui.theme.SegmentTrack
import app.dailylife.ui.theme.Surface

/**
 * A lesson quiz ([path] given) or the quick review (no [path]). [doneCount] is how many of the path's lessons
 * are done once this quiz is saved; it only feeds the result's progress line.
 */
@Composable
fun QuizScreen(vm: QuizViewModel, path: LearnPath?, doneCount: Int, onClose: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val u = ui
    if (u == null) {
        // No questions (a review whose ids were not ready, or a lesson that left the library): nothing to show, so leave.
        LaunchedEffect(Unit) { onClose() }
        Box(Modifier.fillMaxSize().room())
        return
    }
    QuizContent(u, path, doneCount, onPick = vm::pick, onNext = vm::next, onClose = onClose)
}

private val LearnArea = Area.CYAN

@Composable
internal fun QuizContent(
    ui: QuizUi,
    path: LearnPath?,
    doneCount: Int,
    onPick: (Int) -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize().room().statusBarsPadding().navigationBarsPadding().testTag("quiz_screen")) {
        if (ui.finished) Result(ui, path, doneCount, onClose) else QuestionPage(ui, onPick, onNext, onClose)
    }
}

@Composable
private fun ColumnScope.QuestionPage(ui: QuizUi, onPick: (Int) -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val arabic = isArabic()
    val locked = ui.picked != null
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CloseButton(onClose, Modifier.testTag("quiz_close"))
            SegmentBar(ui.total, { resultColour(ui, it) }, Modifier.weight(1f).testTag("quiz_bar"))
        }
        Text(
            stringResource(R.string.learn_question_of, ui.index + 1, ui.total),
            color = LearnArea.strong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
        Text(ui.question.question.of(arabic), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ui.order.forEachIndexed { display, optionIndex ->
            val text = ui.question.options[optionIndex].of(arabic)
            val right = optionIndex == ui.question.correct
            Option(
                text,
                state = when {
                    !locked -> OptionState.OPEN
                    right -> OptionState.RIGHT
                    display == ui.picked -> OptionState.WRONG
                    else -> OptionState.OTHER
                },
                onClick = { onPick(display) },
                modifier = Modifier.testTag("quiz_option_$display"),
            )
        }
        if (locked) {
            Column(
                Modifier.fillMaxWidth().testTag("quiz_why").clip(RoundedCornerShape(20.dp)).background(Surface).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.learn_why), color = LearnArea.strong, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(ui.question.why.of(arabic), color = Ink, fontSize = 15.sp, lineHeight = 22.sp)
            }
        }
    }
    if (locked) {
        val last = ui.index == ui.total - 1
        PrimaryPill(
            stringResource(if (last) R.string.learn_see_result else R.string.learn_next_question),
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).testTag("quiz_next"),
        )
    }
}

private fun resultColour(ui: QuizUi, segment: Int): Color = when (ui.results.getOrNull(segment)) {
    true -> QuizRight
    false -> QuizWrong
    null -> SegmentTrack
}

private enum class OptionState { OPEN, RIGHT, WRONG, OTHER }

@Composable
private fun Option(text: String, state: OptionState, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    val (fill, ink, border) = when (state) {
        OptionState.RIGHT -> Triple(QuizRightTint, QuizRightText, QuizRight)
        OptionState.WRONG -> Triple(QuizWrongTint, QuizWrongText, QuizWrong)
        OptionState.OTHER -> Triple(Surface, InkMuted, null)
        OptionState.OPEN -> Triple(Surface, Ink, null)
    }
    Row(
        modifier.fillMaxWidth()
            .tap(onClick, enabled = state == OptionState.OPEN, role = Role.Button, focusShape = shape)
            .clip(shape).background(fill, shape)
            .then(if (border != null) Modifier.border(BorderStroke(2.dp, border), shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        when (state) {
            OptionState.WRONG -> Text(stringResource(R.string.learn_your_answer), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            OptionState.RIGHT -> Text(stringResource(R.string.learn_right), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            else -> Unit
        }
    }
}

@Composable
private fun ColumnScope.Result(ui: QuizUi, path: LearnPath?, doneCount: Int, onClose: () -> Unit) {
    val area = path?.areaOf() ?: LearnArea
    val arabic = isArabic()
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
        CloseButton(onClose, Modifier.testTag("quiz_close"))
    }
    Column(
        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SegmentBar(ui.total, { resultColour(ui, it) }, Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.learn_result_score, ui.score, ui.total),
            color = Ink, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("quiz_result"),
        )
        val lesson = path != null
        val line = when {
            ui.score == ui.total -> if (lesson) R.string.learn_result_perfect else R.string.learn_result_review_perfect
            ui.score > 0 -> if (lesson) R.string.learn_result_some else R.string.learn_result_review_some
            else -> if (lesson) R.string.learn_result_none else R.string.learn_result_review_none
        }
        Text(stringResource(line), color = InkSecondary, fontSize = 17.sp, lineHeight = 24.sp)
        if (path != null) {
            val total = path.lessons.size
            val finished = total > 0 && doneCount >= total
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(area.tint).testTag("quiz_path_bar")) {
                    val fraction = if (total == 0) 0f else (doneCount.toFloat() / total).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(area.strong))
                }
                Text(stringResource(R.string.learn_result_progress, doneCount, total), color = area.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (finished) {
                    Text(stringResource(R.string.learn_path_finished), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(path.title.of(arabic), color = area.strong, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("quiz_badge"))
                } else {
                    Text(stringResource(R.string.learn_next_tomorrow), color = InkSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
    PrimaryPill(
        stringResource(R.string.learn_back_to_learn), onClick = onClose,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).testTag("quiz_back"),
    )
}
