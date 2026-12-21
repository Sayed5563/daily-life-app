package app.dailylife.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.learn.TodayPick
import app.dailylife.programme.isArabic
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary

/** Today's lesson on the Today dashboard. Shown only while a lesson is open: nothing once today's is done or every path is finished. */
@Composable
fun LearnTodayCard(vm: LearnViewModel, onOpen: (pathId: String, lessonId: String) -> Unit, modifier: Modifier = Modifier) {
    val ui by vm.ui.collectAsState()
    // Back to the front after 04:00 (the view model's own timer does not run while the phone sleeps): today's lesson, not yesterday's.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) vm.refreshDay() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val pick = ui?.pick as? TodayPick.Open ?: return
    val arabic = isArabic()
    val area = pick.path.areaOf()
    AppCard(modifier.fillMaxWidth().testTag("today_learn").tap({ onOpen(pick.path.id, pick.lesson.id) }, role = Role.Button)) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            IconCircle(pick.path.iconOf(), area, size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.learn_today_card_title), color = area.strong, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(pick.lesson.title.of(arabic), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(R.string.learn_minutes, pick.lesson.minutes), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
