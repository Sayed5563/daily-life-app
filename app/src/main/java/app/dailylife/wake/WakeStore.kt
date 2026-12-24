package app.dailylife.wake

import android.content.Context
import android.util.Log
import app.dailylife.core.settings.Lang
import app.dailylife.core.wake.WakeAlarm
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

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
) {
    fun toAlarm() = WakeAlarm(
        id, LocalTime.of(minute / 60, minute % 60), name, days.map(DayOfWeek::of).toSet(), on, snoozeMinutes,
        Instant.ofEpochMilli(doneUntil), snoozedUntil?.let(Instant::ofEpochMilli), ringing?.let(Instant::ofEpochMilli),
    )
}

internal fun WakeAlarm.toDto() = WakeAlarmDto(
    id, time.hour * 60 + time.minute, name, days.map { it.value }.sorted(), on, snoozeMinutes,
    doneUntil.toEpochMilli(), snoozedUntil?.toEpochMilli(), ringing?.toEpochMilli(),
)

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
