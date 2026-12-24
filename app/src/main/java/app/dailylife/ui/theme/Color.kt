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
val Surface: Color get() = pick(Color(0xFFFFFFFF), Color(0xFF1B1F28))
val SlateRail = Color(0xFF3B4A6B)
val SlateMuted = Color(0xFFC9D6E8)

/** Quiet track and divider grey. */
val ProgressTrack: Color get() = pick(Color(0xFFEEF2F5), Color(0xFF2B303B))

// New look A: page background and ink scale.
val Canvas: Color get() = pick(Color(0xFFF2F3F7), Color(0xFF0F1217))
val Ink: Color get() = pick(Color(0xFF14161C), Color(0xFFF1F3F7))
val InkSecondary: Color get() = pick(Color(0xFF6B7280), Color(0xFFA9B1BF))
val InkMuted: Color get() = pick(Color(0xFF9CA3AF), Color(0xFF7D8594))

/** The black of a main button or a chosen chip, with [OnHero] on it: in the dark it is a colour, as black would not be seen. */
val InkFill: Color get() = pick(Color(0xFF14161C), Color(0xFF4F46E5))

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
