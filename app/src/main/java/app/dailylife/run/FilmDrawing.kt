package app.dailylife.run

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.dailylife.core.train.Move
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.theme.InkMuted
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A man who does an exercise, as [FRAMES] pictures from the beginning to the end of it, in assets/man. The way against gravity is
 * the quick one. [arrow]: where the arrow stands, as a part of the picture.
 */
internal class Film(val name: String, val downFirst: Boolean, val arrow: Offset)

internal const val FRAMES = 25

/** Null for the exercises he does not do yet. */
internal fun film(m: Move): Film? = when (m) {
    Move.SQUAT, Move.WARM_SQUAT -> Film("squat", true, Offset(0.17f, 0.42f))
    Move.PUSH -> Film("push", true, Offset(0.42f, 0.1f))
    Move.BRIDGE -> Film("bridge", false, Offset(0.42f, 0.1f))
    else -> null
}

/** The pictures from [first] on. Empty when one of them can't be read or there is no room for them. */
internal fun Film.load(context: Context, first: Int = 0): List<ImageBitmap> = try {
    (first until FRAMES).map { i ->
        val picture = context.assets.open("man/$name-${i / 10}${i % 10}.webp").use(BitmapFactory::decodeStream) ?: return emptyList()
        picture.asImageBitmap()
    }
} catch (_: IOException) {
    emptyList()
} catch (_: OutOfMemoryError) {
    emptyList()
}

/** One time there and back in a few seconds: the way down slowly, a short stop, and up again. [instead]: when there are no pictures. */
@Composable
internal fun FilmDrawing(film: Film, slow: Boolean, moving: Boolean, modifier: Modifier = Modifier, instead: @Composable () -> Unit) {
    val still = LocalMotion.current.reduced
    val context = LocalContext.current
    var frames by remember(film.name, still) { mutableStateOf<List<ImageBitmap>?>(null) }
    LaunchedEffect(film.name, still) { frames = withContext(Dispatchers.IO) { film.load(context, if (still) FRAMES - 1 else 0) } }
    val pictures = frames
    if (pictures?.isEmpty() == true) return instead()
    val down = if (slow) 3200f else 1900f
    val up = 1000f
    val first = if (film.downFirst) down else up
    val second = if (film.downFirst) up else down
    val all = first + second + 2 * STOP
    val clock = if (moving && !still) {
        rememberInfiniteTransition(label = "man").animateFloat(0f, all, infiniteRepeatable(tween(all.toInt(), easing = LinearEasing), RepeatMode.Restart), label = "clock")
    } else remember(film.name) { mutableFloatStateOf(first + STOP / 2) }
    val arrow = InkMuted
    Canvas(modifier) {
        if (pictures == null) return@Canvas
        val ms = clock.value
        val part = when {
            ms < first -> FastOutSlowInEasing.transform(ms / first)
            ms < first + STOP -> 1f
            ms < first + STOP + second -> 1 - FastOutSlowInEasing.transform((ms - first - STOP) / second)
            else -> 0f
        }
        frame(pictures, part, film.arrow, film.downFirst == (ms <= first + STOP / 2), arrow)
    }
}

private const val STOP = 350f

/** The man at [part] of the way: the picture before that moment, and the next one over it as far as he has come. */
internal fun DrawScope.frame(pictures: List<ImageBitmap>, part: Float, arrow: Offset, down: Boolean, colour: Color) {
    val at = part.coerceIn(0f, 1f) * (pictures.size - 1)
    val i = at.toInt()
    val one = pictures[i]
    val s = minOf(size.width / one.width, size.height / one.height)
    val to = IntSize((one.width * s).toInt(), (one.height * s).toInt())
    val left = IntOffset(((size.width - to.width) / 2).toInt(), ((size.height - to.height) / 2).toInt())
    drawImage(one, dstOffset = left, dstSize = to, filterQuality = FilterQuality.Medium)
    if (at > i) drawImage(pictures[i + 1], dstOffset = left, dstSize = to, alpha = at - i, filterQuality = FilterQuality.Medium)
    val long = to.height * 0.15f
    val top = Offset(left.x + arrow.x * to.width, left.y + arrow.y * to.height)
    val low = top + Offset(0f, long)
    val tip = if (down) low else top
    val back = if (down) -1 else 1
    val wide = to.height * 0.016f
    drawLine(colour, top, low, wide, StrokeCap.Round)
    for (side in listOf(-1, 1)) drawLine(colour, tip, tip + Offset(long * 0.27f * side, long * 0.27f * back), wide, StrokeCap.Round)
}
