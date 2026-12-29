package app.dailylife.run

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import app.dailylife.ui.theme.BodyColours
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What an exercise trains, as far as it can be seen from the side. */
internal enum class Muscle { THIGH, HAMSTRING, GLUTE, CHEST, SHOULDER, TRICEPS }

/** Where everything is at one moment, in the units of the figures. */
internal class Joints(
    val hip: Offset, val shoulder: Offset, val elbow: Offset, val hand: Offset, val knee: Offset, val foot: Offset, val toe: Offset, val elbow2: Offset, val hand2: Offset,
    val knee2: Offset, val foot2: Offset, val toe2: Offset, /** Where the head points, and how much of that instead of along the back. */ val look: Offset, val much: Float,
    /** The hand lies flat on the floor. */ val palm: Boolean,
)

/** A way along a limb and how far its edge is from the middle there. */
private class Edge(vararg val at: Pair<Float, Float>)

/**
 * A man from the side, facing right. Each part is a closed line around the way from one joint to the next, with an edge in front
 * and one at the back, so that a thigh or a calf has its real form in every pose.
 */
internal class BodyPen(private val on: DrawScope, private val s: Float, private val at: (Offset) -> Offset) {
    private fun unit(v: Offset) = v / v.getDistance().coerceAtLeast(0.01f)

    /** [turn] 1: the front is on the left of the way, as for legs and arms; -1: on the right, as for the trunk. */
    private inner class Part(val a: Offset, val b: Offset, val turn: Float) {
        val way = b - a
        val front = unit(Offset(-way.y, way.x)) * turn
        fun point(u: Float, v: Float) = a + way * u + front * v
        fun outline(front: Edge, back: Edge): Path = smooth(front.at.map { (u, v) -> point(u, v) } + back.at.reversed().map { (u, v) -> point(u, -v) })
        /** Everything of the part up to [u]. */
        fun before(u: Float) = between(-1f, u)
        fun after(u: Float) = between(u, 2f)
        private fun between(u: Float, to: Float) = Path().apply {
            listOf(point(u, -40f), point(u, 40f), point(to, 40f), point(to, -40f)).map(at).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            close()
        }
    }

    /** A closed soft line through all [points]. */
    private fun smooth(points: List<Offset>): Path = Path().apply {
        val o = points.map(at)
        val n = o.size
        moveTo(o[0].x, o[0].y)
        for (i in 0 until n) {
            val c1 = o[i] + (o[(i + 1) % n] - o[(i + n - 1) % n]) / 6f
            val c2 = o[(i + 1) % n] - (o[(i + 2) % n] - o[i]) / 6f
            val to = o[(i + 1) % n]
            cubicTo(c1.x, c1.y, c2.x, c2.y, to.x, to.y)
        }
        close()
    }

    private fun Path.cut(by: Path) = Path().also { it.op(this, by, PathOperation.Intersect) }

    /** A muscle inside [inside]: an oval with a soft edge, [long] and [wide] from its middle. */
    private fun muscle(part: Part, inside: Path, u: Float, v: Float, long: Float, wide: Float) = on.clipPath(inside) {
        val along = unit(part.way)
        val across = part.front
        for ((size, alpha) in listOf(1.25f to 0.3f, 1.1f to 0.45f, 0.95f to 0.9f)) drawPath(
            smooth((0 until 12).map { i -> (i / 12f * 2 * PI.toFloat()).let { part.point(u, v) + along * (cos(it) * long * size) + across * (sin(it) * wide * size) } }), BodyColours.muscle.copy(alpha = alpha),
        )
    }

    private fun leg(hip: Offset, knee: Offset, foot: Offset, toe: Offset, near: Boolean, work: Set<Muscle>) {
        val skin = if (near) BodyColours.skin else BodyColours.skinFar
        val shin = Part(knee, foot, 1f)
        on.drawPath(shin.outline(Edge(-0.12f to 4.6f, 0.08f to 4.9f, 0.35f to 4.3f, 0.7f to 3.2f, 1f to 2.9f), Edge(-0.1f to 3.6f, 0.08f to 4.4f, 0.3f to 6.3f, 0.5f to 5.4f, 0.78f to 3.1f, 1f to 2.9f)), skin)
        shoe(foot, toe, near)
        val thigh = Part(hip, knee, 1f)
        val form = thigh.outline(Edge(-0.16f to 5f, 0f to 7.4f, 0.3f to 8.2f, 0.65f to 6.9f, 0.92f to 5.2f, 1.1f to 3.6f), Edge(-0.16f to 5.5f, 0f to 8.2f, 0.3f to 7.6f, 0.65f to 5.9f, 0.92f to 4.6f, 1.1f to 3.4f))
        on.drawPath(form, skin)
        val shorts = thigh.outline(Edge(-0.16f to 5.5f, 0f to 7.9f, 0.3f to 8.9f, 0.58f to 8.4f, 0.9f to 7f), Edge(-0.16f to 6f, 0f to 8.7f, 0.3f to 8.4f, 0.58f to 7.6f, 0.9f to 6f)).cut(thigh.before(0.6f))
        on.drawPath(shorts, if (near) BodyColours.shorts else BodyColours.shortsFar)
        if (!near) return
        val both = Path().apply { addPath(form); addPath(shorts) }
        if (Muscle.THIGH in work) muscle(thigh, both, 0.58f, 4.6f, 11f, 3.4f)
        if (Muscle.HAMSTRING in work) muscle(thigh, both, 0.55f, -4.4f, 10f, 3f)
    }

    private fun shoe(foot: Offset, toe: Offset, near: Boolean) {
        val flat = toe.x > 0 && toe.y > -4
        val e = if (flat) Offset(1f, 0f) else unit(toe)
        val n = Offset(-e.y, e.x)
        val long = if (flat) 14.5f else 11f
        fun q(x: Float, y: Float) = foot + e * x + n * y
        val form = smooth(listOf(q(-5.2f, -5.4f), q(2f, -5.7f), q(long - 2, -5.7f), q(long, -4f), q(long - 3, -1.2f), q(5f, 1.2f), q(3.4f, 4f), q(-3.4f, 4f), q(-5.4f, 0f)))
        on.drawPath(form, if (near) BodyColours.shoe else BodyColours.shortsFar)
        on.clipPath(form) { drawLine(BodyColours.sole, at(q(-8f, -5.2f)), at(q(long + 3, -5.2f)), 2.2f * s) }
    }

    private fun arm(shoulder: Offset, elbow: Offset, hand: Offset, palm: Boolean, near: Boolean, work: Set<Muscle>) {
        val skin = if (near) BodyColours.skin else BodyColours.skinFar
        val lower = Part(elbow, hand, 1f)
        on.drawPath(lower.outline(Edge(-0.14f to 2.9f, 0.05f to 3.7f, 0.3f to 4f, 0.7f to 2.9f, 0.98f to 2.2f), Edge(-0.14f to 2.9f, 0.05f to 3.7f, 0.3f to 3.7f, 0.7f to 2.7f, 0.98f to 2.2f)), skin)
        val along = if (palm) Offset(1f, 0f) else unit(lower.way)
        val side = if (palm) Offset(0f, 1f) else lower.front
        val wide = if (palm) 0.8f else 1f
        val reach = if (palm) 8.5f else 5f
        on.drawPath(smooth(listOf(hand - along * 2f + side * 2.3f, hand + along * 2f + side * 2.9f * wide, hand + along * reach + side * 1.1f * wide, hand + along * reach - side * 1.5f, hand + along * 2f - side * 2.7f, hand - along * 2f - side * 2.3f)), skin)
        val upper = Part(shoulder, elbow, 1f)
        val form = upper.outline(Edge(-0.22f to 3.4f, 0f to 5.6f, 0.25f to 5.6f, 0.6f to 4.7f, 0.95f to 3.7f, 1.12f to 2.6f), Edge(-0.22f to 3.4f, 0f to 5.6f, 0.25f to 5.6f, 0.6f to 4.9f, 0.95f to 3.6f, 1.12f to 2.6f))
        on.drawPath(form, skin)
        val edge = Edge(-0.24f to 3.6f, 0f to 6.1f, 0.25f to 6.3f, 0.45f to 6f, 0.8f to 5f)
        val sleeve = upper.outline(edge, edge).cut(upper.before(0.46f))
        on.drawPath(sleeve, if (near) BodyColours.shirt else BodyColours.shirtFar)
        if (!near) return
        val both = Path().apply { addPath(form); addPath(sleeve) }
        if (Muscle.SHOULDER in work) muscle(upper, both, 0.08f, 1.5f, 4.6f, 3.6f)
        if (Muscle.TRICEPS in work) muscle(upper, both, 0.6f, -3f, 6.4f, 2.4f)
    }

    private fun trunk(hip: Offset, shoulder: Offset, look: Offset, much: Float, work: Set<Muscle>) {
        val t = Part(hip, shoulder, -1f)
        val along = unit(t.way)
        val up = unit(along * (1 - much) + look * much)
        val face = Offset(up.y, -up.x)
        val base = shoulder + along * 3f
        val head = base + up * 16f
        val neck = Part(base - along * 3f, head - up * 4f, -1f)
        on.drawPath(neck.outline(Edge(-0.1f to 4.6f, 0.5f to 3.5f, 1f to 3.5f), Edge(-0.1f to 5.6f, 0.5f to 4.2f, 1f to 4f)), BodyColours.skin)
        head(head, up, face)
        val form = t.outline(
            Edge(-0.17f to 3f, -0.05f to 6.6f, 0.12f to 7.6f, 0.38f to 6.9f, 0.62f to 8.2f, 0.82f to 9.4f, 0.98f to 7.2f, 1.1f to 3.8f),
            Edge(-0.17f to 5f, -0.05f to 9.4f, 0.12f to 9.2f, 0.38f to 6.2f, 0.62f to 7.4f, 0.85f to 8.6f, 1f to 7.4f, 1.1f to 4.6f),
        )
        on.drawPath(form.cut(t.before(0.17f)), BodyColours.shorts)
        on.drawPath(form.cut(t.after(0.16f)), BodyColours.shirt)
        if (Muscle.CHEST in work) muscle(t, form, 0.76f, 6.6f, 8f, 4.2f)
        if (Muscle.GLUTE in work) muscle(t, form, 0f, -5.6f, 7f, 5.6f)
    }

    private fun head(c: Offset, up: Offset, face: Offset) {
        fun q(x: Float, y: Float) = c + face * x + up * y
        // From the forehead over the nose and the chin to the back of the head.
        on.drawPath(smooth(listOf(q(5.6f, 5f), q(6.1f, 2.2f), q(8f, -0.4f), q(6.2f, -1.8f), q(6.3f, -4.2f), q(4.6f, -7.4f), q(1f, -6.6f), q(-3.4f, -4.6f), q(-6.2f, 0f), q(-5.6f, 5f), q(-1f, 8f), q(3.6f, 7.4f))), BodyColours.skin)
        on.drawPath(smooth(listOf(q(6.2f, 4.6f), q(5.6f, 7.6f), q(1f, 9.6f), q(-4.6f, 7.8f), q(-7.4f, 2.6f), q(-6.6f, -2.6f), q(-4f, -4f), q(-2.8f, -0.6f), q(-0.8f, 1.4f), q(0.6f, 4f), q(3.4f, 4.4f))), BodyColours.hair)
        on.drawCircle(BodyColours.skinFar, 1.7f * s, at(q(-1f, -0.6f)))
        on.drawCircle(BodyColours.hair, 0.8f * s, at(q(4.4f, 1f)))
    }

    fun draw(j: Joints, work: Set<Muscle>) {
        arm(j.shoulder, j.elbow2, j.hand2, j.palm, false, work)
        leg(j.hip, j.knee2, j.foot2, j.toe2, false, work)
        // The seat goes over the leg where the hip is, so the glute is drawn with the trunk, after the leg.
        leg(j.hip, j.knee, j.foot, j.toe, true, work)
        trunk(j.hip, j.shoulder, j.look, j.much, work)
        arm(j.shoulder, j.elbow, j.hand, j.palm, true, work)
    }

    /** Which way it goes now, beside the body. */
    fun arrow(from: Offset, to: Offset, c: Color) {
        val e = unit(to - from)
        val n = Offset(-e.y, e.x)
        on.drawLine(c, at(from), at(to), 3f * s, StrokeCap.Round)
        for (side in listOf(1f, -1f)) on.drawLine(c, at(to), at(to - e * 6f + n * (5f * side)), 3f * s, StrokeCap.Round)
    }
}
