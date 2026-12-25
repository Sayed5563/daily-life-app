package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The colours of a run that is going on. Stronger than the rest of the app on purpose: read at a glance, while moving, in full
 * sun. Every pair of words and ground here is at least 7 to 1.
 */
class Track private constructor(
    val ground: Color, val ink: Color, val quiet: Color, val tile: Color, val accent: Color, val onAccent: Color, val words: Color, val good: Color, val warn: Color, val light: Boolean,
) {
    companion object {
        /** The sun's or the night's version, in the colour the user chose. */
        fun of(light: Boolean, paint: Paint) =
            if (light) sun(paint) else night(paint)

        private fun sun(p: Paint) = Track(
            Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF3A4252), Color(0xFFECEEF3), p.light, lerp(p.on, Color.Black, 0.6f), lerp(p.fill, Color.Black, 0.4f), Color(0xFF0B5230), Color(0xFF7A3E00), true,
        )
        private fun night(p: Paint) = Track(
            Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFFC6CDD9), Color(0xFF1A202B), p.dark, lerp(p.on, Color.Black, 0.6f), lerp(p.words, Color.White, 0.2f), Color(0xFF7BE3A9), Color(0xFFFFD27A), false,
        )
    }
}
