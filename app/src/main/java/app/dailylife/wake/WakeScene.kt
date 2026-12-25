package app.dailylife.wake

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroMuted
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.Wall
import app.dailylife.ui.theme.thin
import java.time.LocalTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun WakeAccent.color(): Color = when (this) {
    WakeAccent.AMBER -> Wall.Amber
    WakeAccent.BLUE -> Wall.Blue
    WakeAccent.PURPLE -> Wall.Purple
    WakeAccent.GREEN -> Wall.Green
}

/** The user's photo, or null for as long as it is not there: then the sunrise is. */
@Composable
internal fun rememberWakePhoto(settings: WakeSettings, look: WakeLook, again: Int = 0): Bitmap? {
    if (look.wall != WakeWallpaper.PHOTO) return null
    val photo by produceState<Bitmap?>(null, again) { value = withContext(Dispatchers.IO) { settings.loadPhoto() } }
    return photo
}

/** The wallpaper behind a ringing alarm. Drawn, not loaded, except for the user's own photo, so there is always one. */
@Composable
internal fun WakeBackdrop(look: WakeLook, photo: Bitmap?, modifier: Modifier = Modifier, rises: Boolean = false, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val up = remember { Animatable(if (rises && !motion.reduced) 0f else 1f) }
    LaunchedEffect(Unit) { up.animateTo(1f, tween(if (motion.reduced) 0 else 2_600)) }
    val wall = if (look.wall == WakeWallpaper.PHOTO && photo == null) WakeWallpaper.SUNRISE else look.wall
    Box(modifier.background(Wall.Room).drawBehind { wallpaper(wall, up.value) }) {
        if (wall == WakeWallpaper.PHOTO && photo != null) {
            Image(photo.asImageBitmap(), null, Modifier.matchParentSize().testTag("wake_photo"), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Wall.Shade))
        }
        content()
    }
}

private fun DrawScope.wallpaper(wall: WakeWallpaper, up: Float) {
    fun lines(colours: List<Color>) = drawRect(Brush.verticalGradient(colours))
    fun light(colour: Color, x: Float, y: Float, r: Float, strength: Float) {
        val centre = Offset(size.width * x, size.height * y)
        drawRect(Brush.radialGradient(listOf(colour.copy(alpha = strength), colour.copy(alpha = 0f)), centre, size.height * r))
    }
    when (wall) {
        WakeWallpaper.SUNRISE, WakeWallpaper.PHOTO -> sunrise(up)
        WakeWallpaper.INK -> lines(Wall.Ink)
        WakeWallpaper.DAWN -> lines(Wall.Dawn)
        WakeWallpaper.EMBER -> lines(Wall.Ember)
        WakeWallpaper.BLOOM -> lines(Wall.Bloom)
        WakeWallpaper.FOREST -> lines(Wall.Forest)
        WakeWallpaper.TIDE -> lines(Wall.Tide)
        WakeWallpaper.AURORA -> { light(Wall.AuroraGreen, 0.2f, 0.12f, 0.5f, 0.45f); light(Wall.AuroraBlue, 0.85f, 0.3f, 0.5f, 0.4f); light(Wall.AuroraPink, 0.4f, 0.55f, 0.4f, 0.22f) }
        WakeWallpaper.NEBULA -> { light(Wall.NebulaViolet, 0.75f, 0.2f, 0.55f, 0.5f); light(Wall.NebulaRose, 0.15f, 0.45f, 0.45f, 0.35f) }
    }
}

/** The sun behind the time, coming up from below the edge of the world. */
private fun DrawScope.sunrise(up: Float) {
    val r = minOf(size.width * 0.55f, size.height * 0.28f) * 0.5f
    val centre = Offset(size.width / 2, size.height * (0.34f + 0.16f * (1f - up)))
    val far = size.height * 0.62f
    val sky = Wall.Sun
    drawRect(
        Brush.radialGradient(
            0f to sky[1].copy(alpha = 0.55f * up), 0.22f to sky[2].copy(alpha = 0.42f * up), 0.5f to sky[3].copy(alpha = 0.5f), 0.8f to sky[4].copy(alpha = 0.6f), 1f to Wall.Room.copy(alpha = 0f),
            center = centre, radius = far,
        ),
    )
    drawCircle(
        Brush.verticalGradient(0f to sky[0].copy(alpha = 0.95f * up), 0.45f to sky[1].copy(alpha = 0.75f * up), 1f to sky[2].copy(alpha = 0f), startY = centre.y - r, endY = centre.y + r),
        r, centre,
    )
}

/** The time in the chosen clock style. Its size is in dp: it fits however large the phone's text is. */
@Composable
internal fun WakeFace(time: LocalTime, look: WakeLook, size: Dp = 122.dp) {
    val h = if (look.hour24) time.hour else (time.hour + 11) % 12 + 1
    val digits = if (look.hour24) "%02d:%02d".format(Locale.ROOT, h, time.minute) else "%d:%02d".format(Locale.ROOT, h, time.minute)
    val accent = look.tint.color()
    val density = LocalDensity.current
    val spoken = Modifier.testTag("wake_clock")
    @Composable
    fun Digits(at: Dp, weight: Int, family: FontFamily? = null, colour: Color = OnHero) {
        val base = MaterialTheme.typography.thin(10, weight)
        val style = with(density) { base.copy(fontSize = at.toSp(), lineHeight = (at * 1.1f).toSp()) }
        Text(digits, style = if (family == null) style else style.copy(fontFamily = family, fontWeight = FontWeight.Bold), color = colour, maxLines = 1, softWrap = false, modifier = spoken)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(size * 0.1f)) {
            if (look.face == WakeClock.ROUND) Round(time, accent, size * 1.9f)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (look.face) {
                    WakeClock.THIN -> Digits(size, 200)
                    WakeClock.BOLD -> Digits(size * 0.92f, 700)
                    WakeClock.DIGITAL -> Digits(size * 0.8f, 700, FontFamily.Monospace, accent)
                    WakeClock.ROUND -> Digits(size * 0.3f, 400, colour = OnHeroMuted)
                }
                if (!look.hour24) Text(
                    if (time.hour < 12) stringAm() else stringPm(), style = with(density) { MaterialTheme.typography.thin(10, 400).copy(fontSize = (size * 0.2f).toSp(), lineHeight = (size * 0.3f).toSp()) },
                    color = OnHeroMuted, modifier = Modifier.padding(bottom = if (look.face == WakeClock.ROUND) 2.dp else size * 0.14f),
                )
            }
        }
    }
}

@Composable
private fun stringAm() = androidx.compose.ui.res.stringResource(app.dailylife.R.string.wake_am)

@Composable
private fun stringPm() = androidx.compose.ui.res.stringResource(app.dailylife.R.string.wake_pm)

@Composable
private fun Round(time: LocalTime, accent: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = Offset(this.size.width / 2, this.size.height / 2)
        fun at(turn: Float, far: Float) = Offset(c.x + r * far * sin(turn * 2 * PI).toFloat(), c.y - r * far * cos(turn * 2 * PI).toFloat())
        drawCircle(OnHeroSoft, r, c)
        for (i in 0 until 60) {
            val hour = i % 5 == 0
            drawLine(if (hour) OnHero else OnHeroMuted.copy(alpha = 0.4f), at(i / 60f, if (hour) 0.84f else 0.9f), at(i / 60f, 0.95f), (if (hour) 3.dp else 1.dp).toPx(), StrokeCap.Round)
        }
        drawLine(OnHero, c, at((time.hour % 12 + time.minute / 60f) / 12f, 0.5f), 7.dp.toPx(), StrokeCap.Round)
        drawLine(OnHero, c, at(time.minute / 60f, 0.76f), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(accent, 7.dp.toPx(), c)
    }
}
