package app.dailylife.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.cardTitle

/**
 * A calm empty list: an icon in a round tinted circle ([area] colours), one friendly line, one hint, and an optional
 * tinted pill action. The action's tag is [actionTag], "[tag]_action" by default.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    action: String? = null,
    tag: String = "empty_state",
    actionTag: String = "${tag}_action",
    area: Area = Area.SLATE,
    onAction: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 24.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconCircle(icon, area, 56.dp)
        Text(title, style = MaterialTheme.typography.cardTitle, color = Ink, textAlign = TextAlign.Center)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, textAlign = TextAlign.Center)
        if (action != null) SecondaryPill(action, area, onAction, Modifier.padding(top = 4.dp).testTag(actionTag))
    }
}
