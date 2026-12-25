package app.dailylife.wake

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeTask
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Wall
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft

/**
 * The wake-up task: every round has to be right before [onSolved]. It has its own number keys, because the phone's
 * keyboard may not be there on the lock screen, and is not there before the first unlock.
 */
@Composable
internal fun WakeTaskPanel(
    extras: WakeExtras, onSolved: () -> Unit, onBack: () -> Unit, accent: Color = OnHero, onWrong: () -> Unit = {},
    newTask: (WakeExtras) -> WakeTask? = { WakeTask.next(it.task, it.level) },
) {
    var round by rememberSaveable { mutableIntStateOf(1) }
    var wrong by remember(round) { mutableStateOf(false) }
    val task = remember(round, extras.task, extras.level) { newTask(extras) }
    val done: () -> Unit = {
        wrong = false
        if (round >= extras.rounds) onSolved() else round += 1
    }
    val says = { bad: Boolean -> wrong = bad; if (bad) onWrong() }
    Column(Modifier.fillMaxWidth().testTag("wake_task"), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(
                when (task) {
                    is WakeTask.Maths -> R.string.wake_do_maths
                    is WakeTask.Code -> R.string.wake_do_code
                    else -> R.string.wake_do_order
                },
            ) + if (extras.rounds > 1) "  ($round/${extras.rounds})" else "",
            style = MaterialTheme.typography.titleMedium, color = OnHeroMuted, textAlign = TextAlign.Center,
        )
        // Sums and number keys run from left to right in Arabic too.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            when (task) {
                is WakeTask.Maths -> Typed(round, task.question, task.answer.toString(), accent, done, says)
                is WakeTask.Code -> Typed(round, task.code.toList().joinToString(" "), task.code, accent, done, says)
                is WakeTask.Order -> InOrder(round, task, done, says)
                null -> Unit
            }
        }
        Text(
            if (wrong) stringResource(R.string.wake_wrong) else "", style = MaterialTheme.typography.titleMedium, color = OnHero,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("wake_wrong"),
        )
        Text(
            stringResource(R.string.setup_back), style = MaterialTheme.typography.titleMedium, color = OnHeroMuted,
            modifier = Modifier.tap(onBack, role = Role.Button).padding(horizontal = 24.dp, vertical = 12.dp).testTag("wake_task_back"),
        )
    }
}

@Composable
private fun Typed(round: Int, question: String, answer: String, accent: Color, onRight: () -> Unit, onWrong: (Boolean) -> Unit) {
    var typed by remember(round) { mutableStateOf("") }
    Text(question, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 48.sp), color = OnHero, modifier = Modifier.testTag("wake_question"))
    Text(
        typed.ifEmpty { "–" }, style = MaterialTheme.typography.headlineLarge, color = OnHero, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(Rounded).background(OnHeroSoft).padding(8.dp).testTag("wake_typed"),
    )
    val add = { digit: Int -> onWrong(false); if (typed.length < MAX_DIGITS) typed += digit }
    val remove = stringResource(R.string.wake_key_delete)
    listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
        Keys { row.forEach { n -> Key("$n", "wake_key_$n", Modifier.weight(1f)) { add(n) } } }
    }
    Keys {
        Key("⌫", "wake_key_delete", Modifier.weight(1f).semantics { contentDescription = remove }) { typed = typed.dropLast(1) }
        Key("0", "wake_key_0", Modifier.weight(1f)) { add(0) }
        Key(stringResource(R.string.wake_key_ok), "wake_key_ok", Modifier.weight(1f), accent, Wall.OnStop) {
            if (typed == answer) onRight() else if (typed.isNotEmpty()) { typed = ""; onWrong(true) }
        }
    }
}

@Composable
private fun InOrder(round: Int, task: WakeTask.Order, onRight: () -> Unit, onWrong: (Boolean) -> Unit) {
    var pressed by remember(round) { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("wake_question")) {
        task.target.forEachIndexed { i, n ->
            Text(
                "$n", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = if (i < pressed) Wall.OnStop else OnHero,
                modifier = Modifier.clip(Rounded).background(if (i < pressed) OnHero else OnHeroSoft).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
    task.layout.chunked(3).forEach { row ->
        Keys {
            row.forEach { n ->
                Key("$n", "wake_key_$n", Modifier.weight(1f)) {
                    if (n == task.target[pressed]) {
                        onWrong(false)
                        if (pressed + 1 == task.target.size) onRight() else pressed++
                    } else {
                        pressed = 0
                        onWrong(true)
                    }
                }
            }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Keys(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable
private fun Key(text: String, tag: String, modifier: Modifier, fill: Color = OnHeroSoft, content: Color = OnHero, onClick: () -> Unit) {
    Box(
        modifier.tap(onClick, haptic = true, role = Role.Button, focusShape = Rounded).clip(Rounded).background(fill).heightIn(min = 60.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = content) }
}

private val Rounded = RoundedCornerShape(20.dp)
private const val MAX_DIGITS = 6
