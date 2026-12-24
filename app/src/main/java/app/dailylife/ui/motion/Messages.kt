package app.dailylife.ui.motion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkFill
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A message with an optional action, such as "Deleted" with "Undo". */
class Message(
    val text: String, val actionLabel: String? = null, val onAction: (suspend () -> Unit)? = null,
    /** Messages with the same key that arrive while one is showing share one action: nothing is ever left without its Undo. */
    val mergeKey: String? = null,
)

/**
 * The app's one message host. It keeps the current message; [MessageHostView] draws it. The action runs in [scope]
 * (not in a screen), so Undo still works if the person has already left the screen that showed the message.
 */
class MessageHost(private val scope: CoroutineScope) {
    var current by mutableStateOf<Message?>(null)
        private set

    fun show(message: Message) {
        val old = current
        val oldAction = old?.onAction
        val newAction = message.onAction
        // A second delete while the first Undo is still showing: one Undo puts back both, newest first, so each lands
        // in the place it was deleted from.
        current = if (old != null && message.mergeKey != null && old.mergeKey == message.mergeKey && oldAction != null && newAction != null) {
            Message(message.text, message.actionLabel, { newAction(); oldAction() }, message.mergeKey)
        } else {
            message
        }
    }

    fun show(text: String, actionLabel: String? = null, mergeKey: String? = null, onAction: (suspend () -> Unit)? = null) =
        show(Message(text, actionLabel, onAction, mergeKey))

    fun dismiss(message: Message) { if (current === message) current = null }

    fun act(message: Message) {
        val action = message.onAction ?: return
        dismiss(message)
        scope.launch { action() }
    }
}

/** Screens outside the app shell (and tests that draw no host) get a host that nothing draws. */
val LocalMessages = compositionLocalOf { MessageHost(CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

@Composable
fun rememberMessageHost(): MessageHost {
    val scope = rememberCoroutineScope()
    return remember(scope) { MessageHost(scope) }
}

/** Slides up and fades; goes after [Motion.MESSAGE_MS], or at once when its action is taken. */
@Composable
fun MessageHostView(host: MessageHost, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val message = host.current
    // Keep the last message on screen while it fades out.
    var shown by remember { mutableStateOf<Message?>(null) }
    if (message != null) shown = message
    LaunchedEffect(message) {
        if (message != null) {
            delay(Motion.MESSAGE_MS)
            host.dismiss(message)
        }
    }
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = message != null,
            enter = slideInVertically(tween(motion.screen, easing = Motion.EaseOut)) { it / 2 } + fadeIn(tween(motion.screen, easing = Motion.EaseOut)),
            exit = slideOutVertically(tween(motion.quick, easing = Motion.EaseOut)) { it / 2 } + fadeOut(tween(motion.quick, easing = Motion.EaseOut)),
        ) {
            val m = shown
            if (m != null) Row(
                Modifier.clip(CircleShape).background(InkFill).padding(start = 20.dp, end = 8.dp).testTag("message"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(m.text, style = MaterialTheme.typography.bodyMedium, color = OnHero, modifier = Modifier.padding(vertical = 14.dp))
                if (m.actionLabel != null) Text(
                    m.actionLabel, style = MaterialTheme.typography.labelLarge, color = Area.AMBER.tint,
                    modifier = Modifier.tap({ host.act(m) }, focusShape = CircleShape).clip(CircleShape)
                        .padding(horizontal = 12.dp, vertical = 14.dp).testTag("message_action"),
                )
            }
        }
    }
}
