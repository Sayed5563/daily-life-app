package app.dailylife.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.LocaleListCompat
import app.dailylife.R
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

val Lang.locale: Locale get() = Locale.forLanguageTag(if (this == Lang.AR) "ar" else "en")

/** The language a configuration's strings come from. */
val Configuration.lang: Lang get() = if (locales[0].language == "ar") Lang.AR else Lang.EN

/** Tells the phone the app's language, so notifications, dialogs and the next start agree with what is on screen. */
fun setAppLanguage(lang: Lang) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.create(lang.locale))

/** The same context with its strings in [lang]: for notifications and the widget, which have no screen to follow. */
fun Context.inLanguage(lang: Lang): Context =
    createConfigurationContext(Configuration(resources.configuration).apply { setLocale(lang.locale); setLayoutDirection(lang.locale) })

/**
 * The app's language, held as state so a switch never restarts the activity. [chosen] changes on the tap (the pill follows
 * it at once); [shown] is what the strings, fonts and direction use, and follows a moment later under a short cross-fade.
 */
@Stable
class AppLanguage(initial: Lang) {
    var chosen by mutableStateOf(initial)
        private set
    var shown by mutableStateOf(initial)
        internal set

    fun choose(lang: Lang) { chosen = lang }

    /** The language was changed outside the app (the phone's per-app language setting). */
    fun follow(lang: Lang) {
        chosen = lang
        shown = lang
    }
}

/** Null outside the app shell (single-screen tests, the block and Time's-up screens). */
val LocalAppLanguage = compositionLocalOf<AppLanguage?> { null }

/** Switches the language from any screen: through the app state, or straight to the phone where there is none. */
@Composable
fun rememberLanguageSwitch(): (Lang) -> Unit {
    val language = LocalAppLanguage.current
    return remember(language) { { lang -> if (language != null) language.choose(lang) else setAppLanguage(lang) } }
}

/**
 * Provides the strings of [AppLanguage.shown] to [content] and cross-fades between languages: a picture of the old screen
 * fades out over the new one. The screens themselves stay where they are, with their scroll positions and state.
 */
@Composable
fun LanguageHost(language: AppLanguage, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val outer = LocalConfiguration.current
    val lang = language.shown
    // A wrapper, not a new context: the activity stays reachable through it (permission requests, dialogs).
    val context = remember(base, outer, lang) {
        ContextThemeWrapper(base, R.style.Theme_DailyLife).apply {
            // fontScale 0 means "not overridden": the phone's text size still applies.
            applyOverrideConfiguration(Configuration().apply { fontScale = 0f; setLocale(lang.locale); setLayoutDirection(lang.locale) })
        }
    }
    CompositionLocalProvider(
        LocalContext provides context, LocalConfiguration provides context.resources.configuration, LocalAppLanguage provides language,
        content = content,
    )
}

/** Runs the switch and draws the fading picture. Sits inside the theme, around everything on screen. */
@Composable
fun LanguageCrossfade(language: AppLanguage, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val layer = rememberGraphicsLayer()
    var capturing by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(language, language.chosen) {
        val target = language.chosen
        try {
            if (target != language.shown) {
                if (!motion.reduced) {
                    capturing = true
                    // The first frame is about to be drawn, the second has it recorded.
                    withFrameNanos { }
                    withFrameNanos { }
                    val picture = withTimeoutOrNull(CAPTURE_MS) {
                        try {
                            layer.toImageBitmap()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null // No picture: the switch still happens, only without the fade.
                        }
                    }
                    capturing = false
                    old = picture
                    fade.snapTo(if (picture != null) 1f else 0f)
                }
                Locale.setDefault(target.locale)
                language.shown = target
                withFrameNanos { }
            }
            fade.animateTo(0f, tween(motion.ms(FADE_MS), easing = Motion.EaseOut))
            old = null
        } finally {
            capturing = false
        }
    }

    Box(
        Modifier.fillMaxSize().drawWithContent {
            val picture = old
            if (capturing) {
                layer.record {
                    this@drawWithContent.drawContent()
                    if (picture != null) drawImage(picture, alpha = fade.value)
                }
                drawLayer(layer)
            } else {
                drawContent()
                if (picture != null) drawImage(picture, alpha = fade.value)
            }
        },
    ) { content() }
}

private const val FADE_MS = 220
private const val CAPTURE_MS = 150L
