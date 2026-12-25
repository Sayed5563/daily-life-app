package app.dailylife.ui.theme

import app.dailylife.save.rememberDesign
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.DelegatableNode
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.save.rememberCalm
import app.dailylife.ui.motion.MotionPrefs
import app.dailylife.ui.motion.rememberMotionPrefs
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.dailylife.core.settings.Lang
import app.dailylife.save.isDark

/** Draws nothing: the app's press feel is a small scale, not Android's grey ripple. */
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = object : Modifier.Node() {}
    override fun equals(other: Any?) = other === this
    override fun hashCode() = -1
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLifeTheme(lang: Lang, dark: Boolean = isDark(), content: @Composable () -> Unit) {
    // Before anything below reads a colour.
    if (darkColours != dark) darkColours = dark
    val chosen = rememberDesign()
    if (design != chosen) design = chosen
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Accent,
        onPrimary = OnAccent,
        secondary = Area.SLATE.fill,
        onSecondary = OnHero,
        secondaryContainer = Area.SLATE.tint,
        onSecondaryContainer = Ink,
        background = Canvas,
        onBackground = Ink,
        surface = Surface,
        onSurface = Ink,
        onSurfaceVariant = InkSecondary,
        outline = InkMuted,
        outlineVariant = Area.SLATE.tint,
    )
    val typography = remember(lang) { dailyLifeTypography(lang) }
    val direction = if (lang == Lang.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
    val phone = rememberMotionPrefs()
    val calm = rememberCalm()
    val motion = if (calm) remember { MotionPrefs(reduced = true) } else phone
    CompositionLocalProvider(LocalLayoutDirection provides direction, LocalMotion provides motion) {
        MaterialTheme(colorScheme = colors, typography = typography) {
            // No ripple anywhere (material components and plain clickables alike).
            CompositionLocalProvider(LocalRippleConfiguration provides null, LocalIndication provides NoIndication) {
                Box { content() }
            }
        }
    }
}
