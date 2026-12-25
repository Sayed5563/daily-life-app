package app.dailylife.save

import app.dailylife.ui.theme.Paint
import app.dailylife.ui.theme.Edges
import app.dailylife.ui.theme.Design
import app.dailylife.ui.theme.BigCard
import app.dailylife.ui.theme.Backdrop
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

/** The colours and shapes the user chose; null until they are first read. */
private var designChosen by mutableStateOf<Design?>(null)

private inline fun <reified T : Enum<T>> one(name: String?, or: T): T = enumValues<T>().firstOrNull { it.name == name } ?: or

/** A name this version does not know becomes the first choice. */
internal fun designOf(names: Map<String, String>) = Design(
    one(names["paint"], Paint.ORANGE), one(names["backdrop"], Backdrop.TIME), one(names["big"], BigCard.ONE), one(names["edges"], Edges.ROUND),
)

internal fun Design.names() = mapOf("paint" to paint.name, "backdrop" to backdrop.name, "big" to big.name, "edges" to edges.name)

internal fun Context.savedDesign(): Design = runCatching {
    lookPrefs.run {
        val names = Design().names().mapValues { (k, v) -> getString(k, v)!! }
        // Before there was a light that follows the day, the still one was how the app came: whoever kept that gets the new one.
        designOf(if (names["backdrop"] == Backdrop.GLOW.name && !getBoolean(TIME_KNOWN, false)) names + ("backdrop" to Backdrop.TIME.name) else names)
    }
}.getOrDefault(Design())

private const val TIME_KNOWN = "backdrop_time_known"

internal fun Context.saveDesign(d: Design) {
    lookPrefs.edit().apply { d.names().forEach { (k, v) -> putString(k, v) }; putBoolean(TIME_KNOWN, true) }.apply()
    designChosen = d
}

@Composable
internal fun rememberDesign(): Design {
    val context = LocalContext.current
    val saved = remember { context.savedDesign() }
    return designChosen ?: saved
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
