package app.dailylife.ui.motion

import android.os.Build
import app.dailylife.ui.theme.Canvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Area
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The one set of motion numbers for the whole app. Nothing is slower than 400 ms; nothing eases in or runs linear. */
object Motion {
    /** Quick start, soft stop. */
    val EaseOut = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    const val QUICK = 150
    const val SCREEN = 250
    const val PILL = 250
    const val THEME = 350

    /** A card becoming the page it opens. */
    const val GROW = 320

    /** Changing tab: the old one leaves first, then the new one arrives. */
    const val TAB_OUT = 90
    const val TAB_IN = 210

    /** A press shrinks to this over [PRESS_DOWN]; release springs back. */
    const val PRESSED_SCALE = 0.96f
    const val PRESS_DOWN = 120
    const val COUNT = 400
    const val STAGGER = 30
    const val MAX_STAGGERED = 8

    /** How far a screen or card slides up as it fades in. */
    val RISE = 8.dp

    /** How long a message such as "Deleted · Undo" stays. */
    const val MESSAGE_MS = 5_000L
}

/**
 * What the phone and the frame rate say about motion. [reduced] is the phone's "Remove animations": every duration
 * becomes 0, springs snap and staggers are off. [lite] is a slow phone: the extra effects (staggers) are off.
 */
@Stable
class MotionPrefs(reduced: Boolean = false, lite: Boolean = false) {
    var reduced by mutableStateOf(reduced)
    private var liteOverride by mutableStateOf(lite)

    /** True on a slow phone, or when the frame watcher found the app running below about 30 fps. */
    val lite: Boolean get() = liteOverride || LiteMode.on

    fun ms(base: Int): Int = if (reduced) 0 else base
    val quick get() = ms(Motion.QUICK)
    val screen get() = ms(Motion.SCREEN)
    val pill get() = ms(Motion.PILL)
    val theme get() = ms(Motion.THEME)
    val pressDown get() = ms(Motion.PRESS_DOWN)
    val count get() = ms(Motion.COUNT)

    /** Staggers are an extra effect: off in reduce-motion and on slow phones. */
    val staggers get() = !reduced && !lite

    fun <T> tween(base: Int): FiniteAnimationSpec<T> = tween(ms(base), easing = Motion.EaseOut)

    companion object {
        /** The phone's animator duration scale is 0 when the person turned animations off. */
        fun isReduced(context: Context): Boolean =
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

        fun read(context: Context) = MotionPrefs(reduced = isReduced(context))
    }
}

/** Set by the frame watcher; forgotten when the app next starts. */
object LiteMode {
    var on by mutableStateOf(false)
}

val LocalMotion = compositionLocalOf { MotionPrefs() }

/** Reads the reduce-motion setting once at start and again every time the app comes back to the front. */
@Composable
fun rememberMotionPrefs(): MotionPrefs {
    val context = LocalContext.current
    val prefs = remember { MotionPrefs.read(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) prefs.reduced = MotionPrefs.isReduced(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return prefs
}

// ── Haptics ────────────────────────────────────────────────────────────────────────────────

/** A light tick. Tests swap in a fake through [LocalHaptic]. */
fun interface Haptic {
    fun tick()

    /** Something is finished: fuller than a tick, on phones that have it. */
    fun done() = tick()
}

val LocalHaptic = compositionLocalOf<Haptic?> { null }

/** The tick for important taps only (never on a screen load). It needs no permission. */
@Composable
fun rememberHaptic(): Haptic {
    val provided = LocalHaptic.current
    val view = LocalView.current
    return provided ?: remember(view) {
        object : Haptic {
            override fun tick() { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            override fun done() { if (Build.VERSION.SDK_INT < 30 || !view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)) tick() }
        }
    }
}

// ── Tap feel ───────────────────────────────────────────────────────────────────────────────

/**
 * Shrinks to 96 % while pressed (120 ms), then springs back with a small bounce. Only scale, through graphicsLayer.
 * Must come FIRST in a chain, so the background and shape scale with the content.
 */
fun Modifier.pressFeel(source: MutableInteractionSource, enabled: Boolean = true): Modifier = composed {
    val motion = LocalMotion.current
    val pressed by source.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed && enabled, motion.reduced) {
        val down = pressed && enabled
        when {
            motion.reduced -> scale.snapTo(if (down) Motion.PRESSED_SCALE else 1f)
            down -> scale.animateTo(Motion.PRESSED_SCALE, tween(Motion.PRESS_DOWN, easing = Motion.EaseOut))
            else -> scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 900f))
        }
    }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** A ring that shows only when focus comes from a keyboard or D-pad; a touch never draws it. */
fun Modifier.keyboardFocusRing(source: MutableInteractionSource, shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    val focused by source.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    drawWithContent {
        drawContent()
        if (focused && keyboard) {
            val corner = if (shape == CircleShape) size.minDimension / 2f else 12.dp.toPx()
            drawRoundRect(
                color = Area.PRAYER.strong, style = Stroke(2.dp.toPx()), cornerRadius = CornerRadius(corner),
                topLeft = androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
            )
        }
    }
}

/**
 * A tap target with the app's feel: no ripple, scale on press, a keyboard-only focus ring, and (when [haptic]) a tick.
 * Put it FIRST in the chain: `Modifier.tap(onClick).clip(...).background(...)`.
 */
fun Modifier.tap(
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Boolean = false,
    /** This tap finishes something: with [haptic], the fuller one. */
    finishes: Boolean = false,
    role: Role? = null,
    onClickLabel: String? = null,
    focusShape: Shape = RoundedCornerShape(12.dp),
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val tick = if (haptic) rememberHaptic() else null
    pressFeel(source, enabled)
        .keyboardFocusRing(source, focusShape)
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClickLabel = onClickLabel, role = role) {
            if (finishes) tick?.done() else tick?.tick()
            onClick()
        }
}

// ── Appearing and moving ───────────────────────────────────────────────────────────────────

/**
 * Fade up on first appearance, one after another ([Motion.STAGGER] apart, only the first [Motion.MAX_STAGGERED]).
 * Runs once for this item, never again on scroll or recomposition; off in reduce-motion; the stagger is off on slow phones.
 */
fun Modifier.appearIn(index: Int = 0, rise: Boolean = true): Modifier = composed {
    val motion = LocalMotion.current
    // Only the first few items move; later ones (below the fold, or on a long list) just appear.
    val animates = !motion.reduced && index < Motion.MAX_STAGGERED
    val progress = remember { Animatable(if (animates) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!animates) {
            progress.snapTo(1f)
        } else {
            val wait = if (motion.staggers) index.coerceIn(0, Motion.MAX_STAGGERED - 1) * Motion.STAGGER else 0
            if (wait > 0) kotlinx.coroutines.delay(wait.toLong())
            progress.animateTo(1f, tween(Motion.QUICK, easing = Motion.EaseOut))
        }
    }
    val riseDistance = with(androidx.compose.ui.platform.LocalDensity.current) { Motion.RISE.toPx() }
    graphicsLayer {
        alpha = progress.value
        translationY = if (rise) (1f - progress.value) * riseDistance else 0f
    }
}

/**
 * When an item's place in a column changes (a neighbour was removed or added, the list reordered), it slides from
 * where it was instead of snapping. Needs a stable `key(...)` around the item. Position only, through graphicsLayer.
 */
fun Modifier.slideInPlace(): Modifier = composed {
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val last = remember { floatArrayOf(Float.NaN) }
    onPlaced { coordinates ->
        val y = coordinates.positionInParent().y
        val before = last[0]
        last[0] = y
        if (!before.isNaN() && before != y && !motion.reduced) {
            scope.launch {
                offset.snapTo(offset.value + (before - y))
                offset.animateTo(0f, tween(Motion.SCREEN, easing = Motion.EaseOut))
            }
        }
    }.graphicsLayer { translationY = offset.value }
}

/** A number that counts quickly to its new value instead of jumping. Shows [target] at once on first appearance. */
@Composable
fun AnimatedCount(target: Int, modifier: Modifier = Modifier, content: @Composable (Int) -> Unit) {
    val shown = rememberCount(target, fromZero = false)
    Box(modifier) { content(shown) }
}

/** [target], reached by counting; with [fromZero] the first appearance counts up from 0. */
@Composable
fun rememberCount(target: Int, fromZero: Boolean = true): Int {
    val motion = LocalMotion.current
    val value = remember { Animatable(if (fromZero && !motion.reduced) 0f else target.toFloat()) }
    LaunchedEffect(target, motion.reduced) {
        if (motion.reduced) value.snapTo(target.toFloat())
        else value.animateTo(target.toFloat(), tween(Motion.COUNT, easing = Motion.EaseOut))
    }
    val shown by remember { derivedStateOf { value.value.roundToInt() } }
    return shown
}

/** A rotation for an arrow that goes with an expanding section: 0° closed, [open] degrees expanded. */
@Composable
fun rememberArrowRotation(expanded: Boolean, open: Float = 90f): Float {
    val motion = LocalMotion.current
    val rotation = remember { Animatable(if (expanded) open else 0f) }
    LaunchedEffect(expanded, motion.reduced) {
        val to = if (expanded) open else 0f
        if (motion.reduced) rotation.snapTo(to) else rotation.animateTo(to, tween(Motion.QUICK, easing = Motion.EaseOut))
    }
    return rotation.value
}

// ── Loading placeholders ───────────────────────────────────────────────────────────────────

/** Soft grey bars shown at once while data loads; they cross-fade into the content. */
@Composable
fun ScreenSkeleton(modifier: Modifier = Modifier, blocks: List<Dp> = listOf(64.dp, 64.dp, 64.dp, 64.dp)) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth(0.5f).height(28.dp).clip(CircleShape).shimmer())
        SkeletonBlocks(blocks)
    }
}

/** Grey shapes the size of the rows they stand in for. */
@Composable
fun SkeletonBlocks(blocks: List<Dp>) = blocks.forEach { Box(Modifier.fillMaxWidth().height(it).clip(RoundedCornerShape(20.dp)).shimmer()) }

/** The placeholder grey with a light band passing over it; still grey when animations are off. */
fun Modifier.shimmer(): Modifier = composed {
    if (LocalMotion.current.reduced) return@composed background(ProgressTrack)
    val at by rememberInfiniteTransition(label = "shimmer")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing)), label = "shimmer")
    drawBehind {
        val band = size.width * 0.6f
        val x = -band + (size.width + 2 * band) * at
        drawRect(Brush.horizontalGradient(listOf(ProgressTrack, Canvas, ProgressTrack), startX = x - band / 2, endX = x + band / 2))
    }
}

/** Shows [placeholder] while not [ready], then cross-fades to [content] over the quick duration. */
@Composable
fun LoadingGate(ready: Boolean, placeholder: @Composable () -> Unit = { ScreenSkeleton() }, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    Crossfade(ready, animationSpec = tween(motion.quick, easing = Motion.EaseOut), label = "loading") { isReady ->
        if (isReady) content() else placeholder()
    }
}

/** For Material buttons: press scale plus the keyboard-only focus ring, with the same source passed to the button. */
fun Modifier.buttonFeel(source: MutableInteractionSource, enabled: Boolean = true): Modifier =
    pressFeel(source, enabled).keyboardFocusRing(source, CircleShape)

/**
 * Shows [content] with its height animating open (and closed again). Nothing is composed while it is fully hidden,
 * so a hidden section leaves no gap in a column that spaces its children.
 */
@Composable
fun Reveal(visible: Boolean, spacing: androidx.compose.ui.unit.Dp = 12.dp, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val state = remember { androidx.compose.animation.core.MutableTransitionState(visible) }
    state.targetState = visible
    if (state.currentState || state.targetState) {
        androidx.compose.animation.AnimatedVisibility(
            visibleState = state,
            enter = androidx.compose.animation.expandVertically(tween(motion.screen, easing = Motion.EaseOut)) +
                androidx.compose.animation.fadeIn(tween(motion.screen, easing = Motion.EaseOut)),
            exit = androidx.compose.animation.shrinkVertically(tween(motion.quick, easing = Motion.EaseOut)) +
                androidx.compose.animation.fadeOut(tween(motion.quick, easing = Motion.EaseOut)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) { content() }
        }
    }
}
