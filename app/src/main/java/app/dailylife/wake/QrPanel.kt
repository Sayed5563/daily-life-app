package app.dailylife.wake

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.wake.QR_ALONE
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import java.time.Duration
import kotlinx.coroutines.delay

/** What shows the camera; tests put their own here. */
internal var qrCamera: @Composable (onCode: (String) -> Unit, onFail: () -> Unit) -> Unit = { code, fail -> QrCamera(Modifier.widthIn(max = 260.dp), code, fail) }

/**
 * Scan a code to stop the alarm: [saved], or any code when none was saved. After [QR_ALONE] there is always another way:
 * by itself when the camera cannot be used, and with a button when it can.
 */
@Composable
internal fun QrPanel(saved: String?, openFor: () -> Duration, onSolved: () -> Unit, onOther: () -> Unit, onBack: () -> Unit, onWrong: () -> Unit) {
    val context = LocalContext.current
    var broken by remember { mutableStateOf(!cameraAllowed(context)) }
    var wrong by remember { mutableStateOf<String?>(null) }
    var left by remember { mutableStateOf(left(openFor)) }
    LaunchedEffect(Unit) { while (left > 0) { delay(250); left = left(openFor) } }
    val other by rememberUpdatedState(onOther)
    LaunchedEffect(broken, left <= 0) { if (broken && left <= 0) other() }
    Column(Modifier.fillMaxWidth().testTag("wake_qr"), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(if (broken) R.string.wake_qr_broken else if (saved == null) R.string.wake_do_qr_any else R.string.wake_do_qr),
            style = MaterialTheme.typography.titleLarge, color = OnHero, textAlign = TextAlign.Center, modifier = Modifier.testTag("wake_qr_say"),
        )
        if (!broken) qrCamera({ code ->
            if (saved == null || code.trim() == saved.trim()) onSolved() else if (wrong != code) { wrong = code; onWrong() }
        }) { broken = true }
        Text(
            if (wrong != null) stringResource(R.string.wake_qr_wrong) else "", style = MaterialTheme.typography.titleMedium, color = OnHero, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("wake_wrong"),
        )
        if (left > 0) Text(
            stringResource(R.string.wake_qr_wait, clock(Duration.ofSeconds(left))), style = MaterialTheme.typography.titleMedium, color = OnHeroMuted, textAlign = TextAlign.Center,
            modifier = Modifier.testTag("wake_qr_wait"),
        ) else PrimaryPill(stringResource(R.string.wake_qr_other), onOther, Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("wake_qr_other"))
        Text(
            stringResource(R.string.setup_back), style = MaterialTheme.typography.titleMedium, color = OnHeroMuted,
            modifier = Modifier.tap(onBack, role = Role.Button).padding(horizontal = 24.dp, vertical = 12.dp).testTag("wake_task_back"),
        )
    }
}

/** Whole seconds until there is another task; none when even that cannot be worked out. */
private fun left(openFor: () -> Duration): Long =
    runCatching { ((QR_ALONE - openFor()).toMillis() + 999) / 1000 }.getOrDefault(0).coerceIn(0, QR_ALONE.seconds)
