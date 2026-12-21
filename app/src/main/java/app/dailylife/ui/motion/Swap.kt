package app.dailylife.ui.motion

import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset

/**
 * One text giving way to another in the same place: the old slides out towards the start, the new in from the end.
 * Only a new [key] slides; the same thing in another language just changes its words.
 */
@Composable
fun SwapText(key: Any?, text: String, content: @Composable (String) -> Unit) {
    val motion = LocalMotion.current
    AnimatedContent(
        key to text, label = "swapText", contentKey = { it.first },
        transitionSpec = {
            val slide = tween<IntOffset>(motion.screen, easing = Motion.EaseOut)
            (slideIntoContainer(SlideDirection.Start, slide) + fadeIn(motion.tween(Motion.SCREEN)))
                .togetherWith(slideOutOfContainer(SlideDirection.Start, slide) + fadeOut(motion.tween(Motion.QUICK)))
                .using(SizeTransform { _, _ -> motion.tween(Motion.SCREEN) })
        },
    ) { content(it.second) }
}

/** A short label that rolls up for a bigger [value] and down for a smaller one. */
@Composable
fun RollingLabel(value: Int, content: @Composable (Int) -> Unit) {
    val motion = LocalMotion.current
    AnimatedContent(
        value, label = "rollingLabel",
        transitionSpec = {
            val slide = tween<IntOffset>(motion.quick, easing = Motion.EaseOut)
            val up = targetState > initialState
            (slideInVertically(slide) { if (up) it / 2 else -it / 2 } + fadeIn(motion.tween(Motion.QUICK)))
                .togetherWith(slideOutVertically(slide) { if (up) -it / 2 else it / 2 } + fadeOut(motion.tween(Motion.QUICK)))
                .using(SizeTransform(clip = false) { _, _ -> motion.tween(Motion.QUICK) })
        },
    ) { content(it) }
}

/** Two buttons sharing one place: the labels cross-fade while the width grows or shrinks to fit. */
@Composable
fun SwapButton(on: Boolean, content: @Composable (Boolean) -> Unit) {
    val motion = LocalMotion.current
    AnimatedContent(
        on, label = "swapButton",
        transitionSpec = {
            fadeIn(motion.tween(Motion.SCREEN)) togetherWith fadeOut(motion.tween(Motion.QUICK)) using
                SizeTransform(clip = false) { _, _ -> motion.tween(Motion.SCREEN) }
        },
    ) { content(it) }
}
