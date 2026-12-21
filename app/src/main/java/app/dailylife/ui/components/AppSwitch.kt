package app.dailylife.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.keyboardFocusRing
import app.dailylife.ui.motion.rememberHaptic
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.shape.CircleShape

/**
 * The Material switch (same sizes and colours) whose knob stretches about 12 % on its way across while the track fades.
 * Off, the track is [offTrack] with an [offBorder] edge and an [offThumb] knob.
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    offTrack: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    offBorder: Color = MaterialTheme.colorScheme.outline,
    offThumb: Color = MaterialTheme.colorScheme.outline,
) {
    val motion = LocalMotion.current
    val haptic = rememberHaptic()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val at by animateFloatAsState(if (checked) 1f else 0f, motion.tween(Motion.SCREEN), label = "switch")
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, motion.tween(Motion.PRESS_DOWN), label = "switchPress")

    val scheme = MaterialTheme.colorScheme
    fun faded(alpha: Float) = scheme.onSurface.copy(alpha = alpha).compositeOver(scheme.surface)
    val onTrack = if (enabled) scheme.primary else faded(0.12f)
    val track0 = if (enabled) offTrack else offTrack.copy(alpha = 0.12f).compositeOver(scheme.surface)
    val border0 = if (enabled) offBorder else faded(0.12f)
    val onThumb = if (enabled) scheme.onPrimary else scheme.surface
    val thumb0 = if (enabled) offThumb else faded(0.38f)

    Canvas(
        modifier.keyboardFocusRing(source, CircleShape).minimumInteractiveComponentSize()
            .toggleable(checked, source, indication = null, enabled = enabled, role = Role.Switch) { haptic.tick(); onCheckedChange(it) }
            .wrapContentSize().requiredSize(52.dp, 32.dp),
    ) {
        val r = size.height / 2
        val edge = 2.dp.toPx()
        drawRoundRect(lerp(track0, onTrack, at), cornerRadius = CornerRadius(r))
        drawRoundRect(
            lerp(border0, onTrack, at), Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge),
            CornerRadius(r - edge / 2), style = Stroke(edge),
        )
        val d = lerp(lerp(16.dp.toPx(), 24.dp.toPx(), at), 28.dp.toPx(), press)
        val stretch = d * (1f + 0.12f * sin(at * PI).toFloat())
        val centre = lerp(r, size.width - r, if (layoutDirection == LayoutDirection.Rtl) 1f - at else at)
        drawRoundRect(lerp(thumb0, onThumb, at), Offset(centre - stretch / 2, r - d / 2), Size(stretch, d), CornerRadius(d / 2))
    }
}
