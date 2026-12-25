package app.dailylife.save

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Light, dark, or whatever the phone is. Kept in a small file of its own, so the first picture is already in the right colours. */
enum class Look { PHONE, LIGHT, DARK }

internal const val LOOK = "look"
internal val Context.lookPrefs: SharedPreferences get() = applicationContext.getSharedPreferences("look", Context.MODE_PRIVATE)

/** The choice while the app runs; null until it is first read. */
private var chosen by mutableStateOf<Look?>(null)

/** "Less motion", on top of the phone's own setting. */
private var calmChosen by mutableStateOf<Boolean?>(null)
private const val CALM = "calm"

internal fun Context.saveCalm(on: Boolean) {
    lookPrefs.edit().putBoolean(CALM, on).apply()
    calmChosen = on
}

@Composable
internal fun rememberCalm(): Boolean {
    val context = LocalContext.current
    val saved = remember { runCatching { context.lookPrefs.getBoolean(CALM, false) }.getOrDefault(false) }
    return calmChosen ?: saved
}

internal fun Context.saveLook(look: Look) {
    lookPrefs.edit().putString(LOOK, look.name).apply()
    chosen = look
}

@Composable
internal fun rememberLook(): Look {
    val context = LocalContext.current
    // Read before the first unlock too (the alarm rings then): the file cannot be opened yet, and the phone's look is used.
    val saved = remember { runCatching { context.lookPrefs.getString(LOOK, null) }.getOrNull()?.let { name -> Look.entries.firstOrNull { it.name == name } } }
    return chosen ?: saved ?: Look.PHONE
}

@Composable
internal fun isDark(): Boolean = when (rememberLook()) {
    Look.PHONE -> isSystemInDarkTheme()
    Look.LIGHT -> false
    Look.DARK -> true
}
