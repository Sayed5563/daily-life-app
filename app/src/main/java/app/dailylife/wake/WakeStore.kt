package app.dailylife.wake

import android.content.Context
import android.util.Log
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeLevel
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.core.wake.WakeVibration
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Names instead of enums: a value this version does not know becomes the default instead of losing the alarm. */
@Serializable
internal data class WakeExtrasDto(
    val sound: String? = null,
    val volume: Int = 100,
    val fadeSeconds: Int = 0,
    val vibration: String = "",
    val preMinutes: Int = 0,
    val after: String? = null,
    val task: String = "",
    val level: String = "",
    val rounds: Int = 1,
    val preSound: String? = null,
    val preVolume: Int = WakeExtras.PRE_VOLUME,
    val afterVolume: Int? = null,
    val afterMust: Boolean = false,
    val ringMinutes: Int = WakeExtras.RING_MINUTES,
    val qr: String? = null,
) {
    fun toExtras() = WakeExtras(
        sound, volume, fadeSeconds, WakeVibration.entries.firstOrNull { it.name == vibration } ?: WakeVibration.NORMAL, preMinutes, after,
        WakeTaskKind.entries.firstOrNull { it.name == task } ?: WakeTaskKind.NONE,
        WakeLevel.entries.firstOrNull { it.name == level } ?: WakeLevel.EASY, rounds, preSound, preVolume, afterVolume, afterMust, ringMinutes, qr,
    ).sane()
}

internal fun WakeExtras.toDto() =
    WakeExtrasDto(
        sound, volume, fadeSeconds, vibration.name, preMinutes, after, task.name, level.name, rounds, preSound, preVolume, afterVolume, afterMust, ringMinutes, qr,
    )

@Serializable
internal data class WakeAlarmDto(
    val id: Int,
    val minute: Int,
    val name: String = "",
    val days: List<Int> = emptyList(),
    val on: Boolean = true,
    val snoozeMinutes: Int = WakeAlarm.SNOOZE_DEFAULT,
    val doneUntil: Long = 0,
    val snoozedUntil: Long? = null,
    val ringing: Long? = null,
    val extras: WakeExtrasDto = WakeExtrasDto(),
    val snoozes: Int = 0,
    val important: Boolean = false,
    val category: String = "",
    val at: Long? = null,
) {
    fun toAlarm() = WakeAlarm(
        id, LocalTime.of(minute / 60, minute % 60), name, days.map(DayOfWeek::of).toSet(), on, snoozeMinutes,
        Instant.ofEpochMilli(doneUntil), snoozedUntil?.let(Instant::ofEpochMilli), ringing?.let(Instant::ofEpochMilli), extras.toExtras(), snoozes,
        important, WakeCategory.entries.firstOrNull { it.name == category } ?: WakeCategory.PERSONAL, at?.let(Instant::ofEpochMilli),
    )
}

internal fun WakeAlarm.toDto() = WakeAlarmDto(
    id, time.hour * 60 + time.minute, name, days.map { it.value }.sorted(), on, snoozeMinutes,
    doneUntil.toEpochMilli(), snoozedUntil?.toEpochMilli(), ringing?.toEpochMilli(), extras.toDto(), snoozes,
    important, category.name, at?.toEpochMilli(),
)

private val lenient = Json { ignoreUnknownKeys = true }

internal fun WakeExtras.toJson(): String = Json.encodeToString(WakeExtrasDto.serializer(), toDto())

internal fun wakeExtras(json: String): WakeExtras = lenient.decodeFromString(WakeExtrasDto.serializer(), json).toExtras()

/**
 * The alarms, in storage the phone can read before the first unlock. This is the only copy. One entry per alarm, so a
 * damaged one cannot take the others with it; every write is on disk before it returns.
 */
class WakeStore(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun all(): List<WakeAlarm> = prefs.all.mapNotNull { (key, value) ->
        if (!key.startsWith(ALARM)) return@mapNotNull null
        runCatching { json.decodeFromString(WakeAlarmDto.serializer(), value as String).toAlarm() }
            .onFailure { Log.e("WakeStore", "Alarm $key cannot be read", it) }.getOrNull()
    }.sortedBy { it.id }

    fun put(alarms: Collection<WakeAlarm>) {
        val edit = prefs.edit()
        alarms.forEach { edit.putString(ALARM + it.id, json.encodeToString(WakeAlarmDto.serializer(), it.toDto())) }
        edit.commit()
    }

    fun remove(id: Int) {
        prefs.edit().remove(ALARM + id).commit()
    }

    /** The app's language, for the ringing screen and its notification before the first unlock. */
    var lang: Lang
        get() = if (prefs.getString(LANG, null) == Lang.AR.name) Lang.AR else Lang.EN
        set(value) {
            if (value != lang) prefs.edit().putString(LANG, value.name).commit()
        }

    private companion object {
        const val FILE = "wake_alarms"
        const val ALARM = "alarm_"
        const val LANG = "lang"
        val json = Json { ignoreUnknownKeys = true }
    }
}
