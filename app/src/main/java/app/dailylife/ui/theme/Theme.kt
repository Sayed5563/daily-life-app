package app.dailylife.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.dailylife.core.settings.Lang

@Composable
fun DailyLifeTheme(lang: Lang, content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = Slate,
        onPrimary = Surface,
        secondary = Sand,
        tertiary = Dusk,
        background = Ground,
        onBackground = TextPrimary,
        surface = Surface,
        onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary,
        outline = Border,
    )
    val typography = remember(lang) { dailyLifeTypography(lang) }
    val direction = if (lang == Lang.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = colors, typography = typography) {
            Box { content() }
        }
    }
}
