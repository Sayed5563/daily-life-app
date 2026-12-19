package app.dailylife.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.dailylife.ui.theme.Area

/** A circular progress ring: [track] full circle under a round-capped [arc] starting at 12 o'clock. [progress] is clamped to 0..1. */
@Composable
fun ProgressRing(
    progress: Float,
    area: Area,
    size: Dp,
    stroke: Dp,
    modifier: Modifier = Modifier,
    track: Color = area.tint,
    arc: Color = area.strong,
    content: @Composable () -> Unit = {},
) {
    val clamped = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
    Box(
        modifier.size(size).semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val inset = w / 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(w, cap = StrokeCap.Round))
            if (clamped > 0f) {
                drawArc(arc, -90f, 360f * clamped, false, topLeft, arcSize, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}
