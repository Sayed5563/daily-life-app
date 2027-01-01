package app.dailylife.run

import androidx.compose.runtime.LaunchedEffect
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.motion.growsInto
import app.dailylife.ui.theme.thin
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.Good
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.nav.FeatherRun
import app.dailylife.ui.nav.FeatherPlay
import app.dailylife.ui.nav.FeatherLayers
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.motion.tap
import app.dailylife.ui.components.TabPage
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.OpenRow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.run.RunAdvice
import app.dailylife.core.run.RunSession
import app.dailylife.core.run.RunStats
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.train.Move
import app.dailylife.core.train.Workout
import app.dailylife.me.settings.SettingsPage
import app.dailylife.today.MorningRow
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

internal val RunArea = Area.PRAYER

/** What stands between the phone and a measured distance. */
internal enum class RunProblem { NOT_ALLOWED, GPS_OFF, SAVER }

internal fun runProblem(context: Context): RunProblem? {
    val power = context.getSystemService(PowerManager::class.java)
    return when {
        !RunService.mayLocate(context) -> RunProblem.NOT_ALLOWED
        context.getSystemService(LocationManager::class.java)?.let { runCatching { it.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) } != true -> RunProblem.GPS_OFF
        power != null && power.isPowerSaveMode && android.os.Build.VERSION.SDK_INT >= 28 &&
            power.locationPowerSaveMode !in listOf(PowerManager.LOCATION_MODE_NO_CHANGE, PowerManager.LOCATION_MODE_FOREGROUND_ONLY) -> RunProblem.SAVER
        else -> null
    }
}

/** The next run and everything around it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RunScreen(vm: RunViewModel, onRun: () -> Unit, onPlan: () -> Unit, onLog: () -> Unit, onSettings: () -> Unit, startNow: Boolean = false, onStarted: () -> Unit = {}, onWorkout: () -> Unit = {}, onHow: (Move) -> Unit = {}, onFindStart: () -> Unit = {}) {
    val shown by vm.ui.collectAsState()
    val active by vm.active.collectAsState()
    val workout by vm.workout.collectAsState()
    val context = LocalContext.current
    RunTicker(vm)
    var problem by remember { mutableStateOf(runProblem(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) problem = runProblem(context) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { problem = runProblem(context) }
    var asked by rememberSaveable { mutableStateOf(false) }
    fun start(session: RunSession) {
        vm.start(session)
        RunService.ensure(context)
        onRun()
    }

    // Asked for on the home screen: only today's run, and only when its distance can be measured. Otherwise the page says what is missing.
    LaunchedEffect(startNow, shown != null) {
        val ui = shown ?: return@LaunchedEffect
        if (!startNow) return@LaunchedEffect
        onStarted()
        if (active != null) onRun() else if (workout != null) onWorkout() else ui.next?.takeIf { it.runs && ui.nextDate == ui.today && runProblem(context) == null }?.let(::start)
    }

    TabPage(
        stringResource(R.string.run_title), "run_screen", shown?.let { weekLine(it) }?.takeIf { it.isNotEmpty() }, "run_week",
        actions = { RoundButton(FeatherSettings, stringResource(R.string.run_settings), "run_to_settings", onClick = onSettings) },
    ) {
        val ui = shown ?: return@TabPage
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (active != null) RunCard(stringResource(if (active!!.ended) R.string.run_not_saved else R.string.run_going_on), "run_active") {
                Text(stringResource(R.string.run_going_on_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
                PrimaryPill(stringResource(R.string.run_open), onRun, Modifier.fillMaxWidth().testTag("run_open_active"))
            }
            problem?.let { p ->
                Problem(p) {
                    when (p) {
                        // Android asks twice at most; after that only its own settings page helps.
                        RunProblem.NOT_ALLOWED -> if (asked) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                        } else {
                            asked = true
                            ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                        RunProblem.GPS_OFF -> runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                        RunProblem.SAVER -> runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
                    }
                }
            }
            if (ui.asksStart && ui.state.choices.start.run { day == null && !later } && active == null && workout == null) StartCard(vm, ui, onFindStart)
            NextRun(vm, ui, active == null && workout == null, ::start)
            if (ui.workouts || workout != null) TrainCard(vm, ui, active == null, onHow, onWorkout) else ui.strength?.let { Strength(vm, it) }
            Numbers(ui.stats)
            Ahead(ui)
            RunCard(stringResource(R.string.run_kind_free), "run_free") {
                Text(stringResource(R.string.run_free_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StarterPlan.freeMinutes.forEach { m ->
                        SecondaryPill(stringResource(R.string.run_min, "$m"), RunArea, { start(StarterPlan.free(m)) }, Modifier.testTag("run_free_$m"), enabled = active == null && workout == null)
                    }
                }
            }
            AppCard(Modifier.fillMaxWidth(), RowShapeA) {
                OpenRow(FeatherLayers, RunArea, stringResource(R.string.run_plan), "", "run_to_plan", modifier = Modifier.growsInto(Routes.RUN_PLAN), onClick = onPlan)
                OpenRow(FeatherClock, RunArea, stringResource(R.string.run_log), runsCount(ui.stats.runs), "run_to_log", last = true, modifier = Modifier.growsInto(Routes.RUN_LOG), onClick = onLog)
            }
            Text(stringResource(R.string.run_safety), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
    }
}

@Composable
private fun Problem(p: RunProblem, onFix: () -> Unit) {
    val (text, action) = when (p) {
        RunProblem.NOT_ALLOWED -> R.string.run_need_location to R.string.perm_allow
        RunProblem.GPS_OFF -> R.string.run_need_gps to R.string.perm_open_settings
        RunProblem.SAVER -> R.string.run_need_no_saver to R.string.perm_open_settings
    }
    Column(
        Modifier.fillMaxWidth().clip(RowShapeA).background(Area.AMBER.tint).padding(16.dp).testTag("run_problem"), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = Ink)
        PrimaryPill(stringResource(action), onFix, Modifier.testTag("run_fix"))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextRun(vm: RunViewModel, ui: RunUi, canStart: Boolean, onStart: (RunSession) -> Unit) {
    val words = rememberRunWords()
    val messages = LocalMessages.current
    val undo = stringResource(R.string.msg_undo)
    var moving by rememberSaveable { mutableStateOf(false) }
    val session = ui.next
    RunCard(null, "run_next") {
        if (session == null) {
            Text(stringResource(R.string.run_advice_finished), style = MaterialTheme.typography.titleMedium, color = Ink)
            SecondaryPill(stringResource(R.string.run_restart), RunArea, { vm.move { it.copy(position = 0, date = null) } }, Modifier.testTag("run_restart"))
            return@RunCard
        }
        Column {
            Text(runDay(ui.nextDate, ui.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AccentText, modifier = Modifier.testTag("run_when"))
            // One line for whoever listens; the large number below says the same to the eye.
            Text("${words.name(session.kind)} · ${words.length(session)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.testTag("run_what"))
        }
        if (session.runs) {
            Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val km = session.km > 0
                val number = if (km) kmText(session.km) else "${session.steps.sumOf { it.seconds ?: 0 } / 60}"
                Text(number, style = MaterialTheme.typography.thin(if (number.length > 4) 76 else 92, 200), color = Ink)
                Text(stringResource(if (km) R.string.run_unit_km else R.string.run_unit_min), style = MaterialTheme.typography.titleLarge, color = InkSecondary, modifier = Modifier.padding(bottom = 16.dp))
            }
            Parts(session, Modifier.fillMaxWidth())
        }
        RunDetails(session, ui.state)
        val (advice, back) = when (ui.advice) {
            RunAdvice.START -> R.string.run_advice_start to 0
            RunAdvice.DONE_TODAY -> R.string.run_advice_done to 0
            RunAdvice.REST_FIRST -> R.string.run_advice_rest to 0
            RunAdvice.BACK_ONE -> R.string.run_advice_back_one to 1
            RunAdvice.BACK_TWO -> R.string.run_advice_back_two to 2
            else -> null to 0
        }
        if (advice != null) Text(stringResource(advice), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("run_advice"))
        val before = ui.state.choices
        if (back > 0) {
            val done = stringResource(R.string.run_moved_back)
            SecondaryPill(
                stringResource(if (back == 1) R.string.run_back_one else R.string.run_back_two), RunArea,
                { vm.move { it.back(back) }; messages.show(done, undo, null) { vm.back(before) } }, Modifier.testTag("run_back"),
            )
        }
        ui.jumpTo?.let { week ->
            val moved = stringResource(R.string.start_jumped, "$week")
            Offer(stringResource(R.string.start_too_easy, "$week"), stringResource(R.string.start_jump, "$week"), "run_jump", { vm.settle() }) {
                vm.settle { it.toWeek(week) }; messages.show(moved, undo, null) { vm.undoStart(before) }
            }
        }
        if (ui.tooHard) {
            val done = stringResource(R.string.run_moved_back)
            Offer(stringResource(R.string.start_too_hard), stringResource(R.string.run_back_one), "run_ease", { vm.settle() }) {
                vm.settle { it.back(1) }; messages.show(done, undo, null) { vm.undoStart(before) }
            }
        }
        if (canStart) vm.fit.collectAsState().value?.let { RunFitNotice(it) }
        BigButton(stringResource(R.string.run_start), FeatherPlay, canStart, "run_start") { onStart(session) }
        val skipped = stringResource(R.string.run_skipped)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryPill(stringResource(R.string.run_move), RunArea, { moving = !moving }, Modifier.testTag("run_move"))
            SecondaryPill(stringResource(R.string.run_skip), RunArea, { moving = false; vm.skip(); messages.show(skipped, undo, null) { vm.back(before) } }, Modifier.testTag("run_skip"))
        }
        if (moving) {
            Text(stringResource(R.string.run_move_to), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            val locale = LocalConfiguration.current.locales[0]
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0L..7L).map(ui.today::plusDays).filter { it != ui.today || ui.lastRun != ui.today }.forEach { d ->
                    val moved = stringResource(R.string.run_moved, runDay(d, ui.today))
                    SecondaryPill(
                        if (d <= ui.today.plusDays(1)) runDay(d, ui.today) else "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${d.dayOfMonth}",
                        if (d == ui.nextDate) Area.FOCUS else RunArea,
                        { moving = false; vm.move { it.moveTo(d) }; messages.show(moved, undo, null) { vm.back(before) } }, Modifier.testTag("run_move_${d}"),
                    )
                }
            }
        }
    }
}

/** Something the app suggests; the user decides. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Offer(text: String, action: String, tag: String, onStay: () -> Unit, onAction: () -> Unit) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("${tag}_text"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryPill(action, onAction, Modifier.testTag(tag))
        SecondaryPill(stringResource(R.string.start_stay), RunArea, onStay, Modifier.testTag("run_stay"))
    }
}

/** The run as one bar: each part as long as it takes, the hard ones bright. */
@Composable
internal fun Parts(session: RunSession, modifier: Modifier = Modifier, done: Float = 0f) {
    // About three metres a second, so that parts by time and parts by distance can stand in one bar.
    val sizes = session.steps.map { it.metres?.toFloat() ?: (it.seconds!! * 3f) }
    val all = sizes.sum()
    if (all <= 0) return
    Row(modifier.height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        var before = 0f
        session.steps.forEachIndexed { i, s ->
            val from = before / all
            before += sizes[i]
            val color = when { !s.kind.running -> Inset; s.kind.easy -> lerp(Surface, Accent, 0.4f); else -> Accent }
            Box(Modifier.weight(sizes[i].coerceAtLeast(all * 0.02f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (done > 0 && from < done) Good else color))
        }
    }
}

/** The one button of the page: made for cold and sweaty hands. */
@Composable
internal fun BigButton(text: String, icon: ImageVector, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.alpha(if (enabled) 1f else 0.4f).tap(onClick, enabled = enabled, haptic = true, role = Role.Button, focusShape = RoundedCornerShape(24.dp)).fillMaxWidth().heightIn(min = 76.dp)
            .clip(RoundedCornerShape(24.dp)).background(Accent).padding(horizontal = 20.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = OnAccent, modifier = Modifier.size(26.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = OnAccent)
    }
}

@Composable
internal fun weekLine(ui: RunUi): String {
    val week = ui.progress.week ?: return ""
    val plan = ui.state.plan
    return listOfNotNull(
        stringResource(R.string.run_week, "${week.number}", "${plan.weeks.last().number}"), week.phase?.let { phaseName(it) },
        week.km.takeIf { it > 0 }?.let { stringResource(R.string.run_week_km, kmText(it)) },
    ).joinToString(" · ")
}

@Composable
internal fun phaseName(phase: String): String? = when (phase) {
    "prep" -> R.string.run_phase_prep
    "build" -> R.string.run_phase_build
    "recovery" -> R.string.run_phase_recovery
    "peak" -> R.string.run_phase_peak
    "taper" -> R.string.run_phase_taper
    "race" -> R.string.run_phase_race
    else -> null
}?.let { stringResource(it) }

/** The parts of a run and the pace of each. */
@Composable
internal fun RunDetails(session: RunSession, state: RunState) {
    val words = rememberRunWords()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (session.runs) Text(words.parts(session), style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.testTag("run_parts"))
        session.steps.filter { it.kind.running }.distinctBy { it.kind.easy to it.kind }.mapNotNull { s -> state.plan.pace(state.goal, s.kind)?.let { s to it } }
            .distinctBy { it.second }.forEach { (s, pace) ->
                Text(
                    "${stringResource(if (s.kind.easy) R.string.run_step_easy else stepName(s.kind))}: ${stringResource(R.string.run_per_km, paceText(pace))}",
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                )
            }
        if (session.runs && session.strength > 0) {
            Text(stringResource(R.string.run_plus_strength, "${session.strength}"), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
    }
}

@Composable
private fun Strength(vm: RunViewModel, session: RunSession) {
    val messages = LocalMessages.current
    val undo = stringResource(R.string.msg_undo)
    val done = stringResource(R.string.run_strength_done)
    RunCard(null, "run_strength") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${stringResource(R.string.run_kind_strength)} · ${stringResource(R.string.run_min, "${session.strength}")}", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = Ink,
                )
                Text(stringResource(R.string.run_strength_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            }
            SecondaryPill(
                stringResource(R.string.run_done), RunArea, { vm.strengthDone(session) { r -> messages.show(done, undo, null) { vm.remove(r) } } },
                Modifier.testTag("run_strength_done"), haptic = true,
            )
        }
    }
}

@Composable
private fun Ahead(ui: RunUi) {
    val words = rememberRunWords()
    val ahead = remember(ui) { ui.progress.ahead(ui.today, ui.lastRun).toList() }
    if (ahead.size < 2) return
    RunCard(stringResource(R.string.run_ahead), "run_ahead") {
        ahead.drop(1).take(3).forEach { (day, s) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(runDay(day, ui.today), style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.width(100.dp))
                Text("${words.name(s.kind)} · ${words.length(s)}", style = MaterialTheme.typography.bodyLarge, color = Ink, modifier = Modifier.weight(1f))
            }
        }
        val end = ahead.last().first.format(DateTimeFormatter.ofPattern("d MMMM yyyy", LocalConfiguration.current.locales[0]))
        Text(stringResource(R.string.run_ends, end), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("run_ends"))
    }
}

@Composable
private fun Numbers(s: RunStats) {
    RunCard(stringResource(R.string.run_numbers), "run_numbers") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RunNumber(stringResource(R.string.run_km, kmText(s.thisWeek.km)), "${stringResource(R.string.run_this_week)} · ${runsCount(s.thisWeek.runs)}", Modifier.weight(1f), "run_week_km")
            RunNumber(stringResource(R.string.run_km, kmText(s.longestKm)), stringResource(R.string.run_longest), Modifier.weight(1f))
            RunNumber(stringResource(R.string.run_km, kmText(s.km)), stringResource(R.string.run_total), Modifier.weight(1f), "run_total_km")
        }
        if (s.runs > 0) Weeks(s)
    }
}

/** Kilometres of the last 8 weeks; minutes when no run has a distance. */
@Composable
private fun Weeks(s: RunStats) {
    val byKm = s.weeks.any { it.km > 0 }
    fun value(i: Int) = s.weeks[i].let { if (byKm) it.km else it.minutes.toDouble() }
    val top = s.weeks.indices.maxOf(::value).coerceAtLeast(0.1)
    val locale = LocalConfiguration.current.locales[0]
    Text(stringResource(if (byKm) R.string.run_weeks_km else R.string.run_weeks_min), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
    Row(Modifier.fillMaxWidth().testTag("run_weeks"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        s.weeks.forEachIndexed { i, w ->
            val number = if (byKm) kmText(w.km) else "${w.minutes}"
            val day = w.monday.format(DateTimeFormatter.ofPattern("d/M", java.util.Locale.ROOT))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${w.monday.format(DateTimeFormatter.ofPattern("d MMMM", locale))}: $number" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (value(i) > 0) number else "", style = MaterialTheme.typography.labelSmall, color = InkSecondary, maxLines = 1)
                Box(
                    Modifier.fillMaxWidth().height((4 + 72 * value(i) / top).dp).clip(RoundedCornerShape(6.dp))
                        .background(if (i == s.weeks.lastIndex) Accent else RunArea.tint),
                )
                Text(day, style = MaterialTheme.typography.labelSmall, color = InkSecondary, maxLines = 1)
            }
        }
    }
}

/** On the Today page: the next run, in one line. */
@Composable
internal fun runLine(ui: RunUi): String {
    val words = rememberRunWords()
    val next = ui.next ?: return stringResource(R.string.run_advice_finished)
    val done = ui.doneToday
    val coming = "${runDay(ui.nextDate, ui.today)} · ${words.name(next.kind)} · ${words.length(next)}"
    return if (done != null) stringResource(R.string.run_done_next, coming) else coming
}

/** On the Today page: the next run, or the one that is going on. */
@Composable
fun RunRow(vm: RunViewModel, onNow: () -> Unit, onOpen: () -> Unit) {
    val ui = vm.ui.collectAsState().value ?: return
    val active by vm.active.collectAsState()
    val workout by vm.workout.collectAsState()
    RunTicker(vm)
    val train = when {
        workout != null -> stringResource(R.string.train_going_on)
        ui.workouts && ui.trainDate == ui.today -> if (ui.workout == Workout.GYM) stringResource(R.string.train_gym_today) else stringResource(R.string.train_today, stringResource(if (ui.workout == Workout.A) R.string.train_a else R.string.train_b))
        else -> null
    }
    val text = active?.let { stringResource(if (it.ended) R.string.run_not_saved else R.string.run_going_on) } ?: listOfNotNull(runLine(ui), train, vm.fit.collectAsState().value?.takeIf { it.planned }?.let { fitLine(it) }).joinToString("\n")
    MorningRow(FeatherRun, RunArea, stringResource(R.string.run_title), text, "run_row", "run_row_text") { if (active != null) onNow() else onOpen() }
}
