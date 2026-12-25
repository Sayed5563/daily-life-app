package app.dailylife.wake

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.dailylife.R
import app.dailylife.core.wake.QuietHours
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeEntry
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeOutcome
import app.dailylife.core.wake.WakeProfile
import app.dailylife.core.wake.WakeRules
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The sounds inside the app. An alarm keeps the [id]; no id is the app's own alarm sound. */
enum class WakeTone(val id: String, val raw: Int, val label: Int) {
    PIANO("tone:soft-piano", R.raw.tone_soft_piano, R.string.tone_soft_piano),
    BELLS("tone:calm-bells", R.raw.tone_calm_bells, R.string.tone_calm_bells),
    RAIN("tone:rain", R.raw.tone_rain, R.string.tone_rain),
    CLASSIC("tone:classic-alarm", R.raw.tone_classic, R.string.tone_classic),
    BEEPS("tone:beeps", R.raw.tone_beeps, R.string.tone_beeps),
    RISING("tone:rising-tone", R.raw.tone_rising, R.string.tone_rising),
    CARTOON("tone:cartoon", R.raw.tone_cartoon, R.string.tone_cartoon),
    DIGITAL("tone:digital", R.raw.tone_digital, R.string.tone_digital),
    BRIGHT("tone:bright-bells", R.raw.tone_bright_bells, R.string.tone_bright_bells);

    companion object {
        fun of(id: String?): WakeTone? = entries.firstOrNull { it.id == id }
    }
}

enum class WakeWallpaper { SUNRISE, INK, DAWN, EMBER, BLOOM, FOREST, TIDE, AURORA, NEBULA, PHOTO }
enum class WakeAccent { AMBER, BLUE, PURPLE, GREEN }
enum class WakeClock { THIN, BOLD, DIGITAL, ROUND }

/** How the ringing screen looks. */
@Serializable
data class WakeLook(
    val wallpaper: String = WakeWallpaper.SUNRISE.name,
    val accent: String = WakeAccent.AMBER.name,
    val clock: String = WakeClock.THIN.name,
    /** 13:05 instead of 1:05. */
    val hour24: Boolean = true,
    /** Off when the QR task is hidden: an alarm that has it asks a sum instead. */
    val qr: Boolean = true,
) {
    val wall get() = WakeWallpaper.entries.firstOrNull { it.name == wallpaper } ?: WakeWallpaper.SUNRISE
    val tint get() = WakeAccent.entries.firstOrNull { it.name == accent } ?: WakeAccent.AMBER
    val face get() = WakeClock.entries.firstOrNull { it.name == clock } ?: WakeClock.THIN
}

/** What a new alarm starts with. */
data class WakeDefaults(val snoozeMinutes: Int = WakeAlarm.SNOOZE_DEFAULT, val extras: WakeExtras = WakeExtras())

@Serializable
internal data class WakeProfileDto(val id: String, val name: String, val alarms: List<Int> = emptyList())

@Serializable
internal data class WakeRulesDto(
    val quiet: Boolean = false, val from: Int = 22 * 60, val to: Int = 7 * 60, val important: Boolean = true,
    val profiles: List<WakeProfileDto> = emptyList(), val active: String? = null,
) {
    fun toRules() = WakeRules(QuietHours(quiet, clock(from), clock(to), important), profiles.map { WakeProfile(it.id, it.name, it.alarms.toSet()) }, active)
}

private fun clock(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)

internal fun WakeRules.toDto() = WakeRulesDto(
    quiet.on, quiet.from.hour * 60 + quiet.from.minute, quiet.to.hour * 60 + quiet.to.minute, quiet.importantRings,
    profiles.map { WakeProfileDto(it.id, it.name, it.alarms.sorted()) }, activeProfile,
)

@Serializable
internal data class WakeEntryDto(
    val at: Long, val name: String = "", val category: String = "", val outcome: String, val snoozes: Int = 0, val task: Boolean = false,
    val wrong: Int = 0, val timer: Boolean = false, val end: Long? = null,
) {
    fun toEntry(): WakeEntry? {
        return WakeEntry(
            Instant.ofEpochMilli(at), name, WakeCategory.entries.firstOrNull { it.name == category } ?: WakeCategory.PERSONAL,
            WakeOutcome.entries.firstOrNull { it.name == outcome } ?: return null, snoozes, task, wrong, timer, end?.let(Instant::ofEpochMilli),
        )
    }
}

internal fun WakeEntry.toDto() = WakeEntryDto(at.toEpochMilli(), name, category.name, outcome.name, snoozes, task, wrong, timer, end?.toEpochMilli())

/**
 * What belongs to the alarm clock besides the alarms: the rules that may skip one, its history, and how it looks. Like the
 * alarms it is kept where the phone can read it before the first unlock. Whatever cannot be read is as if it was never set,
 * and rules that were never set skip nothing.
 */
class WakeSettings(context: Context) {
    private val safe = context.applicationContext.createDeviceProtectedStorageContext()
    private val prefs = safe.getSharedPreferences("wake_settings", Context.MODE_PRIVATE)
    private val past = safe.getSharedPreferences("wake_history", Context.MODE_PRIVATE)

    private val rulesState = MutableStateFlow(read(RULES, WakeRules()) { json.decodeFromString(WakeRulesDto.serializer(), it).toRules() })
    /** Changed only through [WakeAlarms.setRules], which arms the alarms again. */
    val rules: StateFlow<WakeRules> = rulesState.asStateFlow()

    private val lookState = MutableStateFlow(read(LOOK, WakeLook()) { json.decodeFromString(WakeLook.serializer(), it) })
    val look: StateFlow<WakeLook> = lookState.asStateFlow()

    private val defaultsState = MutableStateFlow(
        WakeDefaults(prefs.getInt(SNOOZE, WakeAlarm.SNOOZE_DEFAULT).coerceIn(WakeAlarm.SnoozeRange), read(EXTRAS, WakeExtras(), ::wakeExtras)),
    )
    val defaults: StateFlow<WakeDefaults> = defaultsState.asStateFlow()

    private val historyState = MutableStateFlow(
        runCatching { json.decodeFromString(ENTRIES, past.getString(HISTORY, null)!!).mapNotNull { it.toEntry() } }.getOrDefault(emptyList()),
    )
    /** Newest first. */
    val history: StateFlow<List<WakeEntry>> = historyState.asStateFlow()

    internal fun setRules(rules: WakeRules) {
        prefs.edit().putString(RULES, json.encodeToString(WakeRulesDto.serializer(), rules.toDto())).commit()
        rulesState.value = rules
    }

    init { hour24 = lookState.value.hour24 }

    fun setLook(look: WakeLook) {
        hour24 = look.hour24
        prefs.edit().putString(LOOK, json.encodeToString(WakeLook.serializer(), look)).apply()
        lookState.value = look
    }

    fun setDefaults(d: WakeDefaults) {
        prefs.edit().putInt(SNOOZE, d.snoozeMinutes).putString(EXTRAS, d.extras.toJson()).apply()
        defaultsState.value = d
    }

    /** Never throws: writing down what happened must not get in the way of the alarm. */
    @Synchronized
    fun record(entries: List<WakeEntry>) {
        if (entries.isEmpty()) return
        runCatching { keep((historyState.value + entries).distinct()) }
    }

    fun clearHistory() = keep(emptyList())

    private fun keep(all: List<WakeEntry>) {
        val list = all.sortedByDescending { it.at }.take(MAX_ENTRIES)
        past.edit().putString(HISTORY, json.encodeToString(ENTRIES, list.map { it.toDto() })).commit()
        historyState.value = list
    }

    // ---- the user's own photo behind the ringing screen

    internal val photo = File(safe.filesDir, "wake_photo.jpg")

    /** Keeps a smaller copy of a picture; false when it is none. */
    fun savePhoto(open: () -> InputStream?): Boolean = runCatching {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()!!.use { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (minOf(size.outWidth, size.outHeight) / (inSampleSize * 2) >= PHOTO_SIDE) inSampleSize *= 2
        }
        val picture = open()!!.use { BitmapFactory.decodeStream(it, null, options) }!!
        val new = File(photo.path + ".new")
        new.outputStream().use { check(picture.compress(Bitmap.CompressFormat.JPEG, 88, it)); it.fd.sync() }
        check(new.renameTo(photo))
    }.isSuccess

    /** Null for whatever reason it cannot be shown; then a built-in picture takes its place. */
    fun loadPhoto(): Bitmap? = try {
        if (photo.isFile) BitmapFactory.decodeFile(photo.path) else null
    } catch (e: Throwable) {
        null
    }

    private fun <T> read(key: String, default: T, parse: (String) -> T): T =
        runCatching { prefs.getString(key, null)?.let(parse) }.getOrNull() ?: default

    private companion object {
        const val RULES = "rules"
        const val LOOK = "look"
        const val SNOOZE = "default_snooze"
        const val EXTRAS = "default_extras"
        const val HISTORY = "entries"
        const val MAX_ENTRIES = 500
        const val PHOTO_SIDE = 1080
        val ENTRIES = ListSerializer(WakeEntryDto.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
