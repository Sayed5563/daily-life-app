package app.dailylife.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import app.dailylife.core.settings.Feature

/** What the user took off the screen. */
val LocalHidden = staticCompositionLocalOf { emptySet<Feature>() }

@Composable
@ReadOnlyComposable
fun shows(f: Feature): Boolean = f !in LocalHidden.current
