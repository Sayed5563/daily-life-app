package app.dailylife.ui.components

import app.dailylife.ui.motion.Motion
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import app.dailylife.ui.nav.FeatherChevronDown
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.collapse
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.PillGroup
import app.dailylife.ui.motion.pillContentColor
import app.dailylife.ui.motion.rememberHaptic
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherMinus
import app.dailylife.ui.nav.FeatherPlus
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Inset
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.screenTitle
import app.dailylife.ui.theme.thin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** The frame of a page in the bottom bar: a big title with a line under it, round buttons at its end, and a scrolling body. */
@Composable
fun TabPage(
    title: String, tag: String, sub: String? = null, subTag: String = "${tag}_sub", bottom: Dp = Spacing.Section,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = Spacing.Screen, end = Spacing.Screen, top = 20.dp, bottom = bottom).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.screenTitle, color = Ink, modifier = Modifier.semantics { heading() })
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag(subTag))
            }
            actions()
        }
        content()
    }
}

/** A round button with only an icon; [label] says what it does. */
@Composable
fun RoundButton(icon: ImageVector, label: String, tag: String, modifier: Modifier = Modifier, fill: Color = Surface, tint: Color = Ink, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        modifier.tap(onClick, role = Role.Button, focusShape = CircleShape).size(size).clip(CircleShape).background(fill)
            .semantics { contentDescription = label }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.46f)) }
}

/** Two or three pages side by side under one title. */
@Composable
fun <T : Any> Segments(all: List<T>, chosen: T, tag: String, label: @Composable (T) -> String, onChoose: (T) -> Unit) {
    PillGroup(chosen, Accent, 16.dp, Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface).padding(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            all.forEach { item ->
                val on = item == chosen
                Box(
                    Modifier.weight(1f).tap({ onChoose(item) }, haptic = true, role = Role.Tab, focusShape = RoundedCornerShape(16.dp))
                        .semantics { selected = on }.then(Modifier.pillOption(item)).heightIn(min = 44.dp).testTag("${tag}_$item"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(item), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        color = pillContentColor(on, OnAccent, InkSecondary), modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/** One choice of several, as chips that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(all: List<T>, chosen: T, tag: String, label: @Composable (T) -> String, onChoose: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { item -> ChoiceChip(label(item), item == chosen, "${tag}_$item") { onChoose(item) } }
    }
}

@Composable
fun ChoiceChip(text: String, on: Boolean, tag: String, role: Role = Role.RadioButton, onClick: () -> Unit) {
    Box(
        Modifier.tap(onClick, haptic = true, role = role, focusShape = CircleShape).clip(CircleShape).background(if (on) Accent else Inset)
            .semantics { selected = on }.heightIn(min = 44.dp).testTag(tag).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) OnAccent else Ink) }
}

/** Less, the value, more. */
@Composable
fun PlusMinus(value: String, tag: String, canLess: Boolean, canMore: Boolean, less: String = "−", more: String = "+", onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StepButton(FeatherMinus, less, "${tag}_less", canLess) { onStep(-1) }
        Text(value, style = MaterialTheme.typography.titleLarge, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).testTag("${tag}_value"))
        StepButton(FeatherPlus, more, "${tag}_more", canMore) { onStep(1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.alpha(if (enabled) 1f else 0.4f).tap(onClick, enabled = enabled, haptic = true, role = Role.Button, focusShape = CircleShape).size(48.dp).clip(CircleShape)
            .background(Inset).semantics { contentDescription = label }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Ink, modifier = Modifier.size(20.dp)) }
}

/** A row that opens a page, inside an [AppCard]: icon, name, what is set now. */
@Composable
fun OpenRow(icon: ImageVector, area: Area, title: String, value: String, tag: String, last: Boolean = false, sub: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.tap(onClick, role = Role.Button).fillMaxWidth().testTag(tag)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconCircle(icon, area, size = 38.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            }
            if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Icon(FeatherChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(1.dp).background(Canvas))
    }
}

/** Like [OpenRow], but what it opens is right under it. */
@Composable
fun FoldRow(icon: ImageVector, area: Area, title: String, sub: String?, open: Boolean, tag: String, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, if (LocalMotion.current.reduced) snap() else tween(Motion.QUICK), label = "fold")
    Row(
        Modifier.tap(onClick, role = Role.Button).fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { if (open) collapse { onClick(); true } else expand { onClick(); true } }.testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconCircle(icon, area, size = 38.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("${tag}_sub"))
        }
        Icon(FeatherChevronDown, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn })
    }
}

/** A switch with its name and a line under it. */
@Composable
fun SwitchRow(title: String, sub: String?, on: Boolean, tag: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        AppSwitch(on, onChange, Modifier.semantics { contentDescription = title }.testTag(tag), enabled = enabled)
    }
}

/** A titled card, for a page of settings: [icon], the title, and what belongs to it. */
@Composable
fun Group(title: String, sub: String? = null, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    AppCard(Modifier.fillMaxWidth(), RowShapeA) {
        Column(
            Modifier.fillMaxWidth().then(if (motion.reduced) Modifier else Modifier.animateContentSize(tween(motion.screen))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            }
            content()
        }
    }
}

/** What a page says while it has nothing to show, and the one thing to do about it. */
@Composable
fun EmptyCard(icon: ImageVector, title: String, text: String, tag: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    AppCard(modifier.fillMaxWidth().testTag(tag)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconCircle(icon, Area.PRAYER, 64.dp)
            Text(title, style = MaterialTheme.typography.cardTitle, color = Ink, textAlign = TextAlign.Center)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = InkSecondary, textAlign = TextAlign.Center)
            action()
        }
    }
}

/**
 * Two scrolling columns of large numbers: hours and minutes, or whatever [first] and [second] count. The middle row is
 * chosen. Numbers run from left to right in every language.
 */
@Composable
fun Wheel(
    first: IntRange, second: IntRange, a: Int, b: Int, tag: String, modifier: Modifier = Modifier,
    firstLabel: String = "", secondLabel: String = "", between: String = ":", onChange: (Int, Int) -> Unit,
) {
    val now by rememberUpdatedState(a to b)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier.fillMaxWidth().testTag(tag), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            WheelColumn(first, a, "${tag}_1", firstLabel) { onChange(it, now.second) }
            Text(between, style = MaterialTheme.typography.thin(44), color = InkSecondary, modifier = Modifier.padding(horizontal = 6.dp))
            WheelColumn(second, b, "${tag}_2", secondLabel) { onChange(now.first, it) }
        }
    }
}

private val WheelRow = 64.dp

@Composable
private fun WheelColumn(range: IntRange, value: Int, tag: String, label: String, onChange: (Int) -> Unit) {
    val n = range.count()
    // The list goes round and round, so 59 is next to 00.
    val start = remember { (ROUNDS / 2) * n + (value - range.first) }
    val list = rememberLazyListState(start)
    val fling = rememberSnapFlingBehavior(list)
    val haptic = rememberHaptic()
    val change by rememberUpdatedState(onChange)
    val middle by remember {
        derivedStateOf {
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return@derivedStateOf start
            list.firstVisibleItemIndex + if (list.firstVisibleItemScrollOffset > row / 2) 1 else 0
        }
    }
    fun at(i: Int) = range.first + i % n
    val given by rememberUpdatedState(value)
    LaunchedEffect(list) { snapshotFlow { middle }.distinctUntilChanged().drop(1).collect { if (at(it) != given) { haptic.tick(); change(at(it)) } } }
    // Set from outside, by typing it.
    LaunchedEffect(value) { if (!list.isScrollInProgress && at(middle) != value) list.scrollToItem((ROUNDS / 2) * n + (value - range.first)) }
    LazyColumn(
        Modifier.width(104.dp).height(WheelRow * 3).testTag(tag).semantics { contentDescription = label; stateDescription = "%02d".format(java.util.Locale.ROOT, value) },
        state = list, flingBehavior = fling, contentPadding = PaddingValues(vertical = WheelRow), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(ROUNDS * n, key = { it }) { i ->
            Box(Modifier.fillMaxWidth().height(WheelRow), contentAlignment = Alignment.Center) {
                val on = i == middle
                Text(
                    "%02d".format(java.util.Locale.ROOT, at(i)), style = MaterialTheme.typography.thin(52, if (on) 300 else 200), color = if (on) Ink else InkMuted, maxLines = 1,
                    modifier = Modifier.graphicsLayer { val s = if (on) 1f else 0.72f; scaleX = s; scaleY = s; alpha = if (on) 1f else 0.55f },
                )
            }
        }
    }
}

private const val ROUNDS = 200

/** A small word with an icon in front, for what an alarm or a run has. */
@Composable
fun Mark(icon: ImageVector, text: String, color: Color = InkSecondary, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1)
    }
}

/** Something that must not be missed, with what to do about it. */
@Composable
fun Notice(icon: ImageVector, text: String, tag: String, modifier: Modifier = Modifier, area: Area = Area.AMBER) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(area.tint).padding(horizontal = 12.dp, vertical = 10.dp).testTag(tag).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = area.strong, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = area.strong, modifier = Modifier.weight(1f))
    }
}
