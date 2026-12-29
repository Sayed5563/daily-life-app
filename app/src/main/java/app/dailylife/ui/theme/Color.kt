package app.dailylife.ui.theme

import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.dailylife.core.day.Light
import app.dailylife.core.day.skyAt
import java.time.ZonedDateTime

/** Set by [DailyLifeTheme]. Whatever reads a colour below, in a composition or while drawing, follows it by itself. */
internal var darkColours by mutableStateOf(false)

internal fun pick(light: Color, dark: Color) = if (darkColours) dark else light

val Slate = Color(0xFF2E3A55)
val Night = Color(0xFF1F2433)
val Sand = Color(0xFFE8DCC4)
val Dusk = Color(0xFFC98A6B)
val TextPrimary = Color(0xFF1A1D22)

// Night screens and shared surfaces (the night screens keep these).
val Surface: Color get() = if (design.backdrop == Backdrop.PURE) pick(Color(0xFFF3F4F7), Color(0xFF12151B)) else pick(Color(0xFFFFFFFF), Color(0xFF141923))

/** A tile inside a card, and the track of a row of choices. */
val Inset: Color get() = if (design.backdrop == Backdrop.PURE) pick(Color(0xFFE6E8ED), Color(0xFF1F242D)) else pick(Color(0xFFF0F1F5), Color(0xFF1D2430))
val SlateRail = Color(0xFF3B4A6B)
val SlateMuted = Color(0xFFC9D6E8)

/** Quiet track and divider grey. */
val ProgressTrack: Color get() = pick(Color(0xFFE4E6EC), Color(0xFF262E3B))

// The Nightstand look: a quiet room, and one warm light.
val Canvas: Color get() = when (design.backdrop) {
    Backdrop.TIME, Backdrop.GLOW, Backdrop.PLAIN -> pick(Color(0xFFF1F2F6), Color(0xFF0A0D14))
    Backdrop.TINTED -> pick(lerp(Color(0xFFF1F2F6), design.paint.light, 0.11f), lerp(Color(0xFF0A0D14), design.paint.fill, 0.16f))
    Backdrop.PURE -> pick(Color(0xFFFFFFFF), Color(0xFF000000))
}
val Ink: Color get() = pick(Color(0xFF151922), Color(0xFFF0F2F7))
val InkSecondary: Color get() = pick(Color(0xFF5F6878), Color(0xFF98A2B3))
val InkMuted: Color get() = pick(Color(0xFF8A92A0), Color(0xFF7D8594))

/** The warm light: what is chosen or on, and the main button. [OnAccent] is what stands on it. */
val Accent: Color get() = pick(design.paint.light, design.paint.dark)
val OnAccent: Color get() = design.paint.on

/** The warm light as words and icons, and as a quiet fill behind them. */
val AccentText: Color get() = pick(design.paint.fill, design.paint.words)
val AccentSoft: Color get() = pick(design.paint.soft, design.paint.deep)

/** The light at the top of a page. */
val Glow: Color get() = when (design.backdrop) {
    Backdrop.GLOW -> pick(design.paint.light.copy(alpha = 0.2f), design.paint.dark.copy(alpha = 0.17f))
    Backdrop.TIME -> sky.run { lerp(from.color, to.color, at) }
    else -> Color.Transparent
}

/** The light outside now; kept up to date by [FollowTheSky], and only ever read while drawing. */
internal var sky by mutableStateOf(skyAt(ZonedDateTime.now(), null))

private val Light.color: Color get() = when (this) {
    Light.NIGHT -> pick(Color(0x335F6BD8), Color(0x3D4C5BD0))
    Light.DAWN -> pick(Color(0x47F29A8C), Color(0x33F29A8C))
    Light.DAY -> pick(Color(0x476FB4F5), Color(0x2B6FB4F5))
    Light.DUSK -> pick(Color(0x4DEE8A4E), Color(0x38E8794F))
}

/** Done, or all is well. */
val Good: Color get() = pick(Color(0xFF1B7F4B), Color(0xFF5CCB8F))

/** A short message at the bottom of the page, with [OnHero] on it. */
val InkFill: Color get() = pick(Color(0xFF151922), Color(0xFF2A3240))

/** Content on a hero card, and the translucent fill of a secondary pill on one. */
val OnHero = Color.White
val OnHeroSoft = Color.White.copy(alpha = 0.2f)

/** The faintest white on a hero card: days still to come in the programme strip. */
val OnHeroFaint = Color.White.copy(alpha = 0.1f)

/** Secondary text on a hero card: white, softened for hierarchy but still readable on the area fill. */
val OnHeroMuted = Color.White.copy(alpha = 0.85f)

/** Stroke colour of the built-in line icons; every use tints it, so only its opacity matters. */
val IconStroke = Color(0xFF000000)

/** Quiz answers: right (green) and wrong (red) as the border/fill, the soft background and the text on it. */
val QuizRight: Color get() = pick(Color(0xFF16A34A), Color(0xFF22C55E))
val QuizRightTint: Color get() = pick(Color(0xFFDCFCE7), Color(0xFF133322))
val QuizRightText: Color get() = pick(Color(0xFF14532D), Color(0xFFBBF7D0))
val QuizWrong: Color get() = pick(Color(0xFFDC2626), Color(0xFFF87171))
val QuizWrongTint: Color get() = pick(Color(0xFFFEE2E2), Color(0xFF3F1A1D))
val QuizWrongText: Color get() = pick(Color(0xFF991B1B), Color(0xFFFECACA))

/** The part of a segmented progress bar still to come. */
val SegmentTrack: Color get() = pick(Color(0xFFD1D5DB), Color(0xFF3A404D))

/** A Learn lesson that cannot be opened yet. */
val LockedRow: Color get() = pick(Color(0xFFE5E7EB), Color(0xFF262B36))
