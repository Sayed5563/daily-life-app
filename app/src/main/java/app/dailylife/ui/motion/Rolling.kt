package app.dailylife.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection

private const val ROLL = 220

/**
 * A number or clock in which only the digits that changed roll: up when a digit grows, down when it shrinks.
 * Digits are written left to right in every language. TalkBack and tests read it as one text.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    // Arabic-Indic digits have different widths in the Arabic font; one cell width keeps the clock still.
    val cell = if (text.any { it in '٠'..'٩' }) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        remember(style, density) { with(density) { ('٠'..'٩').maxOf { measurer.measure(it.toString(), style).size.width }.toDp() } }
    } else {
        null
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
            text.forEachIndexed { i, c ->
                // Counted from the end, so the seconds stay the seconds when the hours lose a digit.
                key(text.length - i) {
                    if (c.isDigit()) RollingDigit(c, style, color, if (cell != null) Modifier.width(cell) else Modifier)
                    else Text(c.toString(), style = style, color = color, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun RollingDigit(digit: Char, style: TextStyle, color: Color, modifier: Modifier) {
    val motion = LocalMotion.current
    Box(modifier, contentAlignment = Alignment.Center) {
        AnimatedContent(
            digit, contentAlignment = Alignment.Center, label = "digit",
            transitionSpec = {
                val spec = tween<androidx.compose.ui.unit.IntOffset>(motion.ms(ROLL), easing = Motion.EaseOut)
                val fade = tween<Float>(motion.ms(ROLL), easing = Motion.EaseOut)
                val up = targetState.digitToInt() > initialState.digitToInt()
                (slideInVertically(spec) { if (up) it / 2 else -it / 2 } + fadeIn(fade))
                    .togetherWith(slideOutVertically(spec) { if (up) -it / 2 else it / 2 } + fadeOut(fade))
                    .using(SizeTransform(clip = false) { _, _ -> tween(motion.ms(ROLL), easing = Motion.EaseOut) })
            },
        ) { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
    }
}
