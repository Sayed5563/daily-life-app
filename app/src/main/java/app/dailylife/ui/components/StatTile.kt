package app.dailylife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.statNumber

/** A dashboard tile: icon circle, label, big value, optional [extra] line and a progress bar ([progress] == null hides the bar). */
@Composable
fun StatTile(
    icon: ImageVector,
    area: Area,
    label: String,
    value: String,
    progress: Float?,
    modifier: Modifier = Modifier,
    extra: String? = null,
    extraColor: Color = InkSecondary,
    tag: String? = null,
) {
    // One TalkBack item per tile: the merged node carries the tag and reads label, value and extra together.
    AppCard(modifier.let { if (tag != null) it.testTag(tag) else it }.semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            IconCircle(icon, area, size = 36.dp)
            Text(label, color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            Text(value, color = Ink, style = MaterialTheme.typography.statNumber)
            if (extra != null) {
                Text(extra, color = extraColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
            if (progress != null) {
                val p = if (progress.isNaN()) 0f else progress.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(area.tint)
                        .let { if (tag != null) it.testTag("${tag}_bar") else it },
                ) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p).clip(CircleShape).background(area.strong))
                }
            }
        }
    }
}
