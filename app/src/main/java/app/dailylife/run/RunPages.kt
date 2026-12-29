package app.dailylife.run

import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.components.PlusMinus
import java.time.LocalTime
import app.dailylife.ui.components.Choices
import app.dailylife.ui.nav.FeatherRun
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.Group
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.run.RunRecord
import app.dailylife.core.train.TrainLog
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherTrash
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Every session of the plan in use. A tap makes one the next. */
@Composable
fun RunPlanScreen(vm: RunViewModel, onBack: () -> Unit) {
    val shown by vm.ui.collectAsState()
    val words = rememberRunWords()
    val messages = LocalMessages.current
    val undo = stringResource(R.string.msg_undo)
    val picked = stringResource(R.string.run_picked)
    SettingsPage(stringResource(R.string.run_plan), "run_plan_screen", onBack) {
        val ui = shown ?: return@SettingsPage
        val done = remember(ui.runs) { ui.runs.filter { it.complete }.map { it.session }.toSet() }
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.run_plan_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
            ui.state.plan.weeks.forEach { week ->
                if (week.sessions.isEmpty()) return@forEach
                RunCard(
                    listOfNotNull(
                        stringResource(R.string.run_week_short, "${week.number}"), week.phase?.let { phaseName(it) },
                        week.km.takeIf { it > 0 }?.let { stringResource(R.string.run_km, kmText(it)) },
                    ).joinToString(" · "),
                    "run_plan_week_${week.number}",
                ) {
                    week.sessions.forEach { s ->
                        val next = s === ui.next
                        val row = Modifier.fillMaxWidth().testTag("run_pick_${s.key}")
                        Row(
                            if (!s.runs) row else Modifier.tap(
                                {
                                    val before = ui.state.choices
                                    vm.move { it.pick(s.key) }
                                    messages.show(picked, undo, null) { vm.back(before) }
                                },
                                role = Role.Button,
                            ).then(row),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${words.name(s.kind)} · ${words.length(s)}", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (next) FontWeight.Bold else FontWeight.Medium, color = if (next) RunArea.strong else Ink,
                                )
                                if (s.steps.size > 1) Text(words.parts(s), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                            }
                            if (next) Text(stringResource(R.string.run_is_next), style = MaterialTheme.typography.labelLarge, color = RunArea.strong)
                            else if (s.key in done) Icon(FeatherCheck, stringResource(R.string.run_done), tint = Area.GROW.strong, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RunLogScreen(vm: RunViewModel, onBack: () -> Unit) {
    val shown by vm.ui.collectAsState()
    val messages = LocalMessages.current
    val deleted = stringResource(R.string.msg_deleted)
    val undo = stringResource(R.string.msg_undo)
    var count by remember { mutableIntStateOf(PAGE) }
    SettingsPage(stringResource(R.string.run_log), "run_log_screen", onBack) {
        val ui = shown ?: return@SettingsPage
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ui.runs.isEmpty()) EmptyCard(FeatherRun, stringResource(R.string.run_no_runs), stringResource(R.string.run_no_runs_sub), "run_log_empty")
            ui.runs.take(count).forEach { r ->
                LogRow(r) { vm.delete(r); messages.show(deleted, undo, "run") { vm.restore(r) } }
            }
            if (ui.runs.size > count) SecondaryPill(stringResource(R.string.run_more), RunArea, { count += PAGE }, Modifier.fillMaxWidth().testTag("run_more"))
        }
    }
}

private const val PAGE = 50

@Composable
private fun LogRow(r: RunRecord, onDelete: () -> Unit) {
    val words = rememberRunWords()
    val date = r.day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", LocalConfiguration.current.locales[0]))
    val name = listOfNotNull(TrainLog.workout(r)?.let { workoutName(it) } ?: if (TrainLog.gym(r)) stringResource(R.string.train_gym) else words.name(r.kind), r.km?.let { stringResource(R.string.run_km, kmText(it)) }).joinToString(" · ")
    app.dailylife.ui.components.AppCard(Modifier.fillMaxWidth().testTag("run_${r.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 20.dp, top = 14.dp, bottom = 14.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(date, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                val details = listOfNotNull(
                    clockText(if (r.isRun) r.runSeconds else r.totalSeconds).takeIf { !TrainLog.gym(r) }, r.km?.takeIf { r.runSeconds > 0 }?.let { stringResource(R.string.run_per_km, paceText((r.runSeconds / it).toInt())) },
                    effortName(r.effort), if (r.complete) null else stringResource(R.string.run_part_only),
                )
                if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                if (r.note.isNotBlank()) Text(r.note, style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
            Box(Modifier.tap(onDelete, role = Role.Button, focusShape = CircleShape).size(52.dp).testTag("run_delete_${r.id}"), contentAlignment = Alignment.Center) {
                Icon(FeatherTrash, stringResource(R.string.run_delete, name), tint = InkMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The plan, the goal, the days, the voice, and the files. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunSettingsScreen(vm: RunViewModel, onFindStart: () -> Unit = {}, onBack: () -> Unit) {
    val context = LocalContext.current
    val shown by vm.ui.collectAsState()
    val file by vm.file.collectAsState()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.add(context.contentResolver, uri) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.save(context.contentResolver, uri)
    }
    SettingsPage(stringResource(R.string.run_settings), "run_settings_screen", onBack) {
        val ui = shown ?: return@SettingsPage
        val s = ui.state
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Part(R.string.run_days, R.string.run_days_sub) {
                RunDays(s.choices.runDays) { d ->
                    vm.choose { c ->
                        val days = if (d.value in c.days) c.days - d.value else (c.days + d.value).sorted()
                        // Without any day there would be no next run.
                        if (days.isEmpty()) c else c.copy(days = days)
                    }
                }
            }
            Part(R.string.run_usual, R.string.run_usual_sub) {
                val at = s.choices.usual
                SwitchRow(stringResource(R.string.run_usual_on), null, at != null, "run_usual") { on -> vm.choose { it.copy(time = if (on) "18:00" else null) } }
                if (at != null) PlusMinus(at.toString(), "run_usual_time", at > LocalTime.of(4, 0), at < LocalTime.of(22, 0), "−15", "+15") { step ->
                    vm.choose { c -> c.copy(time = c.usual?.plusMinutes(15L * step)?.takeIf { it >= LocalTime.of(4, 0) && it <= LocalTime.of(22, 0) }?.toString() ?: c.time) }
                }
            }
            if (ui.asksStart) Part(R.string.start_title, R.string.start_settings_sub) {
                SecondaryPill(stringResource(R.string.start_open), RunArea, onFindStart, Modifier.testTag("settings_find_start"))
            }
            Part(R.string.run_which_plan, if (s.marathon == null) R.string.run_which_plan_sub else null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RunChip(stringResource(R.string.run_plan_starter), !s.usesMarathon, "run_plan_starter") { vm.choose { it.copy(marathon = false, date = null) } }
                    if (s.marathon != null) RunChip(stringResource(R.string.run_plan_mine), s.usesMarathon, "run_plan_mine") { vm.choose { it.copy(marathon = true, date = null) } }
                }
            }
            if (s.usesMarathon && s.plan.paces.size > 1) Part(R.string.run_goal, R.string.run_goal_sub) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.plan.paces.keys.forEach { g -> RunChip(g.replace('h', ':'), g == s.goal, "run_goal_$g") { vm.choose { it.copy(goal = g) } } }
                }
            }
            Part(R.string.run_signals, R.string.run_signals_sub) {
                Signals(vm, s.choices)
                if (s.choices.voice) {
                    Text(stringResource(R.string.run_rate), style = MaterialTheme.typography.bodyLarge, color = Ink)
                    Choices(RunChoices.Rates, s.choices.rate, "run_rate", { stringResource(when (it) { 70 -> R.string.run_rate_slow; RunChoices.NORMAL_RATE -> R.string.run_rate_normal; else -> R.string.run_rate_fast }) }) { r ->
                        vm.choose { it.copy(rate = r) }
                    }
                }
                VoiceTest(s.choices)
            }
            Part(R.string.run_files, R.string.run_files_sub) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryPill(
                        stringResource(R.string.run_file_add), RunArea, { runCatching { open.launch(arrayOf("*/*")) } }, Modifier.fillMaxWidth().testTag("run_file_add"),
                        enabled = file != RunsFile.Busy,
                    )
                    SecondaryPill(
                        stringResource(R.string.run_file_save), RunArea, { runCatching { save.launch("daily-life-runs.json") } }, Modifier.fillMaxWidth().testTag("run_file_save"),
                        enabled = file != RunsFile.Busy,
                    )
                    RunFileResult(file)
                }
            }
        }
    }
}

@Composable
private fun Part(title: Int, sub: Int?, content: @Composable () -> Unit) = Group(stringResource(title), sub?.let { stringResource(it) }, content)

/** Says one sentence, so the voice can be checked at home. */
@Composable
private fun VoiceTest(choices: RunChoices) {
    val own = LocalContext.current.applicationContext as? app.dailylife.DailyLifeApp ?: return
    val lang = if (LocalConfiguration.current.locales[0].language == "ar") app.dailylife.core.settings.Lang.AR else app.dailylife.core.settings.Lang.EN
    val coach = remember(lang) { arrayOfNulls<RunCoach>(1) }
    androidx.compose.runtime.DisposableEffect(coach) { onDispose { coach[0]?.close() } }
    SecondaryPill(
        stringResource(R.string.run_voice_test), RunArea,
        {
            val c = coach[0] ?: RunCoach(own, lang) { own.container.wake.isRinging }.also { coach[0] = it }
            c.hush()
            // Asked for here, so also when the voice is off during a run.
            c.choices = choices.copy(voice = true)
            c.tell(listOf(app.dailylife.core.run.RunCue.Kilometre(3, 432)))
        },
        Modifier.testTag("run_voice_test"),
    )
}

@Composable
internal fun RunFileResult(file: RunsFile?) {
    val text = when (file) {
        null -> return
        RunsFile.Busy -> stringResource(R.string.meals_file_busy)
        RunsFile.Saved -> stringResource(R.string.run_file_saved)
        RunsFile.Failed -> stringResource(R.string.wake_file_failed)
        is RunsFile.Added -> when (val a = file.what) {
            RunsAdded.Wrong -> stringResource(R.string.run_file_wrong)
            is RunsAdded.Plan -> planText(a)
            is RunsAdded.Runs -> return RunsResult(a)
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("run_file_result"))
}

@Composable
private fun planText(a: RunsAdded.Plan): String = listOfNotNull(
    stringResource(
        when (a.news) {
            PlanNews.ADDED -> R.string.run_plan_added
            PlanNews.REPLACED -> R.string.run_plan_replaced
            PlanNews.ALREADY -> R.string.run_plan_already
            PlanNews.OTHER_KEPT -> R.string.run_plan_other
        },
    ),
    if (a.unread.isEmpty()) null else stringResource(R.string.run_plan_unread, a.unread.joinToString()),
).joinToString(" ")

/** The numbers of the file next to those read back from the app. */
@Composable
private fun RunsResult(r: RunsAdded.Runs) {
    val day = DateTimeFormatter.ofPattern("d MMM yyyy", LocalConfiguration.current.locales[0])
    fun LocalDate?.text() = this?.format(day) ?: "–"
    RunCard(null, "run_result") {
        Text(
            stringResource(if (r.matches) R.string.meals_same else R.string.meals_different), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = if (r.matches) Area.GROW.strong else Area.GAMING.strong, modifier = Modifier.testTag("run_file_result"),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line("", stringResource(R.string.meals_in_file), stringResource(R.string.meals_in_app))
            Line(stringResource(R.string.run_total_count), "${r.file.count}", "${r.app.count}")
            if (r.file.strength > 0) Line(stringResource(R.string.run_total_strength), "${r.file.strength}", "${r.app.strength}")
            Line(stringResource(R.string.run_total_km), kmText(r.file.km), kmText(r.app.km))
            Line(stringResource(R.string.run_total_minutes), "${r.file.minutes}", "${r.app.minutes}")
            Line(stringResource(R.string.run_total_complete), "${r.file.complete}", "${r.app.complete}")
            Line(stringResource(R.string.meals_first), r.file.first.text(), r.app.first.text())
            Line(stringResource(R.string.meals_last), r.file.last.text(), r.app.last.text())
        }
        Text(stringResource(R.string.run_added, "${r.added}"), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        r.plan?.let { Text(planText(it), style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.testTag("run_result_plan")) }
        if (r.place) Text(stringResource(R.string.run_place_taken), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        if (r.kept > 0) Text(stringResource(R.string.run_kept, "${r.kept}"), style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.testTag("run_kept"))
        if (r.unread > 0) Text(stringResource(R.string.run_unread, "${r.unread}"), style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong, modifier = Modifier.testTag("run_unread"))
    }
}

@Composable
private fun Line(name: String, file: String, app: String) {
    val color = if (name.isEmpty()) InkSecondary else if (file == app) Ink else Area.GAMING.strong
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.weight(1.2f))
        listOf(file, app).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
    }
}
