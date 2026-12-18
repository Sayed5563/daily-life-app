package app.dailylife.lock

import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.buttonFeel
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.lock.NightLock
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Night
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.SlateRail
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private val FieldBg = Color(0xFF252B3D)
private val FieldHint = Color(0xFF5D6880)

/**
 * The deliberate unlock (Subframe page 3b): a breathing timer, then the sentence to type.
 * [secondsLeft] counts the wait down to 0; [breath] is a 0..1 phase that drives the ring.
 */
@Composable
fun UnlockScreen(
    appLabel: String,
    unlocksLeft: Int,
    secondsLeft: Int,
    breath: Float,
    sentence: String,
    typed: String,
    wrong: Boolean,
    canSubmit: Boolean,
    onTyped: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    onReadInstead: () -> Unit,
) {
    Column(Modifier.appearIn(0, rise = false).fillMaxSize().background(Night).systemBarsPadding().testTag("lock_unlock_screen")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                FeatherX, stringResource(R.string.lock_close), tint = SlateMuted,
                modifier = Modifier.tap(onClose, focusShape = CircleShape).size(28.dp).clip(CircleShape).padding(3.dp).testTag("lock_close"),
            )
            Text(
                unlocksLeftText(unlocksLeft), style = MaterialTheme.typography.labelMedium, color = SlateMuted,
                modifier = Modifier.testTag("lock_unlocks_left"),
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            val phase = 1f + 0.04f * sin(2 * PI.toFloat() * breath)
            Box(
                Modifier.size(176.dp).scale(phase).border(6.dp, SlateRail, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.size(144.dp).clip(CircleShape).background(Slate),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        String.format(Locale.getDefault(), "%d:%02d", secondsLeft / 60, secondsLeft % 60),
                        style = MaterialTheme.typography.displaySmall, color = Color.White,
                        modifier = Modifier.testTag("lock_timer"),
                    )
                    Text(stringResource(R.string.lock_wait_breathe), style = MaterialTheme.typography.bodySmall, color = NightText)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.lock_wait_title), style = MaterialTheme.typography.headlineSmall,
                    color = Color.White, textAlign = TextAlign.Center,
                )
                Text(
                    pluralStringResource(
                        R.plurals.lock_wait_body, NightLock.UNLOCK_MINUTES.toInt(), NightLock.UNLOCK_MINUTES.toInt(), appLabel,
                    ),
                    style = MaterialTheme.typography.bodyMedium, color = NightText, textAlign = TextAlign.Center,
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.lock_type_prompt, sentence),
                style = MaterialTheme.typography.labelLarge, color = NightText, modifier = Modifier.testTag("lock_sentence"),
            )
            OutlinedTextField(
                value = typed, onValueChange = onTyped, enabled = canSubmit, singleLine = true,
                placeholder = {
                    Text(stringResource(if (canSubmit) R.string.lock_field_ready else R.string.lock_field_waiting))
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, disabledTextColor = Color.White,
                    focusedContainerColor = FieldBg, unfocusedContainerColor = FieldBg, disabledContainerColor = FieldBg,
                    focusedBorderColor = Sand, unfocusedBorderColor = SlateRail, disabledBorderColor = SlateRail,
                    focusedPlaceholderColor = FieldHint, unfocusedPlaceholderColor = FieldHint, disabledPlaceholderColor = FieldHint,
                    cursorColor = Sand,
                ),
                modifier = Modifier.fillMaxWidth().testTag("lock_input"),
            )
            if (wrong) {
                Text(
                    stringResource(R.string.lock_wrong), style = MaterialTheme.typography.bodySmall, color = Sand,
                    modifier = Modifier.testTag("lock_wrong"),
                )
            }
            val source = remember { MutableInteractionSource() }
            Button(
                onClick = onSubmit, enabled = canSubmit, interactionSource = source,
                modifier = Modifier.buttonFeel(source, canSubmit).fillMaxWidth().testTag("lock_submit"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Slate, contentColor = Color.White,
                    disabledContainerColor = FieldBg, disabledContentColor = FieldHint,
                ),
            ) { Text(stringResource(R.string.lock_submit)) }
        }
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 40.dp)) {
            ReadInsteadButton(stringResource(R.string.lock_never_mind), onReadInstead, "lock_read")
        }
    }
}
