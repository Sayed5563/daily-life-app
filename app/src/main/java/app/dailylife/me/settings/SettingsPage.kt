package app.dailylife.me.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherChevronLeft
import app.dailylife.ui.theme.Ground
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.TextPrimary

/** The frame every settings screen shares: a back arrow, a title and a scrolling body. */
@Composable
internal fun SettingsPage(title: String, tag: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ground).statusBarsPadding().testTag(tag)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier.tap(onBack, focusShape = CircleShape).size(48.dp).clip(CircleShape).testTag("back"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FeatherChevronLeft, contentDescription = stringResource(R.string.setup_back), tint = TextPrimary)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.Screen, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.Section),
        ) { content() }
    }
}
