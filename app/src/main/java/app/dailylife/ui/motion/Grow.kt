package app.dailylife.ui.motion

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * A card or row that becomes the page it opens, and the page that goes back into it. Only drawing: the page is laid out once, at its
 * full size, and shown through an opening that grows from the place of the card.
 */
class Growth {
    private val places = HashMap<String, Rect>()

    /** Pages that came out of a card, by the id of their entry, with the place it was. */
    private val opened = HashMap<String, String>()
    private var entering: String? = null
    private var leaving: String? = null

    internal fun put(key: String, at: Rect) { if (at.width > 0 && at.height > 0) places[key] = at }

    /** The page [id] opens on top of [from]; true when a card for it is known there. */
    fun opens(id: String, from: String, to: String, allowed: Boolean = true): Boolean {
        leaving = null
        entering = id.takeIf { allowed && places.containsKey(key(from, to)) }?.also { opened[it] = key(from, to) }
        return entering != null
    }

    /** The page [id] goes back to [to]; true when it came out of a card there. */
    fun closes(id: String, to: String): Boolean {
        entering = null
        leaving = id.takeIf { opened[it]?.startsWith("$to>") == true }
        return leaving != null
    }

    fun place(id: String): Rect? = opened[id]?.let { places[it] }

    /** How much of the page is there when it is not simply on show: also 1 when another page covers it. */
    fun start(id: String, state: EnterExitState): Float = when (state) {
        EnterExitState.PreEnter -> if (entering == id) 0f else 1f
        EnterExitState.Visible -> 1f
        EnterExitState.PostExit -> if (leaving == id) 0f else 1f
    }

    companion object {
        fun key(from: String, to: String) = "$from>$to"
    }
}

/** The page something is drawn on. Null outside the app's own pages, where nothing grows. */
class GrowPlace(val growth: Growth, val route: String)

val LocalGrow = staticCompositionLocalOf<GrowPlace?> { null }

/** Marks what opens the page [route] with a tap. */
fun Modifier.growsInto(route: String): Modifier = composed {
    val here = LocalGrow.current ?: return@composed this
    val key = Growth.key(here.route, route)
    onGloballyPositioned { here.growth.put(key, it.boundsInRoot()) }
}

/** The page side of [growsInto]. */
@Composable
fun Modifier.grown(growth: Growth, id: String, transition: Transition<EnterExitState>): Modifier {
    val motion = LocalMotion.current
    val at: State<Float> = transition.animateFloat({ tween(motion.ms(Motion.GROW), easing = Motion.EaseOut) }, label = "grow") { growth.start(id, it) }
    return graphicsLayer {
        val part = at.value
        val from = if (part < 1f) growth.place(id) else null
        if (from == null) return@graphicsLayer
        // The top of the page rides on the top of the card.
        translationY = from.top * (1f - part)
        alpha = (part * 4f).coerceAtMost(1f)
        clip = true
        shape = Opening(from, part)
    }
}

private class Opening(private val from: Rect, private val part: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = with(density) { 28.dp.toPx() } * (1f - part * part)
        return Outline.Rounded(
            RoundRect(lerp(from.left, 0f, part), 0f, lerp(from.right, size.width, part), lerp(from.height, size.height, part), CornerRadius(corner)),
        )
    }
}
