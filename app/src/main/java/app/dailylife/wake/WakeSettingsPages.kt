package app.dailylife.wake

import app.dailylife.ui.motion.growsInto
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeEntry
import app.dailylife.core.wake.WakeOutcome
import app.dailylife.core.wake.WakeProfile
import app.dailylife.core.wake.WakeSkip
import app.dailylife.core.wake.WakeStats
import app.dailylife.me.duration
import app.dailylife.me.settings.SettingsPage
import app.dailylife.setup.TimeCard
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.Choices
import app.dailylife.ui.components.EmptyCard
import app.dailylife.ui.components.Notice
import app.dailylife.ui.components.OpenRow
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.RoundButton
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.components.SwitchRow
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherBellOff
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherEdit
import app.dailylife.ui.nav.FeatherEye
import app.dailylife.ui.nav.FeatherFile
import app.dailylife.ui.nav.FeatherImage
import app.dailylife.ui.nav.FeatherLayers
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Good
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.thin
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything about the alarm clock that is not one alarm. [onOpen] takes the last part of a route: "defaults", "profiles"… */
@Composable
fun WakeSettingsScreen(wake: WakeAlarms, sounds: WakeSounds, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val rules by wake.settings.rules.collectAsState()
    val look by wake.settings.look.collectAsState()
    val history = shows(Feature.HISTORY)
    SettingsPage(stringResource(R.string.wake_settings), "wake_settings", onBack) {
        AppCard(Modifier.fillMaxWidth()) {
            if (shows(Feature.PROFILES)) OpenRow(
                FeatherLayers, Area.PRAYER, stringResource(R.string.wake_profiles), rules.profile?.name ?: stringResource(R.string.wake_off), "wake_open_profiles", modifier = Modifier.growsInto("wake/profiles")
            ) { onOpen("profiles") }
            if (shows(Feature.QUIET_HOURS)) OpenRow(
                FeatherMoon, Area.SLATE, stringResource(R.string.wake_quiet),
                if (rules.quiet.on) rules.quiet.from.format(WakeTime) + "–" + rules.quiet.to.format(WakeTime) else stringResource(R.string.wake_off), "wake_open_quiet", modifier = Modifier.growsInto("wake/quiet")
            ) { onOpen("quiet") }
            if (shows(Feature.RINGING_LOOK)) OpenRow(FeatherImage, Area.READING, stringResource(R.string.wake_look), wallName(look.wall), "wake_open_look", modifier = Modifier.growsInto("wake/look")) { onOpen("look") }
            OpenRow(FeatherSettings, Area.CYAN, stringResource(R.string.wake_defaults), "", "wake_open_defaults", modifier = Modifier.growsInto("wake/defaults")) { onOpen("defaults") }
            if (history) OpenRow(FeatherClock, Area.GROW, stringResource(R.string.wake_history), "", "wake_open_history", last = true, modifier = Modifier.growsInto("wake/history")) { onOpen("history") }
            else OpenRow(FeatherFile, Area.SLATE, stringResource(R.string.wake_log), "", "wake_log_open", last = true, modifier = Modifier.growsInto("wake/log")) { onOpen("log") }
        }
        AppCard(Modifier.fillMaxWidth(), RowShapeA) {
            SwitchRow(stringResource(R.string.wake_24), stringResource(R.string.wake_24_sub), look.hour24, "wake_24") { wake.settings.setLook(look.copy(hour24 = it)) }
        }
        WakeFiles(wake, sounds)
    }
}

/** What a new alarm starts with. */
@Composable
fun WakeDefaultsScreen(wake: WakeAlarms, sounds: WakeSounds, onBack: () -> Unit) {
    val d by wake.settings.defaults.collectAsState()
    SettingsPage(stringResource(R.string.wake_defaults), "wake_defaults", onBack) {
        Text(stringResource(R.string.wake_defaults_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        WakeSection(R.string.wake_snooze) {
            Choices(listOf(5, 10, 15, 20), d.snoozeMinutes, "wake_default_snooze", { duration(it) }) { wake.settings.setDefaults(d.copy(snoozeMinutes = it)) }
        }
        WakeOptions(sounds, d.extras) { wake.settings.setDefaults(d.copy(extras = it)) }
        Box(Modifier.height(16.dp))
    }
}

/** The alarms that will not ring because of [why], each with its time: nobody should find out in the morning. */
@Composable
private fun Silenced(wake: WakeAlarms, why: WakeSkip) {
    val alarms by wake.alarms.collectAsState()
    val rules by wake.settings.rules.collectAsState()
    val quiet = remember(alarms, rules) { alarms.filter { it.on && !it.timer }.mapNotNull { a -> wake.skipped(a)?.takeIf { it.why == why }?.let { a } } }
    if (quiet.isEmpty()) return
    val names = quiet.sortedBy { it.time }.joinToString(stringResource(R.string.list_separator)) { listOf(it.time.format(WakeTime), it.name).filter(String::isNotBlank).joinToString(" ") }
    Notice(FeatherBellOff, stringResource(R.string.wake_silenced, names), "wake_silenced")
}

@Composable
fun WakeQuietScreen(wake: WakeAlarms, onBack: () -> Unit) {
    val rules by wake.settings.rules.collectAsState()
    val q = rules.quiet
    fun set(change: (app.dailylife.core.wake.QuietHours) -> app.dailylife.core.wake.QuietHours) = wake.setRules { it.copy(quiet = change(it.quiet)) }
    SettingsPage(stringResource(R.string.wake_quiet), "wake_quiet", onBack) {
        Text(stringResource(R.string.wake_quiet_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        AppCard(Modifier.fillMaxWidth(), RowShapeA) {
            SwitchRow(stringResource(R.string.wake_quiet), null, q.on, "wake_quiet_on") { on -> set { it.copy(on = on) } }
        }
        Silenced(wake, WakeSkip.QUIET)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeCard(Modifier.weight(1f), R.string.wake_from, q.from, dark = false, tag = "wake_quiet_from") { t -> set { it.copy(from = t) } }
            TimeCard(Modifier.weight(1f), R.string.wake_to, q.to, dark = false, tag = "wake_quiet_to") { t -> set { it.copy(to = t) } }
        }
        AppCard(Modifier.fillMaxWidth(), RowShapeA) {
            SwitchRow(stringResource(R.string.wake_quiet_important), stringResource(R.string.wake_quiet_important_sub), q.importantRings, "wake_quiet_important") { on -> set { it.copy(importantRings = on) } }
        }
    }
}

@Composable
fun WakeProfilesScreen(wake: WakeAlarms, onBack: () -> Unit) {
    val rules by wake.settings.rules.collectAsState()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val profile = rules.profiles.firstOrNull { it.id == editing }
    if (profile != null) {
        BackHandler { editing = null }
        return ProfileEdit(wake, profile) { editing = null }
    }
    val new = stringResource(R.string.wake_profile_new)
    SettingsPage(stringResource(R.string.wake_profiles), "wake_profiles", onBack) {
        Text(stringResource(R.string.wake_profiles_sub), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        Silenced(wake, WakeSkip.PROFILE)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileRow(stringResource(R.string.wake_profile_all), stringResource(R.string.wake_profile_all_sub), rules.profile == null, "wake_profile_none", null) { wake.setRules { it.copy(activeProfile = null) } }
            rules.profiles.forEach { p ->
                ProfileRow(
                    p.name, pluralStringResource(R.plurals.wake_profile_count, p.alarms.size, p.alarms.size), rules.profile?.id == p.id, "wake_profile_${p.id}", { editing = p.id },
                ) { wake.setRules { it.copy(activeProfile = p.id) } }
            }
        }
        PrimaryPill(new, {
            // It starts with every alarm, so turning it on silences nothing by surprise.
            val p = WakeProfile(UUID.randomUUID().toString(), new, wake.alarms.value.filter { !it.timer }.map { it.id }.toSet())
            wake.setRules { it.copy(profiles = it.profiles + p) }
            editing = p.id
        }, Modifier.fillMaxWidth().testTag("wake_profile_add"), icon = FeatherPlus)
    }
}

@Composable
private fun ProfileRow(name: String, sub: String, on: Boolean, tag: String, onEdit: (() -> Unit)?, onChoose: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(onChoose, haptic = true, role = Role.RadioButton, focusShape = RowShapeA).semantics { selected = on }.heightIn(min = 72.dp)
                    .padding(horizontal = 18.dp, vertical = 12.dp).testTag(tag),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Tick(on)
                Column {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                }
            }
            if (onEdit != null) Box(Modifier.tap(onEdit, role = Role.Button, focusShape = CircleShape).size(56.dp).testTag("${tag}_edit"), contentAlignment = Alignment.Center) {
                Icon(FeatherEdit, stringResource(R.string.things_edit, name), tint = InkMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun Tick(on: Boolean) = Box(
    Modifier.size(26.dp).clip(CircleShape).then(if (on) Modifier.background(Accent) else Modifier.border(2.dp, InkMuted, CircleShape)), contentAlignment = Alignment.Center,
) { if (on) Icon(FeatherCheck, null, tint = app.dailylife.ui.theme.OnAccent, modifier = Modifier.size(16.dp)) }

@Composable
private fun ProfileEdit(wake: WakeAlarms, p: WakeProfile, onBack: () -> Unit) {
    val alarms by wake.alarms.collectAsState()
    val focus = LocalFocusManager.current
    var name by rememberSaveable(p.id) { mutableStateOf(p.name) }
    fun set(change: (WakeProfile) -> WakeProfile) = wake.setRules { r -> r.copy(profiles = r.profiles.map { if (it.id == p.id) change(it) else it }) }
    val copyName = stringResource(R.string.wake_profile_copy_name, p.name)
    SettingsPage(p.name, "wake_profile_edit", onBack) {
        WakeSection(R.string.wake_name) {
            TextInput(name, { name = it.take(40); if (name.isNotBlank()) set { x -> x.copy(name = name.trim()) } }, stringResource(R.string.wake_profile_new), "wake_profile_name") { focus.clearFocus() }
        }
        WakeSection(R.string.wake_profile_which) {
            alarms.filter { !it.timer }.sortedBy { it.time }.forEach { a: WakeAlarm ->
                val on = a.id in p.alarms
                Row(
                    Modifier.tap({ set { it.copy(alarms = if (on) it.alarms - a.id else it.alarms + a.id) } }, haptic = true, role = Role.Checkbox).fillMaxWidth().heightIn(min = 52.dp)
                        .semantics { selected = on }.testTag("wake_profile_alarm_${a.id}"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Tick(on)
                    Text(a.time.format(WakeTime), style = MaterialTheme.typography.thin(26, 300), color = Ink)
                    Text(listOf(a.name, whenText(a, wake)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.weight(1f))
                }
            }
            if (alarms.none { !it.timer }) Text(stringResource(R.string.wake_none), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        }
        SecondaryPill(stringResource(R.string.wake_profile_copy), Area.PRAYER, {
            wake.setRules { it.copy(profiles = it.profiles + p.copy(id = UUID.randomUUID().toString(), name = copyName)) }
            onBack()
        }, Modifier.fillMaxWidth().testTag("wake_profile_copy"))
        SecondaryPill(stringResource(R.string.wake_profile_delete), Area.GAMING, {
            wake.setRules { r -> r.copy(profiles = r.profiles.filterNot { it.id == p.id }, activeProfile = r.activeProfile.takeIf { it != p.id }) }
            onBack()
        }, Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("wake_profile_delete"))
    }
}

@Composable
internal fun wallName(w: WakeWallpaper): String = stringResource(
    when (w) {
        WakeWallpaper.SUNRISE -> R.string.wall_sunrise
        WakeWallpaper.INK -> R.string.wall_ink
        WakeWallpaper.DAWN -> R.string.wall_dawn
        WakeWallpaper.EMBER -> R.string.wall_ember
        WakeWallpaper.BLOOM -> R.string.wall_bloom
        WakeWallpaper.FOREST -> R.string.wall_forest
        WakeWallpaper.TIDE -> R.string.wall_tide
        WakeWallpaper.AURORA -> R.string.wall_aurora
        WakeWallpaper.NEBULA -> R.string.wall_nebula
        WakeWallpaper.PHOTO -> R.string.wall_photo
    },
)

/** The ringing screen: wallpaper or photo, colour and clock, with a small one at the top that shows it at once. */
@Composable
fun WakeLookScreen(wake: WakeAlarms, sounds: WakeSounds, onBack: () -> Unit) {
    val look by wake.settings.look.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var again by rememberSaveable { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val photo = rememberWakePhoto(wake.settings, look, again)
    val set = { l: WakeLook -> wake.settings.setLook(l) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val kept = withContext(Dispatchers.IO) { wake.settings.savePhoto { context.contentResolver.openInputStream(uri) } }
            failed = !kept
            if (kept) { again++; set(wake.settings.look.value.copy(wallpaper = WakeWallpaper.PHOTO.name)) }
        }
    }
    val choose = { runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }; Unit }
    Box(Modifier.fillMaxSize()) {
        SettingsPage(stringResource(R.string.wake_look), "wake_look", onBack) {
            WakeBackdrop(look, photo, Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(28.dp))) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { WakeFace(LocalTime.of(7, 0), look, 84.dp) }
            }
            SecondaryPill(stringResource(R.string.wake_preview), Area.PRAYER, { preview = true }, Modifier.fillMaxWidth().testTag("wake_look_preview"), icon = FeatherEye)
            WakeSection(R.string.wake_wallpaper) {
                WakeWallpaper.entries.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { w ->
                            val on = w == look.wall
                            val name = wallName(w)
                            Column(
                                Modifier.weight(1f).tap({ if (w == WakeWallpaper.PHOTO) choose() else set(look.copy(wallpaper = w.name)) }, haptic = true, role = Role.RadioButton)
                                    .semantics { selected = on; contentDescription = name }.testTag("wall_${w.name}"),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(14.dp)).then(if (on) Modifier.border(3.dp, Accent, RoundedCornerShape(14.dp)) else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WakeBackdrop(look.copy(wallpaper = w.name), photo, Modifier.fillMaxSize().padding(if (on) 5.dp else 0.dp).clip(RoundedCornerShape(10.dp))) {
                                        if (w == WakeWallpaper.PHOTO) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(FeatherImage, null, tint = app.dailylife.ui.theme.OnHero, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                                Text(name, style = MaterialTheme.typography.bodySmall, color = if (on) AccentText else InkSecondary, maxLines = 1)
                            }
                        }
                    }
                }
                Text(stringResource(if (failed) R.string.wall_photo_failed else R.string.wall_photo_sub), style = MaterialTheme.typography.bodySmall, color = if (failed) Area.GAMING.strong else InkSecondary)
            }
            WakeSection(R.string.wake_accent) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    WakeAccent.entries.forEach { a ->
                        val on = a == look.tint
                        val name = stringResource(
                            when (a) { WakeAccent.AMBER -> R.string.accent_amber; WakeAccent.BLUE -> R.string.accent_blue; WakeAccent.PURPLE -> R.string.accent_purple; WakeAccent.GREEN -> R.string.accent_green },
                        )
                        Box(
                            Modifier.tap({ set(look.copy(accent = a.name)) }, haptic = true, role = Role.RadioButton, focusShape = CircleShape).size(48.dp).clip(CircleShape).background(a.color())
                                .semantics { selected = on; contentDescription = name }.testTag("accent_${a.name}"),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(FeatherCheck, null, tint = app.dailylife.ui.theme.OnAccent, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
            WakeSection(R.string.wake_clock_style) {
                Choices(WakeClock.entries, look.face, "clock", {
                    stringResource(when (it) { WakeClock.THIN -> R.string.clock_thin; WakeClock.BOLD -> R.string.clock_bold; WakeClock.DIGITAL -> R.string.clock_digital; WakeClock.ROUND -> R.string.clock_round })
                }) { set(look.copy(clock = it.name)) }
            }
            Box(Modifier.height(8.dp))
        }
        if (preview) WakePreview(wake, sounds, remember { WakeAlarm(0, LocalTime.of(7, 0), extras = wake.settings.defaults.value.extras) }) { preview = false }
    }
}

/** The ringing screen as it will be, with its sound, and after Stop the sound that comes then. The cross ends it at any time. No alarm is touched. */
@Composable
internal fun WakePreview(wake: WakeAlarms, sounds: WakeSounds, alarm: WakeAlarm, onClose: () -> Unit) {
    val context = LocalContext.current
    val look by wake.settings.look.collectAsState()
    val photo = rememberWakePhoto(wake.settings, look)
    BackHandler(onBack = onClose)
    val e = alarm.extras
    val close by rememberUpdatedState(onClose)
    var after by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(after) {
        val sound = runCatching {
            val part = if (after) WakeSoftService.after(sounds, e) { close() }
            else WakePart(sounds.file(e.sound), WakeTone.of(e.sound)?.raw ?: R.raw.wake_tone, e.volume, fadeSeconds = e.fadeSeconds, vibration = e.vibration, alarm = false)
            WakeSoftService.playerFactory(context, part).also { it.start() }
        }.getOrNull()
        onDispose { runCatching { sound?.stop() } }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.currentStateFlow.collect { if (!it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) onClose() } }
    Box(Modifier.fillMaxSize().testTag("wake_previewing")) {
        // The task is left out: a preview must always be one tap from its end.
        if (after) WakeDoneScreen(alarm.time, true, onClose, look, photo, must = e.afterMust)
        else WakeRingScreen(
            alarm.time, listOf(alarm.copy(extras = e.copy(task = app.dailylife.core.wake.WakeTaskKind.NONE))), onClose,
            onStop = { if (e.after != null) after = true else onClose() }, look = look, photo = photo,
        )
        RoundButton(FeatherX, stringResource(R.string.wake_close), "wake_preview_close", Modifier.align(Alignment.TopEnd).padding(16.dp), fill = app.dailylife.ui.theme.OnHeroSoft, tint = app.dailylife.ui.theme.OnHero, onClick = onClose)
    }
}

/** What the alarms did, newest first, and what that adds up to. */
@Composable
fun WakeHistoryScreen(wake: WakeAlarms, onLog: () -> Unit, onBack: () -> Unit) {
    val all by wake.settings.history.collectAsState()
    val resources = LocalContext.current.resources
    var asking by remember { mutableStateOf(false) }
    val messages = LocalMessages.current
    val cleared = stringResource(R.string.wake_history_cleared)
    SettingsPage(stringResource(R.string.wake_history), "wake_history", onBack) {
        if (all.isEmpty()) EmptyCard(FeatherClock, stringResource(R.string.wake_history_none), stringResource(R.string.wake_history_none_sub), "wake_history_none")
        else {
            val now = remember(all) { wake.now() }
            val zone = ZoneId.systemDefault()
            val s = remember(all) { WakeStats.of(all, now, zone) }
            AppCard(Modifier.fillMaxWidth().testTag("wake_stats")) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column {
                        Text("${s.streak}", style = MaterialTheme.typography.thin(64), color = Ink, modifier = Modifier.testTag("wake_streak"))
                        Text(pluralStringResource(R.plurals.wake_streak, s.streak), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Stat("${s.rings}", stringResource(R.string.wake_stat_rings), Modifier.weight(1f))
                        Stat(s.answered?.let { "$it%" } ?: "–", stringResource(R.string.wake_stat_answered), Modifier.weight(1f))
                        Stat(s.tasksSolved?.let { "$it%" } ?: "–", stringResource(R.string.wake_stat_tasks), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Stat("${s.snoozesToday}", stringResource(R.string.wake_stat_today), Modifier.weight(1f))
                        Stat("%.1f".format(Locale.ROOT, s.averageSnoozes), stringResource(R.string.wake_stat_average), Modifier.weight(1f))
                        Stat(s.mostUsed ?: "–", stringResource(R.string.wake_stat_most), Modifier.weight(1f))
                    }
                }
            }
            val today = now.atZone(zone).toLocalDate()
            all.groupBy { it.at.atZone(zone).toLocalDate() }.entries.take(DAYS).forEach { (day, entries) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dayName(resources, day, today), style = MaterialTheme.typography.cardTitle, color = Ink, modifier = Modifier.padding(horizontal = 4.dp))
                    AppCard(Modifier.fillMaxWidth(), RowShapeA) { entries.forEach { Entry(it) } }
                }
            }
        }
        SecondaryPill(stringResource(R.string.wake_log), Area.SLATE, onLog, Modifier.fillMaxWidth().testTag("wake_log_open"), icon = FeatherFile)
        if (all.isNotEmpty()) SecondaryPill(stringResource(R.string.wake_history_clear), Area.GAMING, { asking = true }, Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("wake_history_clear"))
    }
    if (asking) AlertDialog(
        { asking = false }, title = { Text(stringResource(R.string.wake_history_clear)) }, text = { Text(stringResource(R.string.wake_history_clear_sub)) },
        confirmButton = { TextButton({ asking = false; wake.settings.clearHistory(); messages.show(cleared) }, Modifier.testTag("wake_history_clear_yes")) { Text(stringResource(R.string.wake_history_clear), color = Area.GAMING.strong) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.wake_cancel), color = InkSecondary) } },
    )
}

/** As many days as the page shows; the numbers count everything kept. */
private const val DAYS = 60

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.thin(if (value.length > 5) 18 else 28, 300), color = Ink, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
    }
}

@Composable
private fun Entry(e: WakeEntry) {
    val zone = ZoneId.systemDefault()
    val (word, colour, icon) = when (e.outcome) {
        WakeOutcome.STOPPED -> Triple(R.string.wake_o_stopped, Good, FeatherCheck)
        WakeOutcome.SOLVED -> Triple(R.string.wake_o_solved, Good, FeatherCheck)
        WakeOutcome.GAVE_UP -> Triple(R.string.wake_o_gave_up, Area.GAMING.strong, FeatherX)
        WakeOutcome.MISSED -> Triple(R.string.wake_o_missed, Area.GAMING.strong, FeatherX)
        WakeOutcome.SKIPPED_QUIET -> Triple(R.string.wake_o_quiet, Area.AMBER.strong, FeatherMoon)
        WakeOutcome.SKIPPED_PROFILE -> Triple(R.string.wake_o_profile, Area.AMBER.strong, FeatherBellOff)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).testTag("wake_entry"), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(e.at.atZone(zone).toLocalTime().format(WakeTime), style = MaterialTheme.typography.thin(if (hour24) 26 else 20, 300), color = Ink, modifier = Modifier.width(84.dp), maxLines = 1)
        Column(Modifier.weight(1f)) {
            Text(e.name.ifBlank { stringResource(R.string.wake_ringing) }, style = MaterialTheme.typography.titleMedium, color = Ink, maxLines = 1)
            Text(
                listOfNotNull(stringResource(word), if (e.snoozes > 0) pluralStringResource(R.plurals.wake_snoozed_times, e.snoozes, e.snoozes) else null).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = colour,
            )
        }
        Icon(icon, null, tint = colour, modifier = Modifier.size(20.dp))
    }
}
