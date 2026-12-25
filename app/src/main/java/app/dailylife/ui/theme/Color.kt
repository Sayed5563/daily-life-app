package app.dailylife.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Set by [DailyLifeTheme]. Whatever reads a colour below, in a composition or while drawing, follows it by itself. */
internal var darkColours by mutableStateOf(false)

private fun pick(light: Color, dark: Color) = if (darkColours) dark else light

val Slate = Color(0xFF2E3A55)
val Night = Color(0xFF1F2433)
val Sand = Color(0xFFE8DCC4)
val Dusk = Color(0xFFC98A6B)
val TextPrimary = Color(0xFF1A1D22)

// Night screens and shared surfaces (the night screens keep these).
val Surface: Color get() = pick(Color(0xFFFFFFFF), Color(0xFF141923))

/** A tile inside a card, and the track of a row of choices. */
val Inset: Color get() = pick(Color(0xFFF0F1F5), Color(0xFF1D2430))
val SlateRail = Color(0xFF3B4A6B)
val SlateMuted = Color(0xFFC9D6E8)

/** Quiet track and divider grey. */
val ProgressTrack: Color get() = pick(Color(0xFFE4E6EC), Color(0xFF262E3B))

// The Nightstand look: a quiet room, and one warm light.
val Canvas: Color get() = pick(Color(0xFFF1F2F6), Color(0xFF0A0D14))
val Ink: Color get() = pick(Color(0xFF151922), Color(0xFFF0F2F7))
val InkSecondary: Color get() = pick(Color(0xFF5F6878), Color(0xFF98A2B3))
val InkMuted: Color get() = pick(Color(0xFF8A92A0), Color(0xFF7D8594))

/** The warm light: what is chosen or on, and the main button. [OnAccent] is what stands on it. */
val Accent: Color get() = pick(Color(0xFFF08A48), Color(0xFFFF9A5E))
val OnAccent = Color(0xFF2A1406)

/** The warm light as words and icons, and as a quiet fill behind them. */
val AccentText: Color get() = pick(Color(0xFFA8480F), Color(0xFFFFAA75))
val AccentSoft: Color get() = pick(Color(0xFFFCE9DD), Color(0xFF33231B))

/** The light at the top of a page. */
val Glow: Color get() = pick(Color(0x33F08A48), Color(0x2BFF9254))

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
