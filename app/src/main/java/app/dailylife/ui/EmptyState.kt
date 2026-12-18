package app.dailylife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary

/**
 * A calm empty list: a soft icon in a tinted circle, one friendly line, one hint, and an optional text-button action.
 * The action's tag is [actionTag], "[tag]_action" by default.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    action: String? = null,
    tag: String = "empty_state",
    actionTag: String = "${tag}_action",
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 24.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(TabSelected), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Slate, modifier = Modifier.size(24.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, textAlign = TextAlign.Center)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center)
        if (action != null) Text(
            action, style = MaterialTheme.typography.labelLarge, color = Slate,
            modifier = Modifier.tap(onAction, focusShape = CircleShape).clip(CircleShape).padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(actionTag),
        )
    }
}
