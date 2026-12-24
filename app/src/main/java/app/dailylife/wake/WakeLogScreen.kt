package app.dailylife.wake

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary

/** The alarm clock's log, newest first, and a button to send it on. */
@Composable
fun WakeLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lines = remember { WakeLog.read(context) }
    SettingsPage(stringResource(R.string.wake_log), "wake_log", onBack) {
        Text(stringResource(R.string.wake_log_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        PrimaryPill(
            stringResource(R.string.wake_log_send),
            {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.takeLast(SENT).joinToString("\n"))
                runCatching { context.startActivity(Intent.createChooser(send, null)) }
            },
            Modifier.fillMaxWidth().testTag("wake_log_send"), enabled = lines.isNotEmpty(),
        )
        Column(Modifier.padding(bottom = 24.dp).testTag("wake_log_lines"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lines.takeLast(SENT).asReversed().forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Ink) }
        }
    }
}

private const val SENT = 200
