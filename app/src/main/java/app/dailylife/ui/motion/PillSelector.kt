package app.dailylife.ui.motion

import app.dailylife.ui.theme.Inset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider

/** How the sliding highlight looks: a filled shape behind the options, or an outline drawn over the selected one. */
enum class PillStyle { Fill, Ring }

/** How the options are laid out. */
enum class PillLayout { Row, Flow, Column }

/** Lets an option say which part of it the highlight should wrap (the whole option by default). */
class PillOptionScope internal constructor(private val group: PillGroupScope, private val key: Any) {
    fun Modifier.pillTarget(): Modifier = with(group) { pillOption(key, target = true) }
}

/** Marks the options of a [PillGroup] so the highlight knows where they are. */
class PillGroupScope internal constructor(private val bounds: PillBounds) {
    fun Modifier.pillOption(key: Any, target: Boolean = false): Modifier = onGloballyPositioned { bounds.report(key, it, inner = target) }
}

internal class PillBounds {
    private var container: LayoutCoordinates? = null
    private val outerCoords = HashMap<Any, LayoutCoordinates>()
    private val innerCoords = HashMap<Any, LayoutCoordinates>()
    val rects = mutableStateMapOf<Any, Rect>()

    fun container(c: LayoutCoordinates) { container = c; refresh() }

    fun report(key: Any, c: LayoutCoordinates, inner: Boolean) {
        (if (inner) innerCoords else outerCoords)[key] = c
        refresh()
    }

    private fun refresh() {
        val root = container?.takeIf { it.isAttached } ?: return
        (outerCoords.keys + innerCoords.keys).forEach { key ->
            val c = (innerCoords[key] ?: outerCoords[key])?.takeIf { it.isAttached } ?: return@forEach
            val r = root.localBoundingBoxOf(c, clipBounds = false)
            if (rects[key] != r) rects[key] = r
        }
    }
}

/**
 * The sliding highlight on its own: one shape behind (or, for [PillStyle.Ring], over) the options that slides to the
 * [selected] one (300 ms, ease-out). Each option marks itself with `Modifier.pillOption(key)` and keeps its own click.
 * It follows the layout direction, so it works in right-to-left too.
 */
@Composable
fun PillGroup(
    selected: Any?,
    pillColor: Color,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Fill,
    ringWidth: Dp = 2.dp,
    trackColor: Color? = null,
    content: @Composable PillGroupScope.() -> Unit,
) {
    val bounds = remember { PillBounds() }
    val motion = LocalMotion.current
    val target = selected?.let { bounds.rects[it] }
    val anim = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val last = remember { arrayOf<Any?>(null) }
    LaunchedEffect(target, selected, motion.reduced) {
        if (target == null) return@LaunchedEffect
        val moved = last[0] != null && last[0] != selected
        last[0] = selected
        if (moved && !motion.reduced) anim.animateTo(target, tween(Motion.PILL, easing = Motion.EaseOut)) else anim.snapTo(target)
    }
    val visible = target != null

    val draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
        // The resting colour of every option sits under the pill, so a chip never shows a gap while the pill is on its way.
        if (trackColor != null) bounds.rects.values.forEach { r ->
            drawRoundRect(trackColor, r.topLeft, r.size, CornerRadius(minOf(cornerRadius.toPx(), r.width / 2f, r.height / 2f)))
        }
        if (visible) {
            val r = anim.value
            val radius = minOf(cornerRadius.toPx(), r.width / 2f, r.height / 2f)
            if (style == PillStyle.Fill) {
                drawRoundRect(pillColor, r.topLeft, r.size, CornerRadius(radius))
            } else {
                val w = ringWidth.toPx()
                drawRoundRect(
                    pillColor, Offset(r.left + w / 2, r.top + w / 2), Size(r.width - w, r.height - w),
                    CornerRadius((radius - w / 2).coerceAtLeast(0f)), style = Stroke(w),
                )
            }
        }
    }
    val host = if (style == PillStyle.Fill) {
        modifier.onGloballyPositioned { bounds.container(it) }.drawBehind(draw)
    } else {
        modifier.onGloballyPositioned { bounds.container(it) }.drawWithContent { drawContent(); draw() }
    }
    val scope = remember(bounds) { PillGroupScope(bounds) }
    Box(host, propagateMinConstraints = true) { scope.content() }
}

/**
 * One reusable selector: [PillGroup] plus the options. Each option is a button with a selected state, scales on press
 * and gives a light haptic tick when chosen. [option] draws one option's content on a transparent background.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T : Any> PillSelector(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    pillColor: Color,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Fill,
    ringWidth: Dp = 2.dp,
    trackColor: Color? = null,
    layout: PillLayout = PillLayout.Row,
    arrangement: Arrangement.HorizontalOrVertical = Arrangement.spacedBy(8.dp),
    role: Role = Role.RadioButton,
    tag: (T) -> String,
    option: @Composable PillOptionScope.(item: T, selected: Boolean) -> Unit,
) {
    PillGroup(selected, pillColor, cornerRadius, modifier, style, ringWidth, trackColor) {
        val group = this
        val content: @Composable () -> Unit = {
            options.forEach { item ->
                val isSelected = item == selected
                val scope = remember(item, group) { PillOptionScope(group, item) }
                Box(
                    (if (layout == PillLayout.Column) Modifier.fillMaxWidth() else Modifier)
                        .tap({ onSelect(item) }, haptic = true, role = role)
                        .semantics { this.role = role; this.selected = isSelected }
                        .then(with(group) { Modifier.pillOption(item) })
                        .testTag(tag(item)),
                ) { scope.option(item, isSelected) }
            }
        }
        when (layout) {
            PillLayout.Row -> Row(horizontalArrangement = arrangement) { content() }
            PillLayout.Flow -> FlowRow(horizontalArrangement = arrangement, verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            PillLayout.Column -> Column(verticalArrangement = arrangement) { content() }
        }
    }
}

/** A label colour that follows the pill: it cross-fades over the same 300 ms rather than flipping at once. */
@Composable
fun pillContentColor(selected: Boolean, onPill: Color, off: Color): Color {
    val motion = LocalMotion.current
    return animateColorAsState(
        if (selected) onPill else off, tween(motion.pill, easing = Motion.EaseOut), label = "pillContent",
    ).value
}

/**
 * A Material filter chip that takes part in a [PillGroup]: its own container stays clear and the group's pill slides
 * under it. It still gets the press scale, the keyboard-only focus ring and the haptic tick when chosen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PillGroupScope.PillChip(
    key: Any,
    selected: Boolean,
    onSelect: () -> Unit,
    label: String,
    tag: String,
    selectedLabel: Color,
    unselectedLabel: Color,
) {
    val source = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    // Drawn like every other choice in the app: a round pill, orange when chosen.
    Box(Modifier.minimumInteractiveComponentSize()) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            FilterChip(
                selected = selected,
                onClick = { haptic.tick(); onSelect() },
                label = { Text(label, color = pillContentColor(selected, selectedLabel, unselectedLabel)) },
                colors = FilterChipDefaults.filterChipColors(containerColor = Inset, selectedContainerColor = Color.Transparent),
                shape = CircleShape,
                border = null,
                interactionSource = source,
                modifier = Modifier.heightIn(min = 44.dp).pressFeel(source).keyboardFocusRing(source).pillOption(key).testTag(tag),
            )
        }
    }
}
