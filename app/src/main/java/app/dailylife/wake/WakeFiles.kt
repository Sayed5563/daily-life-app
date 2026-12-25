package app.dailylife.wake

import android.content.res.Resources
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.Message
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Save all alarms to one file, and add the alarms of such a file to the ones here. */
@Composable
internal fun WakeFiles(wake: WakeAlarms, sounds: WakeSounds) {
    val context = LocalContext.current
    val resources = context.resources
    val messages = LocalMessages.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val alarms by wake.alarms.collectAsState()
    val backup = remember(wake, sounds) { WakeBackup(wake, sounds, context.cacheDir) }
    fun run(work: () -> String) {
        scope.launch {
            busy = true
            val text = withContext(Dispatchers.IO) { runCatching(work).getOrNull() } ?: resources.getString(R.string.wake_file_failed)
            busy = false
            result = text
            messages.show(Message(text, mergeKey = null))
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) run {
            context.contentResolver.openOutputStream(uri, "wt")!!.use(backup::write)
            resources.getString(R.string.wake_file_saved)
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run {
            context.contentResolver.openInputStream(uri)!!.use(backup::read)?.let { addedText(resources, it) } ?: resources.getString(R.string.wake_file_wrong)
        }
    }
    // Copies of sounds that no alarm uses any more.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { sounds.prune((wake.alarms.value.map { it.extras } + wake.settings.defaults.value.extras).flatMap { it.sounds() }.toSet()) } }
    }
    WakeSection(R.string.wake_file, R.string.wake_file_sub) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryPill(
                stringResource(R.string.wake_file_save), Area.PRAYER, { runCatching { save.launch("daily-life-alarms.zip") } },
                Modifier.fillMaxWidth().testTag("wake_file_save"), enabled = alarms.isNotEmpty() && !busy,
            )
            SecondaryPill(
                stringResource(R.string.wake_file_add), Area.PRAYER, { runCatching { open.launch(arrayOf("*/*")) } },
                Modifier.fillMaxWidth().testTag("wake_file_add"), enabled = !busy,
            )
            result?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("wake_file_result")) }
        }
    }
}

internal fun addedText(resources: Resources, a: WakeBackup.Added): String = listOfNotNull(
    resources.getString(R.string.wake_file_added, a.added),
    if (a.already > 0) resources.getString(R.string.wake_file_already, a.already) else null,
    if (a.lostSounds > 0) resources.getString(R.string.wake_file_lost, a.lostSounds) else null,
).joinToString(" ")

/** On the Today page: when the next alarm rings. Nothing at all while none is set. */
@Composable
fun NextAlarmRow(wake: WakeAlarms, today: LocalDate, onOpen: () -> Unit) {
    val alarms by wake.alarms.collectAsState()
    val next = alarms.mapNotNull { a -> wake.due(a)?.let { a to it } }.minByOrNull { it.second } ?: return
    val at = next.second.atZone(ZoneId.systemDefault())
    val day = when (at.toLocalDate()) {
        today -> stringResource(R.string.wake_today)
        today.plusDays(1) -> stringResource(R.string.wake_tomorrow)
        else -> at.dayOfWeek.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0])
    }
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Row(
            Modifier.tap(onOpen, role = Role.Button, focusShape = RowShapeA).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag("next_alarm"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconCircle(FeatherClock, Area.PRAYER, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.wake_next), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    listOf("$day ${at.toLocalTime().format(WakeTime)}", next.first.name).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("next_alarm_time"),
                )
            }
            Icon(FeatherChevronRight, null, tint = InkMuted)
        }
    }
}
