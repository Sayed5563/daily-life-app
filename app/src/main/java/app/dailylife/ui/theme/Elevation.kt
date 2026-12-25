package app.dailylife.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The one corner scale: list rows and blocks, feature cards, hero panels, and the header's bottom edge. */
object Corners {
    val Row = 16.dp
    val Feature = 20.dp
    val Hero = 24.dp
    val HeaderBottom = 28.dp
    val Card = 24.dp
    val RowA = 22.dp
    val HeroA = 28.dp
}

val RowShape = RoundedCornerShape(Corners.Row)
val FeatureShape = RoundedCornerShape(Corners.Feature)
val HeroShape = RoundedCornerShape(Corners.Hero)

/** New look A corner scale: cards, list rows, hero cards. */
val CardShapeA: RoundedCornerShape get() = edged(Card24)
val RowShapeA: RoundedCornerShape get() = edged(Row22)
val HeroShapeA: RoundedCornerShape get() = edged(Hero28)

/** Round, soft and straight edges, made once. */
private val Card24 = edges(Corners.Card)
private val Row22 = edges(Corners.RowA)
private val Hero28 = edges(Corners.HeroA)
private fun edges(round: Dp) = listOf(round, round * 0.55f, 4.dp).map { RoundedCornerShape(it) }
private fun edged(all: List<RoundedCornerShape>) = all[design.edges.ordinal]
val HeaderShape = RoundedCornerShape(bottomStart = Corners.HeaderBottom, bottomEnd = Corners.HeaderBottom)

/** Spacing scale from the polish spec. */
object Spacing {
    val Screen = 20.dp
    val Section = 32.dp
    val RowGap = 12.dp
    val RowInnerV = 14.dp
    val RowInnerH = 16.dp
}

/** A soft shadow: [elevation] plus the colours it is tinted with (Modifier.shadow approximates the two-layer CSS look). */
class ShadowSpec(val elevation: Dp, val ambient: Color, val spot: Color)

private val ShadowInk = Color(0xFF14161C)

/** White cards: tight 1 dp layer (~4%) and a wider blur (~5-8%) from the ink colour. */
val CardShadow = ShadowSpec(6.dp, ShadowInk.copy(alpha = 0.04f), ShadowInk.copy(alpha = 0.08f))
/** Feature cards: slightly more lift. */
val HeroShadow = ShadowSpec(10.dp, ShadowInk.copy(alpha = 0.04f), ShadowInk.copy(alpha = 0.10f))
/** New look A white cards: about 0,2,10 dp at ink 5%. */
val CardShadowA = ShadowSpec(5.dp, ShadowInk.copy(alpha = 0.05f), ShadowInk.copy(alpha = 0.05f))
/** New look A hero cards: shadow in the area's own colour (about 0,12,32 at 25%). */
fun heroShadow(area: Area) = ShadowSpec(12.dp, area.fill.copy(alpha = 0.25f), area.fill.copy(alpha = 0.25f))
/** Slate rows and cards: tinted with Slate so they read as the anchors of the day. */
val SlateShadow = ShadowSpec(8.dp, ShadowInk.copy(alpha = 0.08f), Slate.copy(alpha = 0.30f))
/** The Today header panel's shadow under its rounded bottom. */
val HeaderShadow = ShadowSpec(12.dp, ShadowInk.copy(alpha = 0.08f), ShadowInk.copy(alpha = 0.14f))
/** Soft Sand halo behind the Start button. */
val SandHalo = ShadowSpec(8.dp, Sand.copy(alpha = 0.20f), Sand.copy(alpha = 0.40f))

/** The small, tight layer stacked under every shadow's wide blur (the spec's two-layer look). */
private val TightElevation = 1.dp

/** Static shadow (never animated, so Lite mode needs no special case). Apply before clip/background. */
fun Modifier.softShadow(spec: ShadowSpec, shape: Shape): Modifier =
    shadow(TightElevation, shape, clip = false, ambientColor = spec.ambient, spotColor = spec.ambient)
        .shadow(spec.elevation, shape, clip = false, ambientColor = spec.ambient, spotColor = spec.spot)

/** Floating card: shadow, clip, white fill, and no outline border. */
fun Modifier.floatingCard(shape: Shape = RowShape, spec: ShadowSpec = CardShadow): Modifier =
    softShadow(spec, shape).clip(shape).background(Surface)

/** Dusk glow from the top-right (~25%) and Sand glow from the bottom-left (~12%) over a Slate fill, kept inside [shape]. */
fun Modifier.slateGlows(shape: Shape): Modifier = drawBehind {
    val r = size.width * 1.2f
    val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
    clipPath(outline) {
        drawRect(
            Brush.radialGradient(
                0f to Dusk.copy(alpha = 0.25f), 0.55f to Color.Transparent,
                center = Offset(size.width, 0f), radius = r,
            ),
        )
        drawRect(
            Brush.radialGradient(
                0f to Sand.copy(alpha = 0.12f), 0.60f to Color.Transparent,
                center = Offset(0f, size.height), radius = r,
            ),
        )
    }
}

/** The page itself: its colour, and the warm light in the corner where the page begins. */
fun Modifier.room(): Modifier = background(Canvas).drawBehind {
    val centre = Offset(if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width * 0.8f else size.width * 0.2f, -size.width * 0.15f)
    val r = size.width * if (design.backdrop == Backdrop.TIME) 1.5f else 1.05f
    drawRect(
        Brush.radialGradient(listOf(Glow, Glow.copy(alpha = 0f)), centre, r),
        size = androidx.compose.ui.geometry.Size(size.width, minOf(size.height, r)),
    )
}

/** A soft shadow cast upward from the top edge (the bottom bar), drawn as a short fade instead of a divider line. */
fun Modifier.upwardShadow(height: Dp = 14.dp, color: Color = ShadowInk.copy(alpha = 0.08f)): Modifier = drawBehind {
    val h = height.toPx()
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, color), startY = -h, endY = 0f),
        topLeft = Offset(0f, -h), size = androidx.compose.ui.geometry.Size(size.width, h),
    )
}
