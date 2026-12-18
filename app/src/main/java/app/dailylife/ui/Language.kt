package app.dailylife.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.dailylife.core.settings.Lang

/** Switches the per-app language; the activity is recreated and strings, fonts and direction follow. */
fun setAppLanguage(lang: Lang) {
    val tag = when (lang) {
        Lang.EN -> "en"
        Lang.AR -> "ar"
    }
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
}
