package app.dailylife.save

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.me.settings.SettingsPage
import app.dailylife.meals.FileResult
import app.dailylife.meals.MealsFile
import app.dailylife.run.RunCard
import app.dailylife.run.RunFileResult
import app.dailylife.run.RunsFile
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.wake.addedText
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SaveState {
    data object Busy : SaveState
    data class Saved(val counts: SavedCounts) : SaveState
    data object SaveFailed : SaveState

    /** Nothing was added yet: the user sees what is inside and decides. */
    data class Asking(val file: Everything.Opened) : SaveState
    data class Added(val what: Restored) : SaveState
    data object AddFailed : SaveState
}

class SaveViewModel(private val everything: Everything, private val container: AppContainer, private val onAdded: () -> Unit) : ViewModel() {
    private val _state = MutableStateFlow<SaveState?>(null)
    val state: StateFlow<SaveState?> = _state

    val auto: AutoSave get() = container.autoSave

    fun keepIn(folder: Uri) = viewModelScope.launch { auto.choose(folder.toString()) }
    fun saveNow() = viewModelScope.launch { auto.run(now = true) }
    fun stopAuto() = viewModelScope.launch { auto.off() }

    fun today(): LocalDate = LocalDate.now(container.clock)

    fun save(files: ContentResolver, uri: Uri) = work(SaveState.SaveFailed) {
        SaveState.Saved(everything.write({ files.openOutputStream(uri, "wt")!! }, { files.openInputStream(uri)!! }))
    }

    fun open(files: ContentResolver, uri: Uri) = work(SaveState.AddFailed) {
        val (opened, done) = everything.open(files.openInputStream(uri)!!)
        if (done is Restored.Old) onAdded()
        opened?.let { SaveState.Asking(it) } ?: SaveState.Added(done!!)
    }

    fun add(all: Boolean) {
        val file = (state.value as? SaveState.Asking)?.file ?: return
        work(SaveState.AddFailed) {
            try {
                SaveState.Added(everything.add(file, all))
            } finally {
                file.close()
                onAdded()
            }
        }
    }

    fun cancel() {
        (state.value as? SaveState.Asking)?.file?.close()
        _state.value = null
    }

    private fun work(failed: SaveState, job: suspend () -> SaveState) {
        if (_state.value == SaveState.Busy) return
        (_state.value as? SaveState.Asking)?.takeIf { failed == SaveState.SaveFailed }?.file?.close()
        _state.value = SaveState.Busy
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                runCatching { job() }.onFailure { android.util.Log.e("Save", "Saving or adding failed", it) }.getOrDefault(failed)
            }
        }
    }

    override fun onCleared() = cancel()
}

/** One button saves everything to a file, one adds it back. */
@Composable
fun SaveScreen(vm: SaveViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.open(context.contentResolver, uri) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.save(context.contentResolver, uri)
    }
    val free = state != SaveState.Busy
    SettingsPage(stringResource(R.string.save_title), "save_screen", onBack) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.save_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
            PrimaryPill(
                stringResource(R.string.save_all), { runCatching { save.launch("daily-life-${vm.today()}.zip") } }, Modifier.fillMaxWidth().testTag("save_all"), enabled = free,
            )
            SecondaryPill(
                stringResource(R.string.save_add), Area.PRAYER, { runCatching { open.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth().testTag("save_add"), enabled = free,
            )
            Result(state, { vm.add(it) }, vm::cancel)
            AutoCard(vm)
            Text(stringResource(R.string.save_private), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
    }
}

/** The weekly copy: which folder, when the last one was made, and whether that worked. */
@Composable
private fun AutoCard(vm: SaveViewModel) {
    val auto by vm.auto.state.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.keepIn(uri) }
    RunCard(stringResource(R.string.auto_title), "auto_save") {
        val folder = auto.folder
        if (folder == null) {
            Text(stringResource(R.string.auto_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            if (auto.failed) Text(stringResource(R.string.auto_no_folder), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong)
            PrimaryPill(stringResource(R.string.auto_choose), { runCatching { pick.launch(null) } }, Modifier.fillMaxWidth().testTag("auto_choose"))
            return@RunCard
        }
        val day = DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0])
        Text(stringResource(R.string.auto_folder, folder), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("auto_folder"))
        Text(
            when {
                auto.busy -> stringResource(R.string.meals_file_busy)
                auto.failed -> stringResource(R.string.auto_failed_text)
                else -> auto.last?.let { stringResource(R.string.auto_last, day.format(it.atZone(ZoneId.systemDefault()))) }.orEmpty()
            },
            style = MaterialTheme.typography.titleMedium, color = if (auto.failed && !auto.busy) Area.GAMING.strong else Ink, modifier = Modifier.testTag("auto_text"),
        )
        SecondaryPill(stringResource(R.string.auto_now), Area.PRAYER, { vm.saveNow() }, Modifier.fillMaxWidth().testTag("auto_now"), enabled = !auto.busy)
        SecondaryPill(stringResource(R.string.auto_change), Area.PRAYER, { runCatching { pick.launch(null) } }, Modifier.fillMaxWidth().testTag("auto_change"), enabled = !auto.busy)
        SecondaryPill(stringResource(R.string.auto_off), Area.SLATE, { vm.stopAuto() }, Modifier.fillMaxWidth().testTag("auto_off"), enabled = !auto.busy)
    }
}

@Composable
private fun Result(state: SaveState?, onAdd: (all: Boolean) -> Unit, onCancel: () -> Unit) {
    when (state) {
        null -> Unit
        SaveState.Busy -> Say(R.string.meals_file_busy)
        SaveState.SaveFailed -> Say(R.string.save_failed)
        SaveState.AddFailed -> Say(R.string.save_add_failed)
        is SaveState.Saved -> RunCard(stringResource(R.string.save_done), "save_result") { Counts(state.counts) }
        is SaveState.Asking -> RunCard(stringResource(R.string.save_inside), "save_ask") {
            val day = DateTimeFormatter.ofPattern("d MMM yyyy", LocalConfiguration.current.locales[0])
            val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
            val at = state.file.at.atZone(ZoneId.systemDefault())
            Text(stringResource(R.string.save_from, "${day.format(at)} · ${time.format(at)}"), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Counts(state.file.counts)
            Text(stringResource(R.string.save_rule), style = MaterialTheme.typography.bodyMedium, color = Ink)
            PrimaryPill(stringResource(R.string.save_add_all), { onAdd(true) }, Modifier.fillMaxWidth().testTag("save_add_all"))
            SecondaryPill(stringResource(R.string.save_add_some), Area.PRAYER, { onAdd(false) }, Modifier.fillMaxWidth().testTag("save_add_some"))
            SecondaryPill(stringResource(R.string.save_cancel), Area.SLATE, onCancel, Modifier.fillMaxWidth().testTag("save_cancel"))
        }
        is SaveState.Added -> when (val r = state.what) {
            Restored.Wrong -> Say(R.string.save_wrong)
            Restored.TooNew -> Say(R.string.save_too_new)
            is Restored.Old -> {
                r.alarms?.let { Text(addedText(LocalContext.current.resources, it), style = MaterialTheme.typography.bodyLarge, color = Ink) }
                r.meals?.let { FileResult(MealsFile.Added(it)) }
                r.runs?.let { RunFileResult(RunsFile.Added(it)) }
            }
            is Restored.Done -> RunCard(null, "save_result") {
                Text(
                    stringResource(if (r.matches) R.string.meals_same else R.string.meals_different), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = if (r.matches) Area.GROW.strong else Area.GAMING.strong, modifier = Modifier.testTag("save_text"),
                )
                Line("", stringResource(R.string.meals_in_file), stringResource(R.string.meals_in_app))
                r.lines.forEach { Line(stringResource(it.name.text), "${it.file}", "${it.app}") }
                if (r.lostSounds > 0) Text(stringResource(R.string.wake_file_lost, r.lostSounds), style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        }
    }
}

@Composable
private fun Say(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("save_text"))

private val CheckLine.Name.text: Int get() = when (this) {
    CheckLine.Name.ALARMS -> R.string.save_alarms
    CheckLine.Name.MEALS -> R.string.save_meals
    CheckLine.Name.RUNS -> R.string.save_runs
    CheckLine.Name.PRAYERS -> R.string.save_prayers
    CheckLine.Name.THINGS -> R.string.save_things
    CheckLine.Name.FOCUS -> R.string.save_focus
    CheckLine.Name.PHOTOS -> R.string.save_photos
    CheckLine.Name.OTHER -> R.string.save_other
}

@Composable
private fun Counts(c: SavedCounts) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(
        CheckLine.Name.ALARMS to c.alarms, CheckLine.Name.MEALS to c.mealDays, CheckLine.Name.RUNS to c.runs, CheckLine.Name.PRAYERS to c.prayers,
        CheckLine.Name.THINGS to c.things, CheckLine.Name.FOCUS to c.focus, CheckLine.Name.PHOTOS to c.photos, CheckLine.Name.OTHER to c.other,
    ).forEach { (name, n) -> Line(stringResource(name.text), null, "$n") }
}

@Composable
private fun Line(name: String, file: String?, app: String) {
    val color = if (name.isEmpty()) InkSecondary else if (file == null || file == app) Ink else Area.GAMING.strong
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.weight(1.4f))
        listOfNotNull(file, app).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
    }
}
