package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The colours of a run that is going on. Stronger than the rest of the app on purpose: read at a glance, while moving, in full
 * sun. Every pair of words and ground here is at least 7 to 1.
 */
class Track private constructor(
    val ground: Color, val ink: Color, val quiet: Color, val tile: Color, val accent: Color, val onAccent: Color, val words: Color, val good: Color, val warn: Color, val light: Boolean,
) {
    companion object {
        val Sun = Track(
            Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF3A4252), Color(0xFFECEEF3), Color(0xFFF08A48), Color(0xFF1A0C02), Color(0xFF7A3208), Color(0xFF0B5230), Color(0xFF7A3E00), true,
        )
        val Dark = Track(
            Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFFC6CDD9), Color(0xFF1A202B), Color(0xFFFF9A5E), Color(0xFF1A0C02), Color(0xFFFFB98F), Color(0xFF7BE3A9), Color(0xFFFFD27A), false,
        )
    }
}
