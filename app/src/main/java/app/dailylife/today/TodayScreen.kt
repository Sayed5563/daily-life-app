package app.dailylife.today

import app.dailylife.ui.nav.FeatherSettings
import app.dailylife.ui.nav.FeatherMapPin
import app.dailylife.ui.nav.FeatherLock
import app.dailylife.ui.nav.FeatherBellOff
import app.dailylife.ui.components.OpenRow
import app.dailylife.ui.components.FoldRow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.saveable.rememberSaveable
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import androidx.compose.animation.animateColorAsState
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.motion.growsInto
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.settings.Feature
import app.dailylife.ui.nav.shows
import app.dailylife.ui.theme.AccentText
import app.dailylife.core.things.Thing
import app.dailylife.setup.PermissionGuide
import app.dailylife.setup.appNotificationSettingsIntent
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LoadingGate
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherEdit
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.cardTitle
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The whole app on one page: the next prayer, the user's own list for today, and the gaming time. */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onSetCity: () -> Unit,
    onOpenPrayerSettings: () -> Unit = {},
    onAddThing: () -> Unit = {},
    onEditThing: (id: String) -> Unit = {},
    onPlay: () -> Unit = {},
    onStop: () -> Unit = {},
    onStartThing: (id: String) -> Unit = {},
    /** Ticked by hand: its timer, if it runs, has nothing left to do. */
    onTicked: (id: String) -> Unit = {},
    /** Today's focus time of a thing with a goal or limit, for its line; and starting it. */
    focusLine: @Composable (Thing) -> String? = { null },
    onFocus: (id: String) -> Unit = {},
    /** The next alarm, the meals and the run. */
    morning: @Composable (now: LocalDateTime, prayer: @Composable () -> Unit) -> Unit = { _, _ -> },
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    TodayTicker(vm)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.recheckWarnings() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // The ticking state is reduced to what the screen as a whole needs; only the clock reads every second.
    val state by remember(vm) { vm.state.map { it.steady() }.distinctUntilChanged() }.collectAsState(vm.state.value.steady())
    // Placeholder shapes show at once; the content cross-fades in over them when it is ready.
    LoadingGate(state != null, placeholder = { Box(Modifier.fillMaxSize().room()) { ScreenSkeleton(blocks = listOf(280.dp, 200.dp, 72.dp)) } }) {
        when (val s = state) {
            null -> Unit
            TodayState.NoPlace -> NoPlace(onSetCity)
            is TodayState.Ready -> Page(vm, s.ui, onOpenPrayerSettings, onAddThing, onEditThing, onPlay, onStop, onStartThing, onTicked, focusLine, onFocus, morning)
        }
    }
}

/** The state without its seconds: unchanged from one tick to the next unless something on screen really changed. */
private fun TodayState?.steady(): TodayState? = when (this) {
    is TodayState.Ready -> TodayState.Ready(
        ui.copy(
            now = ui.now.truncatedTo(ChronoUnit.MINUTES), next = ui.next.copy(remaining = Duration.ZERO),
            progress = (ui.progress * 1000).roundToInt() / 1000f, challengeRemaining = null,
        ),
    )
    else -> this
}

@Composable
private fun NoPlace(onSetCity: () -> Unit) {
    Column(
        Modifier.fillMaxSize().room().padding(32.dp).testTag("today_no_place"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.today_no_place), style = MaterialTheme.typography.bodyLarge, color = Ink)
        PrimaryPill(stringResource(R.string.today_set_city), onSetCity, Modifier.testTag("today_set_city"))
    }
}

@Composable
private fun Page(
    vm: TodayViewModel, ui: TodayUi, onOpenPrayerSettings: () -> Unit, onAddThing: () -> Unit, onEditThing: (String) -> Unit,
    onPlay: () -> Unit, onStop: () -> Unit, onStartThing: (String) -> Unit, onTicked: (String) -> Unit,
    focusLine: @Composable (Thing) -> String?, onFocus: (String) -> Unit, morning: @Composable (LocalDateTime, @Composable () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var guide by remember { mutableStateOf(false) }
    val date = ui.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalConfiguration.current.locales[0]))

    Column(
        Modifier.fillMaxSize().room().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.Screen, vertical = 20.dp).testTag("today_scroll"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(date, style = MaterialTheme.typography.titleMedium, color = InkSecondary, modifier = Modifier.testTag("today_date"))
        NextPrayerCard(vm, ui, Modifier.appearIn(0))
        // Below the countdown: that stays the first thing on the page.
        Warnings(ui.warnings) { w ->
            when (w) {
                Warning.ZONE_CHANGED -> onOpenPrayerSettings()
                Warning.LOCK_OFF -> context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                Warning.NOTIFICATIONS_OFF -> context.startActivity(appNotificationSettingsIntent(context))
                Warning.PERMISSIONS_MISSING -> guide = true
            }
        }
        DayComplete(ui.complete)
        morning(ui.now.toLocalDateTime()) { StartPrayer(vm, ui) }
        if (shows(Feature.THINGS)) MyThings(
            ui, { if (it.id !in ui.done) onTicked(it.id); vm.toggleThing(it) }, onAddThing, onEditThing, onStartThing, onStop, focusLine, onFocus, Modifier.appearIn(1),
        )
        if (shows(Feature.GAMING)) GamingRow(ui.gaming, onPlay, onStop, Modifier.appearIn(2))
        if (ui.otherThings.isNotEmpty() && shows(Feature.THINGS)) OtherDays(ui.otherThings, onEditThing, Modifier.appearIn(3))
    }

    PrayerAskDialog(vm)
    if (guide) {
        Dialog(onDismissRequest = { guide = false }) {
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Canvas).verticalScroll(rememberScrollState()).padding(16.dp)) {
                PermissionGuide(onDone = { guide = false; vm.recheckWarnings() })
            }
        }
    }
}

@Composable
private fun MyThings(
    ui: TodayUi, onToggle: (Thing) -> Unit, onAdd: () -> Unit, onEdit: (String) -> Unit,
    onStart: (String) -> Unit, onStop: () -> Unit, focusLine: @Composable (Thing) -> String?, onFocus: (String) -> Unit, modifier: Modifier = Modifier,
) {
    AppCard(modifier.fillMaxWidth().testTag("my_things")) {
        Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.things_title), style = MaterialTheme.typography.cardTitle, color = Ink)
                Text(stringResource(R.string.things_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            }
            if (ui.things.isEmpty()) {
                Text(
                    stringResource(R.string.things_empty), style = MaterialTheme.typography.bodyLarge, color = InkSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("things_empty"),
                )
            }
            ui.things.forEach { t -> key(t.id) { ThingRow(
                t, t.id in ui.done, ui.timers[t.id], ui.runningThing?.takeIf { it.id == t.id }?.minutesLeft,
                { onToggle(t) }, { onEdit(t.id) }, { onStart(t.id) }, onStop, focusLine(t), { onFocus(t.id) },
            ) } }
            Row(
                Modifier.growsInto(Routes.THING_NEW).tap(onAdd, role = Role.Button).fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).testTag("add_thing"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(FeatherPlus, null, tint = Area.PRAYER.strong, modifier = Modifier.padding(horizontal = 3.dp).size(22.dp))
                Text(
                    stringResource(R.string.things_add), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = Area.PRAYER.strong,
                )
            }
        }
    }
}

/** A tap anywhere ticks it; the pencil at the end changes it. [left]: minutes its timer has to go; [running]: while it runs. */
@Composable
private fun ThingRow(
    t: Thing, done: Boolean, left: Int?, running: Int?, onToggle: () -> Unit, onEdit: () -> Unit, onStart: () -> Unit, onStop: () -> Unit, focus: String?, onFocus: () -> Unit,
) {
    val timer = left != null && !done || running != null
    val ink by animateColorAsState(if (done) InkMuted else Ink, LocalMotion.current.tween(Motion.SCREEN), label = "thing")
    Row(Modifier.growsInto("today/thing/${t.id}").fillMaxWidth().testTag("thing_row_${t.id}"), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).tap(onToggle, haptic = true, finishes = !done, role = Role.Checkbox)
                .semantics { toggleableState = ToggleableState(done) }
                .padding(start = 20.dp, top = 12.dp, bottom = 12.dp).testTag("thing_${t.id}"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CheckCircle(done, Accent, OnAccent, InkMuted)
            Column(Modifier.weight(1f)) {
                Text(
                    t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = ink, textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                if (timer) {
                    val minutes = when {
                        running != null -> pluralStringResource(R.plurals.today_limit_left, running, running)
                        left != t.minutes -> pluralStringResource(R.plurals.today_limit_left, left!!, left)
                        else -> stringResource(R.string.today_minutes, left!!)
                    }
                    Text(
                        listOfNotNull(t.time?.format(Clock24), minutes).joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                        color = if (running != null) Area.PRAYER.strong else InkSecondary,
                    )
                }
                if (focus != null) Text(focus, style = MaterialTheme.typography.bodyMedium, color = AccentText, modifier = Modifier.testTag("thing_focus_${t.id}"))
            }
            if (t.time != null && !timer) Text(t.time!!.format(Clock24), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        if (running != null) SecondaryPill(stringResource(R.string.gaming_stop), Area.PRAYER, onStop, Modifier.testTag("stop_${t.id}"), haptic = true)
        else if (timer) SecondaryPill(stringResource(R.string.thing_start), Area.PRAYER, onStart, Modifier.testTag("start_${t.id}"), haptic = true)
        else if (focus != null && !done) SecondaryPill(stringResource(R.string.thing_start), Area.PRAYER, onFocus, Modifier.testTag("start_focus_${t.id}"), haptic = true)
        EditButton(t, onEdit)
    }
}

@Composable
private fun EditButton(t: Thing, onEdit: () -> Unit) {
    Box(
        Modifier.tap(onEdit, role = Role.Button, focusShape = CircleShape).size(52.dp).testTag("edit_${t.id}"), contentAlignment = Alignment.Center,
    ) {
        Icon(FeatherEdit, stringResource(R.string.things_edit, t.name), tint = InkMuted, modifier = Modifier.size(18.dp))
    }
}

/** What is on the list but not for today, so it can still be found and changed. */
@Composable
private fun OtherDays(things: List<Thing>, onEdit: (String) -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier.fillMaxWidth().testTag("other_days")) {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Text(
                stringResource(R.string.things_other_days), style = MaterialTheme.typography.labelLarge, color = InkSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            things.forEach { t ->
                Row(Modifier.growsInto("today/thing/${t.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 20.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(t.name, style = MaterialTheme.typography.titleMedium, color = InkSecondary)
                        Text(daysLine(t), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    EditButton(t) { onEdit(t.id) }
                }
            }
        }
    }
}

@Composable
private fun daysLine(t: Thing): String {
    val locale = LocalConfiguration.current.locales[0]
    val days = t.days.sorted().joinToString(stringResource(R.string.list_separator)) { it.getDisplayName(JavaTextStyle.SHORT, locale) }
    return if (t.time == null) days else "$days · ${t.time!!.format(Clock24)}"
}

@Composable
private fun GamingRow(g: GamingUi, onPlay: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val running = g.runningMin
    AppCard(modifier.fillMaxWidth().testTag("gaming")) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconCircle(FeatherMonitor, Area.GAMING, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tile_gaming), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    when {
                        running != null -> pluralStringResource(R.plurals.gaming_running, running, running)
                        g.leftMin == 0 -> stringResource(R.string.gaming_none_left)
                        g.locked -> stringResource(R.string.gaming_locked)
                        else -> pluralStringResource(R.plurals.gaming_left, g.leftMin, g.leftMin)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("gaming_status"),
                )
            }
            if (running != null) SecondaryPill(stringResource(R.string.gaming_stop), Area.GAMING, onStop, Modifier.testTag("gaming_stop"), haptic = true)
            else PrimaryPill(stringResource(R.string.gaming_play), onPlay, Modifier.testTag("gaming_play"), haptic = true, enabled = g.leftMin > 0 && !g.locked)
        }
    }
}

/** One line for everything that is off; opened, each with its way to put it right. A single one is there at once. */
@Composable
private fun Warnings(all: List<Warning>, onOpen: (Warning) -> Unit) {
    if (all.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val names = all.map { stringResource(it.title) }
    AppCard(Modifier.fillMaxWidth().testTag("warning_banner"), RowShapeA) {
        val one = all.singleOrNull()
        if (one != null) {
            OpenRow(one.icon, Area.AMBER, names[0], "", "banner_action_${one.name}", last = true, sub = stringResource(one.text)) { onOpen(one) }
            return@AppCard
        }
        Column {
            FoldRow(
                FeatherBellOff, Area.AMBER, pluralStringResource(R.plurals.warn_many, all.size, all.size), if (open) null else names.joinToString(" · "), open, "warnings",
            ) { open = !open }
            if (open) all.forEachIndexed { i, w ->
                OpenRow(w.icon, Area.AMBER, names[i], "", "banner_action_${w.name}", last = i == all.lastIndex, sub = stringResource(w.text)) { onOpen(w) }
            }
        }
    }
}

private val Warning.title: Int get() = when (this) {
    Warning.ZONE_CHANGED -> R.string.warn_zone_title
    Warning.LOCK_OFF -> R.string.lock_off_warning_title
    Warning.NOTIFICATIONS_OFF -> R.string.warn_notif_title
    Warning.PERMISSIONS_MISSING -> R.string.warn_perms_title
}

private val Warning.text: Int get() = when (this) {
    Warning.ZONE_CHANGED -> R.string.warn_zone_text
    Warning.LOCK_OFF -> R.string.lock_off_warning_text
    Warning.NOTIFICATIONS_OFF -> R.string.warn_notif_text
    Warning.PERMISSIONS_MISSING -> R.string.warn_perms_text
}

private val Warning.icon: ImageVector get() = when (this) {
    Warning.ZONE_CHANGED -> FeatherMapPin
    Warning.LOCK_OFF -> FeatherLock
    Warning.NOTIFICATIONS_OFF -> FeatherBellOff
    Warning.PERMISSIONS_MISSING -> FeatherSettings
}
