package app.dailylife.meals

import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.Good
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.me.settings.SettingsPage
import app.dailylife.today.CheckCircle
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.cardTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The plan's instructions with a tick for each day, its picture, and the points to ask about. */
@Composable
fun MealsAdviceScreen(vm: MealsViewModel, onBack: () -> Unit) {
    val kept by vm.book.collectAsState()
    val today by vm.today.collectAsState()
    SettingsPage(stringResource(R.string.meals_advice), "meals_advice_screen", onBack) {
        val book = kept ?: return@SettingsPage
        val date = vm.shownDay() ?: return@SettingsPage
        val plan = book.planFor(date)?.plan ?: return@SettingsPage
        val ticked = book.day(date)?.ticked.orEmpty()
        val written = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(dayName(date, today), style = MaterialTheme.typography.titleMedium, color = InkSecondary)
            if (plan.advice.isNotEmpty()) AppCard(Modifier.fillMaxWidth()) {
                plan.advice.forEachIndexed { i, text ->
                    val on = i in ticked
                    Row(
                        Modifier.tap({ vm.toggleAdvice(date, i) }, haptic = true, role = Role.Checkbox).semantics { toggleableState = ToggleableState(on) }
                            .fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).testTag("advice_$i"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CheckCircle(on, Good, Surface, InkMuted)
                        Text(text, style = written, color = Ink, modifier = Modifier.weight(1f))
                    }
                }
            }
            plan.picture?.let { Picture(it, plan.pictureText?.shown()) }
            if (plan.notes.isNotEmpty()) AppCard(Modifier.fillMaxWidth().testTag("meals_notes")) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.meals_notes), style = MaterialTheme.typography.cardTitle, color = Ink)
                    plan.notes.forEach { n ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(n.where.shown(), style = MaterialTheme.typography.labelLarge, color = InkSecondary)
                            Text(n.text, style = written.copy(fontWeight = FontWeight.SemiBold), color = Ink, modifier = Modifier.fillMaxWidth())
                            Text(n.note.shown(), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Picture(base64: String, text: String?) {
    val image by produceState<ImageBitmap?>(null, base64) {
        value = withContext(Dispatchers.Default) {
            runCatching { Base64.decode(base64, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }.asImageBitmap() }.getOrNull()
        }
    }
    image?.let {
        Image(it, text, Modifier.fillMaxWidth().clip(RowShapeA).testTag("meals_picture"), contentScale = ContentScale.FillWidth)
    }
}

@Composable
internal fun rememberAddFile(vm: MealsViewModel): () -> Unit {
    val context = LocalContext.current
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.add(context.contentResolver, uri) }
    return { runCatching { open.launch(arrayOf("*/*")) } }
}

/** Save the plan and all days to one file, and add a plan, the old app's days or such a file. */
@Composable
fun MealsFilesScreen(vm: MealsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val book by vm.book.collectAsState()
    val file by vm.file.collectAsState()
    val add = rememberAddFile(vm)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.save(context.contentResolver, uri)
    }
    SettingsPage(stringResource(R.string.meals_files), "meals_files_screen", onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.meals_files_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
            SecondaryPill(
                stringResource(R.string.meals_file_add), Area.PRAYER, add, Modifier.fillMaxWidth().testTag("meals_file_add"), enabled = file != MealsFile.Busy,
            )
            SecondaryPill(
                stringResource(R.string.meals_file_save), Area.PRAYER, { runCatching { save.launch("daily-life-meals.json") } },
                Modifier.fillMaxWidth().testTag("meals_file_save"), enabled = book?.hasPlan == true && file != MealsFile.Busy,
            )
            FileResult(file)
        }
    }
}

@Composable
internal fun FileResult(file: MealsFile?) {
    val text = when (file) {
        null -> return
        MealsFile.Busy -> stringResource(R.string.meals_file_busy)
        MealsFile.Saved -> stringResource(R.string.meals_file_saved)
        MealsFile.Failed -> stringResource(R.string.wake_file_failed)
        is MealsFile.Added -> when (val a = file.what) {
            MealsAdded.Wrong -> stringResource(R.string.meals_file_wrong)
            MealsAdded.NeedsPlan -> stringResource(R.string.meals_file_needs_plan)
            MealsAdded.PlanAlready -> stringResource(R.string.meals_plan_already)
            is MealsAdded.Plan -> stringResource(if (a.tomorrow) R.string.meals_plan_tomorrow else R.string.meals_plan_added)
            is MealsAdded.Days -> return DaysResult(a)
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("meals_file_result"))
}

/** The numbers of the file next to those read back from the app. */
@Composable
private fun DaysResult(r: MealsAdded.Days) {
    val day = DateTimeFormatter.ofPattern("d MMM yyyy", LocalConfiguration.current.locales[0])
    fun LocalDate?.text() = this?.format(day) ?: "–"
    AppCard(Modifier.fillMaxWidth().testTag("meals_result")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (r.matches) R.string.meals_same else R.string.meals_different), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = if (r.matches) Area.GROW.strong else Area.GAMING.strong, modifier = Modifier.testTag("meals_file_result"),
            )
            Line("", stringResource(R.string.meals_in_file), stringResource(R.string.meals_in_app))
            Line(stringResource(R.string.meals_days), "${r.file.days}", "${r.app.days}")
            Line(stringResource(R.string.meals_total_eaten), "${r.file.eaten}", "${r.app.eaten}")
            Line(stringResource(R.string.meals_total_chosen), "${r.file.chosen}", "${r.app.chosen}")
            Line(stringResource(R.string.meals_total_ticked), "${r.file.ticked}", "${r.app.ticked}")
            Line(stringResource(R.string.meals_first), r.file.first.text(), r.app.first.text())
            Line(stringResource(R.string.meals_last), r.file.last.text(), r.app.last.text())
            Text(stringResource(R.string.meals_new_days, r.added), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            if (r.kept.isNotEmpty()) Text(
                stringResource(R.string.meals_kept, r.kept.joinToString { it.text() }), style = MaterialTheme.typography.bodyMedium, color = Ink,
                modifier = Modifier.testTag("meals_kept"),
            )
            if (r.unread.isNotEmpty()) Text(
                stringResource(R.string.meals_unread, r.unread.joinToString()), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong,
                modifier = Modifier.testTag("meals_unread"),
            )
        }
    }
}

@Composable
private fun Line(name: String, file: String, app: String) {
    val color = if (name.isEmpty()) InkSecondary else if (file == app) Ink else Area.GAMING.strong
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.weight(1.2f))
        listOf(file, app).forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}
