package app.dailylife.today

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import app.dailylife.R
import app.dailylife.core.settings.Lang
import app.dailylife.ui.components.ProgressRing
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.RollingText
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Corners
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.dailyLifeTypography
import app.dailylife.ui.theme.heroNumber
import app.dailylife.ui.theme.heroShadow
import java.time.Duration
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal fun countdown(d: Duration): String {
    val total = d.seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
}

/** The only part of Today that changes every second: it alone reads the ticking state. */
@Composable
private fun Clock(vm: TodayViewModel, first: TodayUi, modifier: Modifier) {
    val state by vm.state.collectAsState()
    val ui = (state as? TodayState.Ready)?.ui ?: first
    RollingText(countdown(Duration.between(ui.now, ui.next.at)), MaterialTheme.typography.heroNumber, OnHero, modifier)
}

/**
 * How far the prayer card has shrunk, worked out from the scroll position alone, so it follows the finger exactly.
 * Read only while placing and drawing: scrolling never re-composes or re-measures the screen.
 */
@Stable
internal class PrayerHeaderState(private val scroll: ScrollState) {
    /** Where the card starts inside the scrolling column, and how much height it can lose. */
    var top by mutableIntStateOf(Int.MAX_VALUE)
    var range by mutableIntStateOf(1)

    val pinned: Int get() = (scroll.value - top).coerceAtLeast(0)
    val collapse: Float get() = (pinned.toFloat() / range).coerceIn(0f, 1f)

    /** Where a scroll that stopped half way should settle, or null when it is already open or closed. */
    fun settleTarget(): Int? {
        // A scroll may stop a pixel short of where it was sent: that counts as there.
        if (pinned <= 1 || pinned >= range - 1) return null
        val closed = top + range
        return if (pinned > range / 2 && closed <= scroll.maxValue) closed else top
    }
}

@Composable
internal fun rememberPrayerHeader(scroll: ScrollState): PrayerHeaderState {
    val state = remember(scroll) { PrayerHeaderState(scroll) }
    val motion = LocalMotion.current
    LaunchedEffect(scroll) {
        var target: Int? = null
        snapshotFlow { scroll.isScrollInProgress }.collect { moving ->
            if (moving) return@collect
            val to = state.settleTarget()
            // Never sent twice to the same place in a row, so a spot that cannot be reached is not chased for ever.
            if (to != null && to != target) {
                target = to
                // In a job of its own: a finger on the screen cancels the settling, not this watcher.
                launch { scroll.animateScrollTo(to, motion.tween(Motion.SCREEN)) }
            } else {
                target = null
            }
        }
    }
    return state
}

/** The card's outline part way: full card at 0; at 1 a slim bar as wide as the screen with a square top edge. */
private class HeaderShape(private val height: Float, private val inset: Float, private val topRadius: Float, private val bottomRadius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(
        RoundRect(
            -inset, 0f, size.width + inset, height,
            CornerRadius(topRadius), CornerRadius(topRadius), CornerRadius(bottomRadius), CornerRadius(bottomRadius),
        ),
    )
}

/** The card's text is as tall as the taller of the two languages, so switching never moves what is below. */
@Composable
private fun textHeight(gap: Dp): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(density, measurer) {
        with(density) {
            Lang.entries.maxOf { lang ->
                val t = dailyLifeTypography(lang)
                listOf(t.labelLarge, t.heroNumber, t.bodyMedium).sumOf { measurer.measure("0", it, maxLines = 1).size.height }
            }.toDp() + gap * 2
        }
    }
}

/**
 * The next prayer and its live countdown. Scrolled to the top it pins there and shrinks into a slim bar: the clock scales
 * down and moves next to the prayer's name while the label, the time line and the ring fade away.
 */
@Composable
internal fun NextPrayerHero(vm: TodayViewModel, ui: TodayUi, header: PrayerHeaderState, modifier: Modifier = Modifier) {
    val gap = 4.dp
    val minText = textHeight(gap)
    val shadow = heroShadow(Area.PRAYER)
    val small = MaterialTheme.typography.cardTitle
    val scaleClosed = small.fontSize.value / MaterialTheme.typography.heroNumber.fontSize.value
    val bar = remember { floatArrayOf(0f) }

    fun Density.shapeAt(size: Size): HeaderShape {
        val p = header.collapse
        return HeaderShape(
            lerp(size.height, bar[0], p), Spacing.Screen.toPx() * p, Corners.HeroA.toPx() * (1f - p), lerp(Corners.HeroA.toPx(), Corners.RowA.toPx(), p),
        )
    }

    Layout(
        modifier = Modifier.zIndex(1f).then(modifier).fillMaxWidth()
            .onPlaced { header.top = it.positionInParent().y.roundToInt() }
            .graphicsLayer {
                translationY = header.pinned.toFloat()
                shape = shapeAt(size)
                shadowElevation = 1.dp.toPx()
                ambientShadowColor = shadow.ambient
                spotShadowColor = shadow.ambient
            }
            .graphicsLayer {
                shape = shapeAt(size)
                clip = true
                shadowElevation = shadow.elevation.toPx()
                ambientShadowColor = shadow.ambient
                spotShadowColor = shadow.spot
            }
            .drawBehind {
                val side = Spacing.Screen.toPx()
                drawRect(Area.PRAYER.strong, Offset(-side, 0f), Size(size.width + side * 2, size.height))
            }
            .testTag("today_hero"),
        content = {
            Text(stringResource(R.string.today_next, slotName(ui.next.slot)), style = MaterialTheme.typography.labelLarge, color = PrayerPale)
            Clock(vm, ui, Modifier.testTag("countdown"))
            Text(
                stringResource(R.string.today_next_at, ui.next.at.format(Clock24), ui.placeName),
                style = MaterialTheme.typography.bodyMedium, color = PrayerPale,
            )
            ProgressRing(ui.progress, Area.PRAYER, 88.dp, 9.dp, track = OnHero.copy(alpha = 0.25f), arc = OnHero) {
                Icon(FeatherMoon, null, tint = OnHero, modifier = Modifier.size(28.dp))
            }
            // The slim bar's name; the full label above already says it to TalkBack.
            Text(
                "${slotName(ui.next.slot)} ·", style = small, color = OnHero, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { },
            )
        },
    ) { parts, constraints ->
        val width = constraints.maxWidth
        val pad = 20.dp.roundToPx()
        val between = 16.dp.roundToPx()
        val g = gap.roundToPx()
        val ring = parts[3].measure(Constraints())
        val textWidth = (width - pad * 2 - between - ring.width).coerceAtLeast(0)
        val label = parts[0].measure(Constraints(maxWidth = textWidth))
        val clock = parts[1].measure(Constraints(maxWidth = textWidth))
        val sub = parts[2].measure(Constraints(maxWidth = textWidth))
        val nameGap = 6.dp.roundToPx()
        val name = parts[4].measure(Constraints(maxWidth = (width - nameGap - clock.width * scaleClosed).roundToInt().coerceAtLeast(0)))

        val text = label.height + clock.height + sub.height + g * 2
        val inner = maxOf(text, minText.roundToPx(), ring.height)
        val height = inner + pad * 2
        val barHeight = maxOf(56.dp.roundToPx(), name.height + 24.dp.roundToPx())
        bar[0] = barHeight.toFloat()
        header.range = (height - barHeight).coerceAtLeast(1)

        layout(width, height) {
            val p = header.collapse
            val x = lerp(pad.toFloat(), 0f, p).roundToInt()
            val top = pad + (inner - text) / 2
            val lift = (pad * p).roundToInt()
            // The old lines are gone before the name arrives, so nothing overlaps on the way.
            val leaving = (1f - p * 2.5f).coerceIn(0f, 1f)
            val arriving = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
            val start = if (layoutDirection == LayoutDirection.Rtl) 1f else 0f

            label.placeRelativeWithLayer(x, top - lift) { alpha = leaving }
            sub.placeRelativeWithLayer(x, top + label.height + clock.height + g * 2 - lift * 2) { alpha = leaving }
            ring.placeRelativeWithLayer(width - pad - ring.width, pad + (inner - ring.height) / 2 - lift) { alpha = leaving }
            name.placeRelativeWithLayer(x, (barHeight - name.height) / 2) { alpha = arriving }

            val s = lerp(1f, scaleClosed, p)
            val openY = (top + label.height + g).toFloat()
            val closedY = (barHeight - clock.height * scaleClosed) / 2f
            clock.placeRelativeWithLayer(x + ((name.width + nameGap) * p).roundToInt(), lerp(openY, closedY, p).roundToInt()) {
                transformOrigin = TransformOrigin(start, 0f)
                scaleX = s
                scaleY = s
            }
        }
    }
}
