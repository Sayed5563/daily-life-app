package app.dailylife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.dailylife.ui.theme.Area

/** An icon in a round tinted circle. */
@Composable
fun IconCircle(icon: ImageVector, area: Area, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(area.tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = area.strong, modifier = Modifier.size(size * 0.5f))
    }
}
