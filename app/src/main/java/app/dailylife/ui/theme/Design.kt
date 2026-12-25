package app.dailylife.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp

/**
 * The app's one colour. [light] and [dark] are what is chosen or on, with [on] standing on it; [fill] carries white words;
 * [soft], [words] and [deep] are the quiet fill in light, and the words and the quiet fill in dark.
 */
enum class Paint(val light: Color, val dark: Color, val on: Color, val fill: Color, val soft: Color, val words: Color, val deep: Color) {
    ORANGE(Color(0xFFF08A48), Color(0xFFFF9A5E), Color(0xFF2A1406), Color(0xFFA8480F), Color(0xFFFCE9DD), Color(0xFFFFAA75), Color(0xFF33231B)),
    GOLD(Color(0xFFE0A526), Color(0xFFFFC94D), Color(0xFF2A1D02), Color(0xFF7A5200), Color(0xFFFBF0D4), Color(0xFFFFD57A), Color(0xFF33290F)),
    GREEN(Color(0xFF35B37A), Color(0xFF5FD6A0), Color(0xFF042315), Color(0xFF0B6B45), Color(0xFFDDF5EA), Color(0xFF86E3B8), Color(0xFF143226)),
    TEAL(Color(0xFF26AEB8), Color(0xFF56D3DB), Color(0xFF03262A), Color(0xFF0A6470), Color(0xFFDAF3F5), Color(0xFF86E0E6), Color(0xFF123337)),
    BLUE(Color(0xFF6BA0F8), Color(0xFF82B1FF), Color(0xFF061A3D), Color(0xFF1D4FA8), Color(0xFFE3ECFE), Color(0xFFA3C5FF), Color(0xFF1B2A47)),
    PURPLE(Color(0xFFA58EF5), Color(0xFFB7A3FF), Color(0xFF180D3D), Color(0xFF5B3CB8), Color(0xFFECE7FE), Color(0xFFC8B8FF), Color(0xFF2A2347)),
    ROSE(Color(0xFFEE7C98), Color(0xFFFF8FA8), Color(0xFF2A0810), Color(0xFFA61E4D), Color(0xFFFCE4EA), Color(0xFFFFA8BC), Color(0xFF3A1A23)),
    GRAPHITE(Color(0xFF98A3B6), Color(0xFFB4BECE), Color(0xFF10151D), Color(0xFF3C4759), Color(0xFFE7EAF0), Color(0xFFC7D0DE), Color(0xFF262D3A)),
    ;

    /** The colour it runs into on a big card of two colours. */
    internal val next: Paint get() = when (this) {
        ORANGE -> ROSE; GOLD -> ORANGE; GREEN -> TEAL; TEAL -> BLUE; BLUE -> PURPLE; PURPLE -> ROSE; ROSE -> PURPLE; GRAPHITE -> BLUE
    }
}

/** What is behind the cards. */
enum class Backdrop {
    /** Its light follows the time of day. */
    TIME, GLOW, PLAIN, TINTED, PURE
}

/** How a big coloured card is filled. */
enum class BigCard { ONE, SHADE, TWO }

enum class Edges { ROUND, SOFT, STRAIGHT }

/** What the user made of the app's look. The first of each is how the app comes. */
data class Design(val paint: Paint = Paint.ORANGE, val backdrop: Backdrop = Backdrop.TIME, val big: BigCard = BigCard.ONE, val edges: Edges = Edges.ROUND)

/** Set by [DailyLifeTheme], like [darkColours]: whatever reads a colour or a shape follows it by itself. */
internal var design by mutableStateOf(Design())

/** The fill of a big card in the colour of [area]. White words stand on every part of it. */
fun bigFill(area: Area): Brush = when (design.big) {
    BigCard.ONE -> SolidColor(area.fill)
    BigCard.SHADE -> Brush.linearGradient(listOf(area.fill, lerp(area.fill, Color.Black, 0.5f)), Offset.Zero, Offset.Infinite)
    BigCard.TWO -> Brush.linearGradient(listOf(area.fill, if (area == Area.PRAYER) design.paint.next.fill else lerp(area.fill, design.paint.fill, 0.6f)), Offset.Zero, Offset.Infinite)
}
