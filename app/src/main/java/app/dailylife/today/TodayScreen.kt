package app.dailylife.today

import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.LoadingGate
import androidx.compose.runtime.key
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.pillContentColor
import app.dailylife.ui.motion.buttonFeel
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.grow.formatCountdown
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.setup.PermissionGuide
import app.dailylife.setup.appNotificationSettingsIntent
import app.dailylife.ui.EmptyState
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherBriefcase
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherCoffee
import app.dailylife.ui.nav.FeatherDroplet
import app.dailylife.ui.nav.FeatherHome
import app.dailylife.ui.nav.FeatherHourglass
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.nav.FeatherUsers
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.CardShadow
import app.dailylife.ui.theme.HeaderShadow
import app.dailylife.ui.theme.HeaderShape
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.SlateShadow
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.slateGlows
import app.dailylife.ui.theme.softShadow
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Ground
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.SlateRail
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

private val Clock24 = DateTimeFormatter.ofPattern("HH:mm")
/** The running time limit as Today shows it: which block, and whole minutes left. */
data class ActiveLimitUi(val blockId: String, val minutesLeft: Int)

val LocalActiveLimit = compositionLocalOf<ActiveLimitUi?> { null }

private val LimitChipBg = Color(0xFFF3EDE1)
private val LimitChipFg = Color(0xFF8A6D3B)
private val CheckRing = Color(0xFFD1D5DB)
private val RailDawn = Color(0xFFEEF2F5)
/** Quieter than TextSecondary so the activity names lead. */
private val ActivityIcon = Color(0xFF8B93A1)

@Composable
fun kindName(kind: BlockKind): String = stringResource(
    when (kind) {
        BlockKind.RUN -> R.string.kind_run
        BlockKind.SHOWER -> R.string.kind_shower
        BlockKind.STUDY -> R.string.kind_study
        BlockKind.WORK -> R.string.kind_work
        BlockKind.CLEANING -> R.string.kind_cleaning
        BlockKind.READING -> R.string.kind_reading
        BlockKind.GAMING -> R.string.kind_gaming
        BlockKind.FREE_TIME -> R.string.kind_free_time
        BlockKind.COOKING -> R.string.kind_cooking
        BlockKind.CENTRE -> R.string.kind_centre
        BlockKind.FRIENDS -> R.string.kind_friends
        BlockKind.NIGHT_READING -> R.string.kind_night_reading
        BlockKind.CUSTOM -> R.string.kind_custom
    },
)

@Composable
fun blockName(block: Block): String =
    if (block.kind == BlockKind.CUSTOM) block.customTitle ?: kindName(BlockKind.CUSTOM) else kindName(block.kind)

@Composable
fun slotName(slot: PrayerSlot): String = stringResource(
    when (slot) {
        PrayerSlot.FAJR -> R.string.slot_fajr
        PrayerSlot.DHUHR_ASR -> R.string.slot_dhuhr_asr
        PrayerSlot.MAGHRIB_ISHA -> R.string.slot_maghrib_isha
    },
)

private fun kindIcon(kind: BlockKind): ImageVector = when (kind) {
    BlockKind.RUN -> FeatherActivity
    BlockKind.SHOWER -> FeatherDroplet
    BlockKind.STUDY, BlockKind.READING, BlockKind.NIGHT_READING -> FeatherBookOpen
    BlockKind.WORK -> FeatherBriefcase
    BlockKind.CLEANING -> FeatherHome
    BlockKind.GAMING, BlockKind.FREE_TIME -> FeatherMonitor
    BlockKind.COOKING -> FeatherCoffee
    BlockKind.CENTRE -> FeatherMoon
    BlockKind.FRIENDS -> FeatherUsers
    BlockKind.CUSTOM -> FeatherClock
}

@Composable
internal fun SheetButton(label: String, tag: String, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = Modifier.buttonFeel(source, enabled).fillMaxWidth().testTag(tag),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) Slate else Surface,
            contentColor = if (filled) Surface else Slate,
            disabledContainerColor = Border,
            disabledContentColor = TextDisabled,
        ),
        border = if (filled) null else BorderStroke(1.dp, Border),
        contentPadding = PaddingValues(vertical = 14.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium, color = if (enabled) (if (filled) Surface else Slate) else TextDisabled) }
}

/**
 * The day as a vertical timeline. [onStartLimit] and [onStopLimit] start and stop a block's time limit;
 * [activeLimit] is the one running now. [onSetCity] opens setup's location step.
 */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onSetCity: () -> Unit,
    onStartLimit: (Block) -> Unit = {},
    onStopLimit: () -> Unit,
    activeLimit: TimeLimitSession? = null,
    onOpenPrayerSettings: () -> Unit = {},
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Tick once a second, but only while the screen is on show.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.tick()
                delay(1_000)
            }
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.recheckWarnings() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val state by vm.state.collectAsState()
    // Placeholder shapes show at once; the content cross-fades in over them when it is ready.
    LoadingGate(state != null, placeholder = { Box(Modifier.fillMaxSize().background(Ground)) { ScreenSkeleton() } }) {
    when (val s = state) {
        null -> Unit
        TodayState.NoPlace -> NoPlace(onSetCity)
        is TodayState.Ready -> {
            val running = activeLimit?.let {
                val left = Duration.between(s.ui.now.toInstant(), it.endsAt).toMillis().coerceAtLeast(0)
                ActiveLimitUi(it.blockId, ((left + 59_999) / 60_000).toInt())
            }
            CompositionLocalProvider(LocalActiveLimit provides running) { Ready(vm, s.ui, onStartLimit, onStopLimit, onOpenPrayerSettings) }
        }
    }
    }
}

@Composable
private fun NoPlace(onSetCity: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ground).padding(32.dp).testTag("today_no_place"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.today_no_place), style = MaterialTheme.typography.bodyLarge)
        SheetButton(stringResource(R.string.today_set_city), "today_set_city", filled = true, onClick = onSetCity)
    }
}

@Composable
private fun Ready(
    vm: TodayViewModel, ui: TodayUi, onStartLimit: (Block) -> Unit, onStopLimit: () -> Unit, onOpenPrayerSettings: () -> Unit,
) {
    val context = LocalContext.current
    val ask by vm.askPrayer.collectAsState()
    var selected by remember { mutableStateOf<Block?>(null) }
    var editing by remember { mutableStateOf<Block?>(null) }
    var adding by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Ground).verticalScroll(rememberScrollState()).testTag("today_scroll")) {
        Header(ui, vm::setLanguage)
        ui.warnings.forEach { w ->
            WarningBanner(w) {
                when (w) {
                    Warning.ZONE_CHANGED -> onOpenPrayerSettings()
                    Warning.LOCK_OFF ->
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    Warning.NOTIFICATIONS_OFF -> context.startActivity(appNotificationSettingsIntent(context))
                    Warning.PERMISSIONS_MISSING -> guide = true
                }
            }
        }
        Timeline(vm, ui, onOpen = { selected = it })
        val noBlocks = ui.items.none { it is TimelineItem.Planned }
        if (noBlocks) EmptyState(
            FeatherClock, stringResource(R.string.empty_today_title), stringResource(R.string.empty_today_hint),
            stringResource(R.string.today_add_block), "today_empty", actionTag = "add_block",
        ) { adding = true } else Row(
            Modifier.tap({ adding = true }).fillMaxWidth().padding(start = 56.dp, top = 8.dp, bottom = Spacing.Section)
                .padding(vertical = 8.dp).testTag("add_block"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FeatherPlus, null, tint = Slate, modifier = Modifier.size(16.dp))
            Text(
                stringResource(R.string.today_add_block), style = MaterialTheme.typography.labelLarge,
                color = Slate, modifier = Modifier.padding(start = 8.dp),
            )
        }
    }

    ask?.let {
        AlertDialog(
            onDismissRequest = vm::dismissPrayerQuestion,
            title = { Text(stringResource(R.string.prayer_ask)) },
            confirmButton = {
                TextButton({ vm.answerPrayer(true) }, Modifier.testTag("prayer_yes")) { Text(stringResource(R.string.answer_yes)) }
            },
            dismissButton = {
                Row {
                    TextButton({ vm.answerPrayer(false) }, Modifier.testTag("prayer_no")) { Text(stringResource(R.string.answer_no)) }
                    TextButton(vm::dismissPrayerQuestion) { Text(stringResource(R.string.answer_cancel)) }
                }
            },
        )
    }

    selected?.let { block ->
        BlockSheet(
            block = block,
            name = blockName(block),
            isDone = block.id in ui.done,
            onStartLimit = onStartLimit,
            onStopLimit = onStopLimit,
            onToggleDone = { vm.toggleDone(block) },
            onEdit = { editing = block; selected = null },
            onRemove = { vm.removeToday(block) },
            onDismiss = { selected = null },
        )
    }
    editing?.let { block ->
        AddBlockSheet(initial = block, everyLabel = "", onSave = { b, _ -> vm.editToday(b) }, onDismiss = { editing = null })
    }
    if (adding) {
        AddBlockSheet(
            initial = null,
            everyLabel = stringResource(R.string.add_every, templateLabel(ui.template)),
            onSave = vm::addBlock,
            onDismiss = { adding = false },
        )
    }
    if (guide) {
        Dialog(onDismissRequest = { guide = false }) {
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Ground).verticalScroll(rememberScrollState()).padding(16.dp)) {
                PermissionGuide(onDone = { guide = false; vm.recheckWarnings() })
            }
        }
    }
}

@Composable
private fun templateLabel(t: DayTemplate?): String = stringResource(
    when (t) {
        DayTemplate.STUDENT -> R.string.day_student
        DayTemplate.WORKER -> R.string.day_worker
        DayTemplate.WEEKEND -> R.string.day_weekend
        DayTemplate.EMPTY, null -> R.string.template_empty
    },
)

private fun countdown(d: Duration): String {
    val total = d.seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
}

@Composable
private fun Header(ui: TodayUi, onLanguage: (Lang) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val date = ui.date.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
    Column(
        Modifier.fillMaxWidth().softShadow(HeaderShadow, HeaderShape).background(Slate, HeaderShape).slateGlows(HeaderShape)
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp).testTag("today_header"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.today_title, date), style = MaterialTheme.typography.titleLarge, color = Surface)
            PillSelector(
                options = Lang.entries, selected = ui.lang, onSelect = onLanguage, pillColor = Surface, cornerRadius = 50.dp,
                modifier = Modifier.clip(CircleShape).background(Color(0x1FFFFFFF)).padding(2.dp),
                arrangement = Arrangement.spacedBy(0.dp), tag = { if (it == Lang.EN) "lang_en" else "lang_ar" },
            ) { lang, selected ->
                Text(
                    stringResource(if (lang == Lang.EN) R.string.lang_en else R.string.lang_ar),
                    style = MaterialTheme.typography.labelMedium,
                    color = pillContentColor(selected, Slate, SlateMuted),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.today_next, slotName(ui.next.slot)),
                style = MaterialTheme.typography.bodyLarge, color = SlateMuted,
            )
            Text(
                countdown(Duration.between(ui.now, ui.next.at)),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 68.sp),
                color = Surface, modifier = Modifier.testTag("countdown"),
            )
            Text(
                "${ui.next.at.format(Clock24)} · ${ui.placeName}",
                style = MaterialTheme.typography.bodyMedium, color = SlateMuted,
            )
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x26FFFFFF))) {
                Box(Modifier.fillMaxWidth(ui.progress).fillMaxHeight().clip(CircleShape).background(Sand))
            }
        }
    }
}

@Composable
private fun WarningBanner(w: Warning, onOpen: () -> Unit) {
    val (title, text, action) = when (w) {
        Warning.ZONE_CHANGED -> Triple(R.string.warn_zone_title, R.string.warn_zone_text, R.string.warn_zone_action)
        Warning.LOCK_OFF -> Triple(R.string.lock_off_warning_title, R.string.lock_off_warning_text, R.string.perm_open_settings)
        Warning.NOTIFICATIONS_OFF -> Triple(R.string.warn_notif_title, R.string.warn_notif_text, R.string.perm_allow)
        Warning.PERMISSIONS_MISSING -> Triple(R.string.warn_perms_title, R.string.warn_perms_text, R.string.perm_open_settings)
    }
    Column(
        Modifier.fillMaxWidth().padding(Spacing.Screen).clip(RowShape).background(Sand).padding(16.dp).testTag("warning_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        SheetButton(stringResource(action), "banner_action_${w.name}", filled = true, onClick = onOpen)
    }
}

/** Colour of the rail beside an item: it follows the last prayer to have started, and goes dark at bedtime. */
private fun railColor(ui: TodayUi, start: ZonedDateTime): Color {
    if (start.toLocalDate() != ui.date || start.toLocalTime() >= ui.bedtime) return Night
    val last = ui.prayers.slots.lastOrNull { !it.start.isAfter(start) } ?: return SlateRail
    return when (last.slot) {
        PrayerSlot.FAJR -> SlateMuted
        PrayerSlot.DHUHR_ASR -> RailDawn
        PrayerSlot.MAGHRIB_ISHA -> Dusk
    }
}

@Composable
private fun RailRow(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(56.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(color))
        }
        Box(Modifier.weight(1f).padding(end = Spacing.Screen, top = 6.dp, bottom = 6.dp)) { content() }
    }
}

@Composable
private fun Timeline(vm: TodayViewModel, ui: TodayUi, onOpen: (Block) -> Unit) {
    // Everything that has started is above the "Now" marker; the Daily challenge sits right at it.
    val split = ui.items.indexOfFirst { it.start.isAfter(ui.now) }.let { if (it < 0) ui.items.size else it }
    Column(Modifier.fillMaxWidth().padding(top = Spacing.Section)) {
        // One keyed list, so an item that starts (and so passes the "Now" marker) keeps its place and is not rebuilt.
        ui.items.forEachIndexed { i, item ->
            if (i == split) {
                key("challenge") { RailRow(RailDawn) { ChallengeCard(vm, ui) } }
                key("now") { NowMarker(ui) }
            }
            key(item.motionKey()) { Item(vm, ui, item, onOpen, Modifier.appearIn(i).slideInPlace()) }
        }
        if (split >= ui.items.size) {
            key("challenge") { RailRow(RailDawn) { ChallengeCard(vm, ui) } }
            key("now") { NowMarker(ui) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(12.dp).clip(CircleShape).background(Night)) }
            Text(
                stringResource(R.string.today_day_ends, ui.bedtime.format(Clock24)),
                style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.testTag("day_ends"),
            )
        }
    }
}

@Composable
private fun NowMarker(ui: TodayUi) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("now_marker"), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(12.dp).clip(CircleShape).background(Slate)) }
        Text(
            stringResource(R.string.today_now, ui.now.format(Clock24)),
            style = MaterialTheme.typography.labelMedium, color = Slate,
        )
        Box(Modifier.weight(1f).padding(start = 8.dp).height(1.dp).background(Slate))
    }
}

@Composable
private fun TimelineItem.motionKey(): String = when (this) {
    is TimelineItem.Prayer -> "prayer_${slot.slot.name}"
    is TimelineItem.Planned -> "block_${block.id}"
}

@Composable
private fun Item(vm: TodayViewModel, ui: TodayUi, item: TimelineItem, onOpen: (Block) -> Unit, modifier: Modifier = Modifier) {
    when (item) {
        is TimelineItem.Prayer -> RailRow(railColor(ui, item.start), modifier) { PrayerRow(item, ui.prayed[item.slot.slot], available = !ui.now.isBefore(item.start)) { vm.onPrayerTap(item.slot.slot) } }
        is TimelineItem.Planned -> RailRow(railColor(ui, item.start), modifier) {
            BlockRow(item, item.block.id in ui.done, onOpen = { onOpen(item.block) }, onToggle = { vm.toggleDone(item.block) })
        }
    }
}

@Composable
private fun CheckCircle(checked: Boolean, fill: Color, tick: Color, ring: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(28.dp).clip(CircleShape).then(if (checked) Modifier.background(fill) else Modifier.border(2.dp, ring, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(FeatherCheck, null, tint = tick, modifier = Modifier.size(16.dp)) }
}

@Composable
private fun PrayerRow(item: TimelineItem.Prayer, onTime: Boolean?, available: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.tap(onTap, enabled = available, haptic = true).fillMaxWidth().softShadow(SlateShadow, RowShape).clip(RowShape).background(Slate)
            .padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV).testTag("prayer_${item.slot.slot.name}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(item.start.format(Clock24), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium, color = SlateMuted)
        Text(slotName(item.slot.slot), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Surface)
        // A prayer marked late shows in dusk rather than white.
        // Not yet started: the ring is dimmed and the row ignores taps.
        CheckCircle(
            onTime != null, if (onTime == false) Dusk else Surface, if (onTime == false) Surface else Slate,
            if (available) Surface else Color(0x66FFFFFF),
            Modifier.testTag("prayer_check_${item.slot.slot.name}"),
        )
    }
}

@Composable
private fun BlockRow(item: TimelineItem.Planned, done: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    val block = item.block
    val minutes = block.durationMinutes
    val subtitle = when {
        item.afterDayEnd -> stringResource(R.string.today_after_bedtime)
        minutes >= 60 -> stringResource(R.string.today_until, item.end.format(Clock24))
        else -> stringResource(R.string.today_minutes, minutes)
    }
    Row(
        Modifier.tap(onOpen).fillMaxWidth().alpha(if (item.afterDayEnd) 0.6f else 1f).floatingCard(RowShape, CardShadow)
            .padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV).testTag("block_${block.id}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(item.start.format(Clock24), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Icon(kindIcon(block.kind), null, tint = ActivityIcon, modifier = Modifier.size(18.dp).testTag("block_icon_${block.id}"))
        Column(Modifier.weight(1f)) {
            Text(
                blockName(block), style = MaterialTheme.typography.titleMedium,
                color = if (done) TextDisabled else TextPrimary,
                textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (done) TextDisabled else TextSecondary)
        }
        block.timeLimitMinutes?.let { limit ->
            Row(
                Modifier.clip(CircleShape).background(LimitChipBg).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(FeatherHourglass, null, tint = LimitChipFg, modifier = Modifier.size(13.dp))
                val running = LocalActiveLimit.current?.takeIf { it.blockId == block.id }
                Text(
                    if (running != null) pluralStringResource(R.plurals.today_limit_left, running.minutesLeft, running.minutesLeft)
                    else stringResource(R.string.today_minutes, limit),
                    modifier = if (running != null) Modifier.testTag("limit_left_${block.id}") else Modifier,
                    style = MaterialTheme.typography.labelMedium, color = LimitChipFg)
            }
        }
        CheckCircle(done, Slate, Surface, CheckRing, Modifier.tap(onToggle, haptic = true, focusShape = CircleShape).testTag("check_${block.id}"))
    }
}

@Composable
private fun ChallengeCard(vm: TodayViewModel, ui: TodayUi) {
    if (ui.challenge.done) {
        Row(
            Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow).padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV)
                .testTag("challenge_done"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(FeatherCheck, null, tint = Slate, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.challenge_done_row), style = MaterialTheme.typography.labelLarge, color = Slate)
        }
        return
    }
    Column(
        Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow)
            .padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV).testTag("challenge_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(FeatherStar, null, tint = Slate, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.challenge_title), style = MaterialTheme.typography.labelLarge, color = Slate)
        }
        Text(ui.challenge.text(ui.lang), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("challenge_text"))
        val remaining = ui.challengeRemaining
        if (remaining != null) Text(
            if (remaining.isZero) stringResource(R.string.challenge_time_up) else formatCountdown(remaining),
            style = MaterialTheme.typography.titleLarge, color = Slate, modifier = Modifier.testTag("challenge_countdown"),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (remaining != null) {
                Pill(stringResource(R.string.challenge_done), "challenge_finish", vm::finishChallenge)
            } else {
                Pill(stringResource(R.string.challenge_start), "challenge_start", vm::startChallenge)
            }
            if (ui.challenge.entry == null) Text(
                stringResource(R.string.challenge_another), style = MaterialTheme.typography.labelLarge, color = TextSecondary,
                modifier = Modifier.tap(vm::anotherIdea, focusShape = CircleShape).clip(CircleShape).padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("challenge_another"),
            )
        }
    }
}

@Composable
private fun Pill(label: String, tag: String, onClick: () -> Unit) {
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = Surface,
        modifier = Modifier.tap(onClick, haptic = true, focusShape = CircleShape).clip(CircleShape).background(Slate)
            .padding(horizontal = 16.dp, vertical = 8.dp).testTag(tag),
    )
}
