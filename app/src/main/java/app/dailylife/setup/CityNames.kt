package app.dailylife.setup

import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.data.SettingsStore
import kotlinx.coroutines.flow.first

private val ArabicLetters = Regex("[\\u0600-\\u06FF]")

/** True when [text] is written the way [lang] is; numbers alone (a rounded position) suit both. */
internal fun looksLike(text: String, lang: Lang): Boolean = when {
    text.none { it.isLetter() } -> true
    lang == Lang.AR -> ArabicLetters.containsMatchIn(text)
    else -> !ArabicLetters.containsMatchIn(text)
}

/**
 * Makes sure the saved city has its name in both languages, so switching never leaves the old one on screen.
 * A name the phone cannot give now (offline) is asked for again at the next start.
 */
suspend fun fillCityNames(settings: SettingsStore, finder: LocationFinder) {
    val place: Place = settings.settings.first().place ?: return
    val found = Lang.entries.filter { it !in place.names }.mapNotNull { lang ->
        val name = if (looksLike(place.name, lang)) place.name else finder.nameIn(place, lang)?.takeIf { looksLike(it, lang) }
        name?.let { lang to it }
    }
    if (found.isEmpty()) return
    settings.update { s ->
        val now = s.place
        // The city may have been changed while the lookup ran.
        if (now == null || now.coordinates != place.coordinates || now.name != place.name) s else s.copy(place = now.copy(names = now.names + found))
    }
}
