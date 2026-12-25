package app.dailylife.today

import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.LocalMessages
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.TimelineItem
import app.dailylife.ui.EmptyState
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.ui.nav.FeatherHourglass
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.PrayerLight
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.CardShadowA
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.area
import app.dailylife.ui.theme.icon
import app.dailylife.ui.theme.screenTitle
import app.dailylife.ui.theme.softShadow

/** The whole day as a vertical timeline (the old Today), with the Now line, the day end and Add block. */
@Composable
fun FullDayScreen(
    vm: TodayViewModel,
    onBack: () -> Unit,
    onStartLimit: (Block) -> Unit = {},
    onStopLimit: () -> Unit = {},
    activeLimit: TimeLimitSession? = null,
) {
    TodayTicker(vm)
    val state by vm.state.collectAsState()
    val ui = (state as? TodayState.Ready)?.ui
    if (ui == null) {
        Box(Modifier.fillMaxSize().room().testTag("full_day")) { ScreenSkeleton(blocks = listOf(72.dp, 72.dp, 72.dp, 72.dp)) }
        return
    }
    CompositionLocalProvider(LocalActiveLimit provides activeLimitUi(activeLimit, ui)) {
        Content(vm, ui, onBack, onStartLimit, onStopLimit)
    }
}

@Composable
private fun Content(vm: TodayViewModel, ui: TodayUi, onBack: () -> Unit, onStartLimit: (Block) -> Unit, onStopLimit: () -> Unit) {
    var selected by remember { mutableStateOf<Block?>(null) }
    var editing by remember { mutableStateOf<Block?>(null) }
    var adding by remember { mutableStateOf(false) }
    val messages = LocalMessages.current
    val deletedText = stringResource(R.string.msg_deleted)
    val undoText = stringResource(R.string.msg_undo)

    Column(Modifier.fillMaxSize().room().verticalScroll(rememberScrollState()).testTag("full_day")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).tap(onBack, focusShape = CircleShape).softShadow(CardShadowA, CircleShape).clip(CircleShape)
                    .background(Surface).testTag("full_day_back"),
                contentAlignment = Alignment.Center,
            ) { Icon(FeatherChevronLeft, stringResource(R.string.setup_back), tint = Ink, modifier = Modifier.size(20.dp)) }
            Text(stringResource(R.string.full_day_link), style = MaterialTheme.typography.screenTitle, color = Ink)
        }
        Timeline(vm, ui, onOpen = { selected = it })
        val noBlocks = ui.items.none { it is TimelineItem.Planned }
        if (noBlocks) EmptyState(
            FeatherClock, stringResource(R.string.empty_today_title), stringResource(R.string.empty_today_hint),
            stringResource(R.string.today_add_block), "today_empty", actionTag = "add_block",
        ) { adding = true } else PrimaryPill(
            stringResource(R.string.today_add_block), { adding = true },
            Modifier.padding(start = Spacing.Screen + RailWidth, top = 8.dp, bottom = Spacing.Section).testTag("add_block"),
            icon = FeatherPlus,
        )
    }

    PrayerAskDialog(vm)

    selected?.let { block ->
        BlockSheet(
            block = block,
            name = blockName(block),
            isDone = block.id in ui.done,
            onStartLimit = onStartLimit,
            onStopLimit = onStopLimit,
            onToggleDone = { vm.toggleDone(block) },
            onEdit = { editing = block; selected = null },
            onRemove = {
                vm.removeToday(block)
                messages.show(deletedText, undoText, mergeKey = "delete") { vm.restoreToday(block, ui.blocks.indexOfFirst { it.id == block.id }) }
            },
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
}

private val RailWidth = 32.dp

@Composable
private fun RailRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = Spacing.Screen)) {
        Box(Modifier.width(RailWidth).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(InkMuted.copy(alpha = 0.3f)))
        }
        Box(Modifier.weight(1f).padding(end = Spacing.Screen, top = 6.dp, bottom = 6.dp)) { content() }
    }
}

@Composable
private fun Timeline(vm: TodayViewModel, ui: TodayUi, onOpen: (Block) -> Unit) {
    // Everything that has started is above the "Now" marker.
    val split = ui.items.indexOfFirst { it.start.isAfter(ui.now) }.let { if (it < 0) ui.items.size else it }
    Column(Modifier.fillMaxWidth()) {
        // One keyed list, so an item that starts (and so passes the "Now" marker) keeps its place and is not rebuilt.
        ui.items.forEachIndexed { i, item ->
            if (i == split) key("now") { NowMarker(ui) }
            key(item.motionKey()) { Item(vm, ui, item, onOpen, Modifier.appearIn(i).slideInPlace()) }
        }
        if (split >= ui.items.size) key("now") { NowMarker(ui) }
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.Screen, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(RailWidth), contentAlignment = Alignment.Center) { Box(Modifier.size(12.dp).clip(CircleShape).background(Ink)) }
            Text(
                stringResource(R.string.today_day_ends, ui.bedtime.format(Clock24)),
                style = MaterialTheme.typography.labelLarge, color = InkSecondary, modifier = Modifier.testTag("day_ends"),
            )
        }
    }
}

@Composable
private fun NowMarker(ui: TodayUi) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.Screen, end = Spacing.Screen, top = 4.dp, bottom = 4.dp).testTag("now_marker"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(RailWidth), contentAlignment = Alignment.Center) { Box(Modifier.size(12.dp).clip(CircleShape).background(Area.PRAYER.strong)) }
        Text(stringResource(R.string.today_now, ui.now.format(Clock24)), style = MaterialTheme.typography.labelMedium, color = Area.PRAYER.strong)
        Box(Modifier.weight(1f).padding(start = 8.dp).height(1.dp).background(Area.PRAYER.strong))
    }
}

internal fun TimelineItem.motionKey(): String = when (this) {
    is TimelineItem.Prayer -> "prayer_${slot.slot.name}"
    is TimelineItem.Planned -> "block_${block.id}"
}

@Composable
private fun Item(vm: TodayViewModel, ui: TodayUi, item: TimelineItem, onOpen: (Block) -> Unit, modifier: Modifier = Modifier) {
    when (item) {
        is TimelineItem.Prayer -> RailRow(modifier) {
            PrayerRow(item, ui.prayed[item.slot.slot], available = !ui.now.isBefore(item.start)) { vm.onPrayerTap(item.slot.slot) }
        }
        is TimelineItem.Planned -> RailRow(modifier) {
            BlockRow(item, item.block.id in ui.done, onOpen = { onOpen(item.block) }, onToggle = { vm.toggleDone(item.block) })
        }
    }
}

@Composable
private fun PrayerRow(item: TimelineItem.Prayer, onTime: Boolean?, available: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.tap(onTap, enabled = available, haptic = true).fillMaxWidth()
            .softShadow(CardShadowA, RowShapeA).clip(RowShapeA).background(Area.PRAYER.fill)
            .padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV).testTag("prayer_${item.slot.slot.name}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(item.start.format(Clock24), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium, color = PrayerPale)
        Icon(FeatherMoon, null, tint = OnHero, modifier = Modifier.size(20.dp))
        Text(slotName(item.slot.slot), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = OnHero)
        // A prayer marked late shows in the lighter indigo. Not yet started: the ring is dimmed and the row ignores taps.
        CheckCircle(
            onTime != null, if (onTime == false) PrayerLight else OnHero, if (onTime == false) OnHero else Area.PRAYER.fill,
            if (available) OnHero else OnHero.copy(alpha = 0.4f),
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
    AppCard(
        Modifier.tap(onOpen).fillMaxWidth().alpha(if (item.afterDayEnd) 0.6f else 1f).testTag("block_${block.id}"),
        RowShapeA,
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(item.start.format(Clock24), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium, color = InkSecondary)
            IconCircle(block.kind.icon(), block.kind.area(), 36.dp, Modifier.testTag("block_icon_${block.id}"))
            Column(Modifier.weight(1f)) {
                Text(
                    blockName(block), style = MaterialTheme.typography.titleMedium,
                    color = if (done) InkMuted else Ink,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (done) InkMuted else InkSecondary)
            }
            block.timeLimitMinutes?.let { limit ->
                Row(
                    Modifier.clip(CircleShape).background(Area.GAMING.tint).padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(FeatherHourglass, null, tint = Area.GAMING.strong, modifier = Modifier.size(13.dp))
                    val running = LocalActiveLimit.current?.takeIf { it.blockId == block.id }
                    Text(
                        if (running != null) pluralStringResource(R.plurals.today_limit_left, running.minutesLeft, running.minutesLeft)
                        else stringResource(R.string.today_minutes, limit),
                        modifier = if (running != null) Modifier.testTag("limit_left_${block.id}") else Modifier,
                        style = MaterialTheme.typography.labelMedium, color = Area.GAMING.strong,
                    )
                }
            }
            CheckCircle(done, Accent, OnAccent, InkMuted, Modifier.tap(onToggle, haptic = true, focusShape = CircleShape).testTag("check_${block.id}"))
        }
    }
}
