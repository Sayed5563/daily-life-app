package app.dailylife.learn

import app.dailylife.ui.motion.ScreenSkeleton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import app.dailylife.R
import app.dailylife.core.learn.Lesson
import app.dailylife.core.learn.LessonStatus
import app.dailylife.programme.isArabic
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.LockedRow
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft

/** One path: its ten lessons and how far along you are. Closes itself if the path is no longer in the library. */
@Composable
fun PathScreen(
    vm: LearnViewModel,
    pathId: String,
    onBack: () -> Unit,
    onOpenLesson: (pathId: String, lessonId: String) -> Unit,
) {
    val flow = remember(vm, pathId) { vm.detail(pathId) }
    val loaded = remember { androidx.compose.runtime.mutableStateOf(false) }
    val detail by flow.collectAsState(null)
    val d = detail
    LaunchedEffect(d) {
        if (d != null) loaded.value = true else if (loaded.value) onBack()
    }
    if (d == null) return Box(Modifier.fillMaxSize().room()) { ScreenSkeleton(Modifier.statusBarsPadding()) }
    PathContent(d, onBack, onOpenLesson)
}

@Composable
fun PathContent(detail: PathDetail, onBack: () -> Unit, onOpenLesson: (pathId: String, lessonId: String) -> Unit) {
    val path = detail.path
    val area = path.areaOf()
    val arabic = isArabic()
    val total = path.lessons.size
    val done = detail.statuses.count { it == LessonStatus.DONE }
    Column(Modifier.fillMaxSize().room().verticalScroll(rememberScrollState()).testTag("path_screen")) {
        Column(
            Modifier.fillMaxWidth().background(area.fill, RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.testTag("path_back").tap(onBack, role = Role.Button).heightIn(min = 48.dp).padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(FeatherChevronLeft, null, tint = area.tint, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.learn_title), color = area.tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.learn_path_kicker, total), color = OnHeroMuted, fontSize = 13.sp)
                Text(path.title.of(arabic), color = OnHero, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
                Text(path.description.of(arabic), color = area.tint, fontSize = 15.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(OnHeroSoft)) {
                    val fraction = if (total == 0) 0f else done.toFloat() / total
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(OnHero))
                }
                Text(
                    stringResource(R.string.learn_path_bar, done, total), color = OnHero, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("path_progress"),
                )
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            path.lessons.forEachIndexed { i, lesson ->
                val onOpen = { onOpenLesson(path.id, lesson.id) }
                when (detail.statuses.getOrNull(i) ?: LessonStatus.LOCKED) {
                    LessonStatus.DONE -> DoneRow(lesson, detail.scores[lesson.id] ?: 0, area, onOpen)
                    LessonStatus.OPEN -> OpenRow(lesson, i + 1, area, onOpen)
                    LessonStatus.WAITING -> QuietRow(lesson, i + 1, stringResource(R.string.learn_opens_tomorrow), "path_waiting_${lesson.id}")
                    LessonStatus.LOCKED -> QuietRow(lesson, i + 1, null, "path_locked_${lesson.id}")
                }
            }
            Text(
                stringResource(R.string.learn_path_footer, total), color = InkSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp).testTag("path_footer"),
            )
        }
    }
}

@Composable
private fun DoneRow(lesson: Lesson, score: Int, area: Area, onOpen: () -> Unit) {
    AppCard(Modifier.fillMaxWidth().testTag("path_row_${lesson.id}").tap(onOpen, role = Role.Button)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(area.fill, CircleShape), contentAlignment = Alignment.Center) {
                Icon(FeatherCheck, null, tint = OnHero, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(lesson.title.of(isArabic()), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.learn_done_score, score), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("path_sub_${lesson.id}"),
                )
            }
        }
    }
}

@Composable
private fun OpenRow(lesson: Lesson, number: Int, area: Area, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().testTag("path_row_${lesson.id}").tap(onOpen, role = Role.Button, focusShape = shape).clip(shape)
            .background(area.tint, shape).border(2.dp, area.strong, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(OnHero, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), color = area.fill, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(lesson.title.of(isArabic()), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.learn_path_today, lesson.minutes), color = area.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("path_sub_${lesson.id}"),
            )
        }
        Text(
            stringResource(R.string.learn_start), color = OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("path_start_${lesson.id}").clip(CircleShape).background(Accent, CircleShape)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

/** A lesson that cannot be opened yet: grey, title visible. Waiting rows say when they open; locked rows show a lock. */
@Composable
private fun QuietRow(lesson: Lesson, number: Int, opensLine: String?, tag: String) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().testTag("path_row_${lesson.id}").clip(shape).background(LockedRow, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(OnHero, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), color = InkMuted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(lesson.title.of(isArabic()), color = InkSecondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (opensLine != null) {
                Text(opensLine, color = InkSecondary, fontSize = 13.sp, modifier = Modifier.testTag("path_sub_${lesson.id}"))
            }
        }
        if (opensLine == null) {
            val locked = stringResource(R.string.learn_locked)
            Text("🔒", fontSize = 16.sp, modifier = Modifier.testTag(tag).semantics { contentDescription = locked })
        }
    }
}
