package app.dailylife.run

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import app.dailylife.core.train.Move
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A figure from the side, facing right, on a floor at 0, about 118 high. Only where the body touches something and where hip and
 * shoulder are is given; knees and elbows follow from the length of the limbs. [toe]: from the ankle. The second leg and arm are
 * the ones further away.
 */
private class Pose(
    val hip: Offset, val shoulder: Offset, val hand: Offset, val foot: Offset, val foot2: Offset? = null, val hand2: Offset? = null,
    val knee: Offset? = null, val toe: Offset = Offset(10f, -3f), val toe2: Offset = toe,
)

private sealed interface Prop {
    /** A chair or a stair, from [a] to [b]. */
    class Box(val a: Float, val b: Float, val high: Float) : Prop
    class Wall(val x: Float) : Prop
    /** Something solid with a towel around it at [y]. */
    class Pole(val x: Float, val y: Float) : Prop
}

/** Two poses, and what stands around. [still]: it is held, not repeated. */
private class Figure(val a: Pose, val b: Pose, val prop: Prop? = null, val still: Boolean = false)

private fun p(x: Number, y: Number) = Offset(x.toFloat(), y.toFloat())
private val Down = p(4, -8)
private val Up = p(-3, 10)

/** Null for those with a drawing of their own. */
private fun figure(m: Move): Figure? = when (m) {
    Move.WARM_ARMS, Move.SNOW, Move.SNOW_BOTTLES, Move.GYM_ROW_HIGH, Move.GYM_ROW, Move.GYM_ONE_ROW, Move.GYM_HINGE -> null
    Move.WARM_MARCH -> Figure(
        Pose(p(98, 61), p(99, 105), p(122, 84), p(98, 3), p(110, 33), p(80, 72)), Pose(p(98, 61), p(99, 105), p(80, 72), p(110, 33), p(98, 3), p(122, 84)),
    )
    Move.WARM_SQUAT -> Figure(Pose(p(97, 60), p(101, 104), p(136, 92), p(100, 3)), Pose(p(82, 45), p(102, 84), p(140, 84), p(100, 3)))
    Move.WARM_LUNGE -> Figure(split(95f, 52f, p(126, 3), p(66, 10)), split(95f, 42f, p(126, 3), p(66, 10)))
    Move.SQUAT -> Figure(Pose(p(97, 60), p(101, 104), p(136, 92), p(100, 3)), Pose(p(70, 32), p(98, 66), p(139, 68), p(100, 3)))
    Move.SQUAT_ONE -> Figure(
        Pose(p(97, 60), p(101, 104), p(138, 94), p(100, 3), p(132, 14)), Pose(p(66, 34), p(92, 70), p(133, 72), p(100, 3), p(122, 18)), Prop.Box(38f, 72f, 27f),
    )
    Move.PUSH_KNEES -> Figure(
        Pose(p(93, 21), p(131, 42), p(134, 0), p(42, 17), knee = p(68, 4), toe = p(-8, 4)), Pose(p(97, 10), p(139, 16), p(134, 0), p(42, 17), knee = p(68, 4), toe = p(-8, 4)),
    )
    Move.PUSH -> Figure(straight(p(133, 42), p(134, 0), p(37, 9)), straight(p(138, 15), p(134, 0), p(37, 9)))
    Move.PUSH_FEET, Move.GYM_PUSH -> Figure(straight(p(134, 42), p(135, 0), p(33, 35)), straight(p(133, 15), p(135, 0), p(33, 35)), Prop.Box(14f, 46f, 27f))
    Move.PIKE -> Figure(Pose(p(78, 64), p(113, 39), p(130, 0), p(60, 9), toe = Down), Pose(p(80, 58), p(114, 23), p(130, 0), p(60, 9), toe = Down))
    Move.PIKE_FEET -> Figure(Pose(p(81, 73), p(113, 41), p(128, 0), p(36, 36), toe = Down), Pose(p(84, 63), p(114, 24), p(128, 0), p(36, 36), toe = Down), Prop.Box(16f, 48f, 28f))
    Move.BRIDGE -> Figure(bridge(false, 118f), bridge(true, 118f))
    Move.BRIDGE_FAR -> Figure(bridge(false, 136f), bridge(true, 136f))
    Move.BRIDGE_ONE -> Figure(bridge(false, 118f, true), bridge(true, 118f, true))
    Move.BRIDGE_ONE_FAR -> Figure(bridge(false, 136f, true), bridge(true, 136f, true))
    Move.ROW -> Figure(Pose(p(88, 57), p(72, 98), p(112, 87), p(110, 3)), Pose(p(100, 60), p(92, 103), p(111, 86), p(110, 3)), Prop.Pole(164f, 75f))
    Move.ROW_FAR -> Figure(Pose(p(89, 48), p(62, 83), p(103, 76), p(125, 3)), Pose(p(101, 55), p(82, 95), p(105, 78), p(125, 3)), Prop.Pole(164f, 70f))
    Move.CALF -> Figure(calf(0f), calf(12f), Prop.Wall(140f))
    Move.CALF_ONE -> Figure(calf(0f, one = true), calf(12f, one = true), Prop.Wall(140f))
    Move.CALF_STEP -> Figure(calf(10f, one = true, step = 18f), calf(28f, one = true, step = 18f), Prop.Box(98f, 138f, 18f))
    Move.CALF_BENT -> Figure(calf(0f, bent = true), calf(12f, bent = true), Prop.Wall(140f))
    Move.CALF_BENT_ONE -> Figure(calf(0f, one = true, bent = true), calf(12f, one = true, bent = true), Prop.Wall(140f))
    Move.PLANK_KNEES -> plank(Pose(p(85, 14), p(127, 25), p(148, 2), p(40, 17), knee = p(59, 4), toe = p(-8, 4)))
    Move.PLANK -> plank(Pose(p(83.5, 18), p(127, 25), p(148, 2), p(26, 9), toe = Down))
    Move.PLANK_LEG -> Figure(
        Pose(p(83.5, 18), p(127, 25), p(148, 2), p(26, 9), p(26, 9), toe = Down), Pose(p(83.5, 18), p(127, 25), p(148, 2), p(26, 9), p(27, 27), toe = Down),
    )
    Move.SPLIT -> Figure(split(95f, 50f, p(130, 3), p(62, 10)), split(95f, 31f, p(130, 3), p(62, 10)))
    Move.SPLIT_CHAIR, Move.GYM_SPLIT, Move.GYM_SPLIT_DB -> Figure(split(92f, 53f, p(120, 3), p(45, 36)), split(86f, 32f, p(120, 3), p(45, 36)), Prop.Box(24f, 56f, 28f))
    Move.SIDE_KNEES -> plank(Pose(p(88, 17), p(127, 29), p(134, 1), p(36, 4), hand2 = p(127, 70), knee = p(62, 4), toe = p(-6, 6)))
    Move.SIDE -> plank(Pose(p(84, 21), p(127, 30), p(134, 1), p(28, 5), hand2 = p(127, 71), knee = p(56, 13), toe = p(-3, 9)))
    Move.SIDE_LEG -> plank(Pose(p(84, 21), p(127, 30), p(134, 1), p(28, 5), p(33, 50), hand2 = p(127, 71), knee = p(56, 13), toe = p(-3, 9)))
}

private fun plank(a: Pose) = Figure(a, a, still = true)

/** On hands and toes, from the shoulders to the feet in one line. */
private fun straight(shoulder: Offset, hand: Offset, foot: Offset) = mix(shoulder, foot, 0.43f).let { Pose(it, shoulder, hand, foot, knee = mix(it, foot, 0.5f), toe = Down) }
private fun split(x: Float, y: Float, front: Offset, back: Offset) = Pose(p(x, y), p(x + 1, y + 44), p(x + 9, y + 7), front, back, toe2 = Down)
private fun bridge(up: Boolean, foot: Float, one: Boolean = false): Pose {
    val far = foot > 130
    return Pose(
        if (up) p(84, if (far) 18 else 22) else p(88, 6), p(46, 7), p(89, 1), p(foot, 3),
        if (one) (if (up) p(137, 45) else p(134, 40)) else null, toe2 = p(4, 9),
    )
}
private fun calf(up: Float, one: Boolean = false, bent: Boolean = false, step: Float = 0f): Pose {
    // The front of the foot stays where it is.
    val foot = p(95 + up / 4, 3 + up)
    val hip = foot + if (bent) p(-9, 50) else p(1, 57.5)
    return Pose(
        hip, hip + if (bent) p(9, 43) else p(2, 44), p(if (step > 0) 136 else 138, 100 + up / 2), foot, if (one) foot + p(-20, 24) else null,
        toe = p(106, step) - foot, toe2 = p(2, -9),
    )
}

private const val WIDE = 190f
private const val HIGH = 146f
private const val ARM = 21.5f
private const val LEG = 29f

/** Where two limbs of [l] meet between [a] and [b]: always on the left of the way from a to b, for [side] 1. */
private fun joint(a: Offset, b: Offset, l: Float, side: Float): Offset {
    val d = b - a
    val far = d.getDistance().coerceAtLeast(0.01f)
    val out = sqrt(max(0f, l * l - far * far / 4)) * side
    return (a + b) / 2f + Offset(-d.y, d.x) / far * out
}

private fun mix(a: Offset, b: Offset, t: Float) = a + (b - a) * t

/** How an exercise is done: a man who does it, or with [threeD] a body in 3D where there is one. The simple figure is for when his pictures can't be shown. */
@Composable
internal fun MoveDrawing(move: Move, slow: Boolean, moving: Boolean, modifier: Modifier = Modifier, threeD: Boolean = false) {
    val body = remember(move) { body(move) }
    var failed by remember(move) { mutableStateOf(false) }
    if (threeD && body != null && !failed && showsBodies(LocalContext.current)) return BodyDrawing(body, stringResource(moveName(move)), slow, moving, modifier) { failed = true }
    // Without a drawing the words have to do.
    val film = remember(move) { film(move) } ?: return
    FilmDrawing(film, slow, moving, modifier) { FigureDrawing(move, slow, moving, modifier) }
}

@Composable
private fun FigureDrawing(move: Move, slow: Boolean, moving: Boolean, modifier: Modifier) {
    val figure = remember(move) { figure(move) }
    val go = moving && !LocalMotion.current.reduced && figure?.still != true
    val circle = move == Move.WARM_ARMS
    val t = if (go) {
        rememberInfiniteTransition(label = "move").animateFloat(
            0f, 1f,
            infiniteRepeatable(
                if (circle) tween(2600, easing = LinearEasing) else tween(if (slow) 2600 else 1300, 250, FastOutSlowInEasing), if (circle) RepeatMode.Restart else RepeatMode.Reverse,
            ),
            label = "part",
        )
    } else remember { mutableFloatStateOf(1f) }
    MovePicture(move, { t.value }, modifier)
}

/** The figure at one moment: [part] from 0, the beginning, to 1. */
@Composable
internal fun MovePicture(move: Move, part: () -> Float, modifier: Modifier = Modifier) {
    val figure = remember(move) { figure(move) }
    val near = Ink
    val far = InkMuted
    val prop = InkMuted.copy(alpha = 0.35f)
    val accent = Accent
    Canvas(modifier) {
        val t = part()
        val s = minOf(size.width / WIDE, size.height / HIGH)
        val left = (size.width - WIDE * s) / 2
        val floor = size.height - (size.height - HIGH * s) / 2 - 8 * s
        val draw = Pen(this, s) { o -> Offset(left + o.x * s, floor - o.y * s) }
        when {
            move == Move.WARM_ARMS -> draw.arms(t, near, far, prop)
            figure == null -> draw.above(t, move == Move.SNOW_BOTTLES, near, accent)
            else -> draw.side(figure, t, near, far, prop, accent)
        }
    }
}

private class Pen(private val on: DrawScope, private val s: Float, private val at: (Offset) -> Offset) {
    private fun line(c: Color, width: Float, a: Offset, b: Offset, then: Offset? = null) {
        on.drawLine(c, at(a), at(b), width * s, StrokeCap.Round)
        if (then != null) on.drawLine(c, at(b), at(then), width * s, StrokeCap.Round)
    }
    private fun dot(c: Color, o: Offset, r: Float) = on.drawCircle(c, r * s, at(o))
    private fun floor(c: Color) = line(c, 2.5f, p(8, -4), p(182, -4))
    private fun head(c: Color, hip: Offset, shoulder: Offset) = (shoulder - hip).let { d -> dot(c, shoulder + d / d.getDistance().coerceAtLeast(1f) * 16f, 9f) }

    fun side(f: Figure, t: Float, near: Color, far: Color, prop: Color, accent: Color) {
        fun of(what: Pose.() -> Offset) = mix(f.a.what(), f.b.what(), t)
        fun maybe(what: Pose.() -> Offset?) = f.a.what()?.let { a -> f.b.what()?.let { b -> mix(a, b, t) } }
        val hand = of { hand }
        floor(prop)
        when (val x = f.prop) {
            null -> Unit
            is Prop.Box -> on.drawRoundRect(prop, at(p(x.a, x.high)), Size((x.b - x.a) * s, (x.high + 3) * s), CornerRadius(4 * s))
            is Prop.Wall -> on.drawRoundRect(prop, at(p(x.x + 4, 124)), Size(7 * s, 127 * s), CornerRadius(3 * s))
            is Prop.Pole -> {
                on.drawRoundRect(prop, at(p(x.x - 5, 124)), Size(10 * s, 127 * s), CornerRadius(4 * s))
                line(accent, 4f, hand, p(x.x, x.y + 2), hand + p(2, -5))
            }
        }
        val hip = of { hip }
        val shoulder = of { shoulder }
        val foot = of { foot }
        maybe { hand2 }?.let { line(far, 6.5f, shoulder, joint(shoulder, it, ARM, -1f), it) }
        maybe { foot2 }?.let { line(far, 7.5f, hip, joint(hip, it, LEG, 1f), it); line(far, 6f, it, it + of { toe2 }) }
        line(near, 7.5f, hip, maybe { knee } ?: joint(hip, foot, LEG, 1f), foot)
        line(near, 6f, foot, foot + of { toe })
        line(near, 9f, hip, shoulder)
        head(near, hip, shoulder)
        line(near, 6.5f, shoulder, joint(shoulder, hand, ARM, -1f), hand)
    }

    /** Standing, with an arm that goes round. */
    fun arms(t: Float, near: Color, far: Color, prop: Color) {
        val hip = p(94, 61)
        val shoulder = p(95, 98)
        floor(prop)
        fun hand(turn: Float) = (turn * 2 * PI.toFloat()).let { shoulder + p(cos(it) * ARM * 1.7f, sin(it) * ARM * 1.7f) }
        line(far, 6.5f, shoulder, hand(0.25f - t + 0.5f))
        line(near, 7.5f, hip, p(97, 32), p(94, 3))
        line(near, 6f, p(94, 3), p(104, 0))
        line(near, 9f, hip, shoulder)
        head(near, hip, shoulder)
        line(near, 6.5f, shoulder, hand(0.25f - t))
    }

    /** Lying on the front, seen from above: the arms go from the hips to over the head. */
    fun above(t: Float, bottles: Boolean, near: Color, accent: Color) {
        val hip = p(76, 62)
        val shoulder = p(118, 62)
        for (side in listOf(1f, -1f)) {
            line(near, 7.5f, hip + p(0, 4 * side), p(20, 62 + 9 * side))
            val turn = (165f - 145f * t) / 180f * PI.toFloat()
            val from = shoulder + p(0, 8 * side)
            val hand = from + p(cos(turn) * ARM * 2, sin(turn) * ARM * 2 * side)
            line(near, 6.5f, from, hand)
            if (bottles) dot(accent, hand, 6f)
        }
        line(near, 14f, hip, shoulder)
        dot(near, p(138, 62), 9f)
    }
}
