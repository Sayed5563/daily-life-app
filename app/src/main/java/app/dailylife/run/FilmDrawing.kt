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

/** How the pictures follow each other. The way against gravity is the quick one. */
internal enum class Pace {
    /** Slowly down, quickly up. */
    DOWN,

    /** Quickly up, slowly down. */
    UP,

    /** There and back, both ways the same. */
    SWING,

    /** Round and round: after the last picture comes the first. */
    ROUND,

    /** Held. */
    STILL,
}

/**
 * A man who does an exercise, as [count] pictures from the beginning to the end of it, in assets/man. [arrow]: where the arrow stands,
 * as a part of the picture. [part]: how far he goes of the way.
 */
internal class Film(val name: String, val pace: Pace, val count: Int, val arrow: Offset? = null, val part: Float = 1f)

private fun at(x: Float, y: Float) = Offset(x, y)

/** Null for those of the gym that were never drawn. */
internal fun film(m: Move): Film? = when (m) {
    Move.WARM_MARCH -> Film("march", Pace.SWING, 25)
    Move.WARM_ARMS -> Film("arms", Pace.ROUND, 40)
    // Half squats: the same squat, only half way down.
    Move.WARM_SQUAT -> Film("squat", Pace.DOWN, 25, at(0.17f, 0.42f), 0.5f)
    Move.WARM_LUNGE -> Film("lunge", Pace.SWING, 25)
    Move.SQUAT -> Film("squat", Pace.DOWN, 25, at(0.17f, 0.42f))
    Move.SQUAT_ONE -> Film("squatone", Pace.DOWN, 25, at(0.17f, 0.2f))
    Move.PUSH_KNEES -> Film("pushknees", Pace.DOWN, 25, at(0.3f, 0.12f))
    Move.PUSH -> Film("push", Pace.DOWN, 25, at(0.42f, 0.1f))
    Move.PUSH_FEET, Move.GYM_PUSH -> Film("pushfeet", Pace.DOWN, 25, at(0.6f, 0.08f))
    Move.BRIDGE -> Film("bridge", Pace.UP, 25, at(0.42f, 0.1f))
    Move.BRIDGE_FAR -> Film("bridgefar", Pace.UP, 17, at(0.42f, 0.1f))
    Move.BRIDGE_ONE -> Film("bridgeone", Pace.UP, 19, at(0.42f, 0.1f))
    Move.BRIDGE_ONE_FAR -> Film("bridgeonefar", Pace.UP, 17, at(0.42f, 0.1f))
    Move.ROW -> Film("row", Pace.UP, 25)
    Move.ROW_FAR -> Film("rowfar", Pace.UP, 25)
    Move.CALF -> Film("calf", Pace.UP, 11, at(0.24f, 0.4f))
    Move.CALF_ONE -> Film("calfone", Pace.UP, 11, at(0.24f, 0.4f))
    Move.CALF_STEP -> Film("calfstep", Pace.UP, 13, at(0.24f, 0.4f))
    Move.CALF_BENT -> Film("calfbent", Pace.UP, 11, at(0.24f, 0.4f))
    Move.CALF_BENT_ONE -> Film("calfbentone", Pace.UP, 11, at(0.24f, 0.4f))
    Move.PLANK_KNEES -> Film("plankknees", Pace.STILL, 1)
    Move.PLANK -> Film("plank", Pace.STILL, 1)
    Move.PLANK_LEG -> Film("plankleg", Pace.UP, 11, at(0.2f, 0.18f))
    Move.SPLIT -> Film("split", Pace.DOWN, 25, at(0.2f, 0.25f))
    Move.SPLIT_CHAIR, Move.GYM_SPLIT, Move.GYM_SPLIT_DB -> Film("splitchair", Pace.DOWN, 25, at(0.25f, 0.12f))
    Move.PIKE -> Film("pike", Pace.DOWN, 25, at(0.78f, 0.25f))
    Move.PIKE_FEET -> Film("pikefeet", Pace.DOWN, 25, at(0.85f, 0.25f))
    Move.SNOW -> Film("snow", Pace.SWING, 31)
    Move.SNOW_BOTTLES -> Film("snowbottles", Pace.SWING, 31)
    Move.SIDE_KNEES -> Film("sideknees", Pace.STILL, 1)
    Move.SIDE -> Film("side", Pace.STILL, 1)
    Move.SIDE_LEG -> Film("sideleg", Pace.STILL, 1)
    Move.GYM_ROW_HIGH, Move.GYM_ROW, Move.GYM_ONE_ROW, Move.GYM_HINGE -> null
}

/** The last picture he comes to. */
private val Film.end: Int get() = ((count - 1) * part).toInt()

/** The pictures; only the last one when it is [still]. Empty when one of them can't be read or there is no room for them. */
internal fun Film.load(context: Context, still: Boolean = false): List<ImageBitmap> = try {
    (if (still) end..end else 0..end).map { i ->
        val picture = context.assets.open("man/$name-${i / 10}${i % 10}.webp").use(BitmapFactory::decodeStream) ?: return emptyList()
        picture.asImageBitmap()
    }
} catch (_: IOException) {
    emptyList()
} catch (_: OutOfMemoryError) {
    emptyList()
}

/** Where he is at one moment of his time: how far, and whether the arrow points down. */
internal class Times(private val pace: Pace, slow: Boolean) {
    private val down = if (slow) 3200f else 1900f
    private val first = when (pace) {
        Pace.DOWN -> down
        Pace.UP -> UP
        Pace.SWING -> if (slow) 2600f else 1300f
        Pace.ROUND, Pace.STILL -> 2600f
    }
    private val second = when (pace) {
        Pace.DOWN -> UP
        Pace.UP -> down
        else -> first
    }
    private val stop = if (pace == Pace.SWING) 100f else STOP
    val all = if (pace == Pace.ROUND) first else first + second + 2 * stop

    /** When he has gone all the way: this is shown when nothing moves. */
    val end = if (pace == Pace.ROUND) 0f else first + stop / 2

    fun part(ms: Float) = when {
        pace == Pace.ROUND -> ms / first
        ms < first -> FastOutSlowInEasing.transform(ms / first)
        ms < first + stop -> 1f
        ms < first + stop + second -> 1 - FastOutSlowInEasing.transform((ms - first - stop) / second)
        else -> 0f
    }
    fun down(ms: Float) = (pace == Pace.DOWN) == (ms <= end)
}

/** One time there and back in a few seconds. [instead]: when there are no pictures. */
@Composable
internal fun FilmDrawing(film: Film, slow: Boolean, moving: Boolean, modifier: Modifier = Modifier, instead: @Composable () -> Unit) {
    val still = LocalMotion.current.reduced
    val context = LocalContext.current
    var frames by remember(film.name, film.part, still) { mutableStateOf<List<ImageBitmap>?>(null) }
    LaunchedEffect(film.name, film.part, still) { frames = withContext(Dispatchers.IO) { film.load(context, still) } }
    val pictures = frames
    if (pictures?.isEmpty() == true) return instead()
    val times = remember(film.pace, slow) { Times(film.pace, slow) }
    val clock = if (moving && !still && film.pace != Pace.STILL) {
        rememberInfiniteTransition(label = "man").animateFloat(0f, times.all, infiniteRepeatable(tween(times.all.toInt(), easing = LinearEasing), RepeatMode.Restart), label = "clock")
    } else remember(film.name, film.pace, slow) { mutableFloatStateOf(times.end) }
    val arrow = InkMuted
    Canvas(modifier) {
        if (pictures == null) return@Canvas
        val ms = clock.value
        frame(pictures, times.part(ms), film.arrow, times.down(ms), arrow, film.pace == Pace.ROUND)
    }
}

private const val UP = 1000f
private const val STOP = 350f

/** The man at [part] of the way: the picture before that moment, and the next one over it as far as he has come. */
internal fun DrawScope.frame(pictures: List<ImageBitmap>, part: Float, arrow: Offset?, down: Boolean, colour: Color, round: Boolean = false) {
    val at = part.coerceIn(0f, 1f) * (if (round) pictures.size else pictures.size - 1)
    val i = at.toInt()
    val one = pictures[i % pictures.size]
    val s = minOf(size.width / one.width, size.height / one.height)
    val to = IntSize((one.width * s).toInt(), (one.height * s).toInt())
    val left = IntOffset(((size.width - to.width) / 2).toInt(), ((size.height - to.height) / 2).toInt())
    drawImage(one, dstOffset = left, dstSize = to, filterQuality = FilterQuality.Medium)
    if (at > i) drawImage(pictures[(i + 1) % pictures.size], dstOffset = left, dstSize = to, alpha = at - i, filterQuality = FilterQuality.Medium)
    if (arrow == null) return
    val long = to.height * 0.15f
    val top = Offset(left.x + arrow.x * to.width, left.y + arrow.y * to.height)
    val low = top + Offset(0f, long)
    val tip = if (down) low else top
    val back = if (down) -1 else 1
    val wide = to.height * 0.016f
    drawLine(colour, top, low, wide, StrokeCap.Round)
    for (side in listOf(-1, 1)) drawLine(colour, tip, tip + Offset(long * 0.27f * side, long * 0.27f * back), wide, StrokeCap.Round)
}
