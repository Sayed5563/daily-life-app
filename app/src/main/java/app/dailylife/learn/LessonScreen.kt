package app.dailylife.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.learn.LearnCard
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.Lesson
import app.dailylife.programme.isArabic
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.SegmentTrack
import app.dailylife.ui.theme.Surface

/**
 * The lesson cards, one at a time. Back/Next and a horizontal swipe move between them (the swipe follows the
 * reading direction). The last card starts the quiz, or just closes when [readAgain]. Nothing is saved here.
 */
@Composable
fun LessonScreen(path: LearnPath, lesson: Lesson, readAgain: Boolean, onClose: () -> Unit, onStartQuiz: () -> Unit) {
    val arabic = isArabic()
    val area = path.areaOf()
    val cards = lesson.cards
    var index by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    val last = (cards.size - 1).coerceAtLeast(0)
    val at = index.coerceIn(0, last)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lessonNumber = path.lessons.indexOfFirst { it.id == lesson.id } + 1

    Column(Modifier.fillMaxSize().room().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CloseButton(onClose, Modifier.testTag("lesson_close"))
                SegmentBar(
                    count = cards.size.coerceAtLeast(1),
                    colourOf = { if (it <= at) area.strong else SegmentTrack },
                    modifier = Modifier.weight(1f).testTag("lesson_bar"),
                )
            }
            Text(
                stringResource(R.string.learn_lesson_label, path.title.of(arabic), lessonNumber),
                color = area.strong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
                .clip(RoundedCornerShape(28.dp)).background(Surface)
                .testTag("lesson_card")
                .pointerInput(at, rtl, last) {
                    var drag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            // Dragging towards the start of the line goes forward: left in English, right in Arabic.
                            val forward = if (rtl) drag > SWIPE_PX else drag < -SWIPE_PX
                            val back = if (rtl) drag < -SWIPE_PX else drag > SWIPE_PX
                            if (forward && at < last) index = at + 1 else if (back && at > 0) index = at - 1
                        },
                        onDragCancel = { drag = 0f },
                        onHorizontalDrag = { _, amount -> drag += amount },
                    )
                },
        ) {
            cards.getOrNull(at)?.let { CardContent(it, area, arabic) }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (at > 0) {
                Text(
                    stringResource(R.string.learn_back), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("lesson_back").tap({ index = at - 1 }, role = Role.Button, focusShape = CircleShape)
                        .clip(CircleShape).background(Surface, CircleShape).padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
            val finalCard = at >= last
            PrimaryPill(
                stringResource(
                    when {
                        !finalCard -> R.string.learn_next
                        readAgain -> R.string.learn_done
                        else -> R.string.learn_start_quiz
                    },
                ),
                onClick = {
                    when {
                        !finalCard -> index = at + 1
                        readAgain -> onClose()
                        else -> onStartQuiz()
                    }
                },
                modifier = Modifier.weight(1f).testTag("lesson_primary"),
            )
        }
    }
}

private const val SWIPE_PX = 80f

@Composable
private fun CardContent(card: LearnCard, area: Area, arabic: Boolean) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        card.title?.let { Text(it.of(arabic), color = Ink, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold) }
        card.paragraphs.forEach { Text(it.of(arabic), color = Ink, fontSize = 17.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium) }
        if (card.numbers.isNotEmpty()) {
            InfoBox(R.string.learn_numbers, area, Modifier.testTag("lesson_numbers")) {
                card.numbers.forEachIndexed { i, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label.of(arabic), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(
                            row.value.of(arabic), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            color = if (i == card.numbers.lastIndex) area.strong else Ink,
                        )
                    }
                }
            }
        }
        card.tip?.let { tip ->
            InfoBox(R.string.learn_tip, area, Modifier.testTag("lesson_tip")) {
                Text(tip.of(arabic), color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun InfoBox(label: Int, area: Area, modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(area.tint).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(label), color = area.strong, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

/** ✕ at the top left (top right in Arabic), with a 48 dp touch area. */
@Composable
internal fun CloseButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.tap(onClose, role = Role.Button, focusShape = CircleShape).widthIn(min = 48.dp).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(FeatherX, stringResource(R.string.learn_close), tint = InkSecondary, modifier = Modifier.size(24.dp))
    }
}

/** One segment per step, each [colourOf] its index. */
@Composable
internal fun SegmentBar(count: Int, colourOf: (Int) -> androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(colourOf(i)))
        }
    }
}
