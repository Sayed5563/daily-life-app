package app.dailylife.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.learn.LessonStatus
import app.dailylife.core.learn.TodayPick
import app.dailylife.programme.isArabic
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.LightPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.Spacing

private val LearnArea = Area.CYAN

/** Learn tab: today's lesson, quick review and the paths. */
@Composable
fun LearnHomeScreen(
    vm: LearnViewModel,
    onOpenLesson: (pathId: String, lessonId: String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenPath: (pathId: String) -> Unit,
) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.refreshDay() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val ui by vm.ui.collectAsState()
    val u = ui ?: return Box(Modifier.fillMaxSize().room())
    LearnHomeContent(u, onOpenLesson, onOpenReview, onOpenPath)
}

@Composable
fun LearnHomeContent(
    ui: LearnHomeUi,
    onOpenLesson: (pathId: String, lessonId: String) -> Unit,
    onOpenReview: () -> Unit,
    onOpenPath: (pathId: String) -> Unit,
) {
    val hasPaths = ui.started.isNotEmpty() || ui.notStarted.isNotEmpty() || ui.finished.isNotEmpty()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("learn_screen"),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Header(ui.streak)
        if (hasPaths) Hero(ui, onOpenLesson, Modifier.padding(horizontal = 16.dp))
        if (ui.dueReviews.isNotEmpty()) ReviewRow(ui.dueReviews.size, onOpenReview, Modifier.padding(horizontal = 16.dp))
        if (ui.started.isNotEmpty()) {
            Section(R.string.learn_your_paths) {
                ui.started.forEach { PathRowCard(it, "learn_path_${it.path.id}", onOpenLesson, onOpenPath) }
            }
        }
        if (ui.notStarted.isNotEmpty()) {
            Section(R.string.learn_more_paths) {
                ui.notStarted.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
                        pair.forEach { MoreTile(it, onOpenPath, Modifier.weight(1f)) }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
        if (ui.finished.isNotEmpty()) {
            Section(R.string.learn_finished_paths) {
                ui.finished.forEach { PathRowCard(it, "learn_finished_${it.path.id}", onOpenLesson, onOpenPath) }
            }
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun Header(streak: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.learn_title), color = Ink, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.learn_subtitle), color = InkSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        if (streak > 0) {
            val streakLabel = pluralStringResource(R.plurals.me_streak, streak, streak)
            Text(
                stringResource(R.string.learn_streak, streak),
                color = Area.AMBER.strong, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("learn_streak").semantics { contentDescription = streakLabel }.clip(CircleShape).background(Area.AMBER.tint, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Hero(ui: LearnHomeUi, onOpenLesson: (String, String) -> Unit, modifier: Modifier) {
    val arabic = isArabic()
    HeroCard(LearnArea, modifier.fillMaxWidth().testTag("learn_hero")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val pick = ui.pick) {
                is TodayPick.Open -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.learn_hero_label, pick.path.title.of(arabic)),
                            color = OnHeroMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.learn_minutes, pick.lesson.minutes),
                            color = OnHero, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(OnHeroSoft, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    HeroTitle(pick.lesson.title.of(arabic))
                    HeroBody(pick.lesson.summary.of(arabic))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.learn_hero_meta, pick.index + 1, pick.path.lessons.size),
                            color = OnHeroMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                        )
                        LightPill(
                            stringResource(R.string.learn_start), LearnArea,
                            onClick = { onOpenLesson(pick.path.id, pick.lesson.id) },
                            modifier = Modifier.testTag("learn_hero_start"),
                        )
                    }
                }
                TodayPick.DoneForToday -> {
                    HeroTitle(stringResource(R.string.learn_done_title))
                    val done = ui.lastDone
                    if (done != null) {
                        HeroBody(done.lesson.title.of(arabic))
                        Text(
                            stringResource(R.string.learn_done_score, done.score), color = OnHero, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("learn_hero_score"),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.learn_next_tomorrow), color = OnHeroMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (done != null) {
                            LightPill(
                                stringResource(R.string.learn_read_again), LearnArea,
                                onClick = { onOpenLesson(done.path.id, done.lesson.id) },
                                modifier = Modifier.testTag("learn_hero_read_again"),
                            )
                        }
                    }
                }
                TodayPick.AllDone -> {
                    HeroTitle(stringResource(R.string.learn_all_done))
                    HeroBody(stringResource(R.string.learn_all_done_text))
                }
            }
        }
    }
}

@Composable
private fun HeroTitle(text: String) =
    Text(text, color = OnHero, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)

@Composable
private fun HeroBody(text: String) =
    Text(text, color = OnHeroMuted, fontSize = 15.sp)

@Composable
private fun ReviewRow(count: Int, onOpen: () -> Unit, modifier: Modifier) {
    AppCard(modifier.fillMaxWidth().testTag("learn_review").tap(onOpen, role = Role.Button)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Area.AMBER.tint, CircleShape), contentAlignment = Alignment.Center) {
                Text("↻", modifier = Modifier.clearAndSetSemantics { }, color = Area.AMBER.strong, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.learn_review_title), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(pluralStringResource(R.plurals.learn_review_sub, count, count), color = InkSecondary, fontSize = 13.sp)
            }
            Text(stringResource(R.string.learn_go), color = Area.AMBER.strong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(Spacing.RowGap)) {
        Text(stringResource(title), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun PathRowCard(row: PathRow, tag: String, onOpenLesson: (String, String) -> Unit, onOpenPath: (String) -> Unit) {
    val arabic = isArabic()
    val area = row.path.areaOf()
    val total = row.path.lessons.size
    AppCard(Modifier.fillMaxWidth().testTag(tag).tap({ onOpenPath(row.path.id) }, role = Role.Button)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(row.path.iconOf(), area, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.path.title.of(arabic), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(area.tint)) {
                    val fraction = if (total == 0) 0f else row.done.toFloat() / total
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(area.strong))
                }
            }
            if (row.finished) {
                Box(Modifier.size(28.dp).background(area.fill, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(FeatherCheck, stringResource(R.string.learn_finished_mark), tint = OnHero, modifier = Modifier.size(16.dp))
                }
            } else {
                Text(stringResource(R.string.learn_path_progress, row.done, total), color = area.strong, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                val next = row.next
                if (row.status == LessonStatus.OPEN && next != null) {
                    SecondaryPill(
                        stringResource(R.string.learn_start), area, onClick = { onOpenLesson(row.path.id, next.id) },
                        modifier = Modifier.testTag("learn_start_${row.path.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreTile(row: PathRow, onOpenPath: (String) -> Unit, modifier: Modifier) {
    val area = row.path.areaOf()
    AppCard(modifier.testTag("learn_more_${row.path.id}").tap({ onOpenPath(row.path.id) }, role = Role.Button)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconCircle(row.path.iconOf(), area, size = 40.dp)
            Text(row.path.title.of(isArabic()), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            val n = row.path.lessons.size
            Text(pluralStringResource(R.plurals.learn_lessons_count, n, n), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
