package app.dailylife.ui.theme

import androidx.compose.ui.graphics.Color

val Slate = Color(0xFF2E3A55)
val Night = Color(0xFF1F2433)
val Sand = Color(0xFFE8DCC4)
val Dusk = Color(0xFFC98A6B)
val TextPrimary = Color(0xFF1A1D22)

// Night screens and shared surfaces (the night screens keep these).
val Surface = Color(0xFFFFFFFF)
val SlateRail = Color(0xFF3B4A6B)
val SlateMuted = Color(0xFFC9D6E8)

/** Quiet track and divider grey. */
val ProgressTrack = Color(0xFFEEF2F5)

// New look A: page background and ink scale.
val Canvas = Color(0xFFF2F3F7)
val Ink = Color(0xFF14161C)
val InkSecondary = Color(0xFF6B7280)
val InkMuted = Color(0xFF9CA3AF)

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
val QuizRight = Color(0xFF16A34A)
val QuizRightTint = Color(0xFFDCFCE7)
val QuizRightText = Color(0xFF14532D)
val QuizWrong = Color(0xFFDC2626)
val QuizWrongTint = Color(0xFFFEE2E2)
val QuizWrongText = Color(0xFF991B1B)

/** The part of a segmented progress bar still to come. */
val SegmentTrack = Color(0xFFD1D5DB)

/** A Learn lesson that cannot be opened yet. */
val LockedRow = Color(0xFFE5E7EB)
