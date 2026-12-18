package app.dailylife.alarm

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One planned alarm with its notification already written out, so it can be shown before the first unlock. */
@Serializable
data class MirroredAlarm(val at: Long, val kind: String, val code: Int, val slot: String? = null, val title: String, val text: String)

/**
 * A copy of the next 36 hours of alarms in device-protected storage. Room and DataStore are credential-encrypted
 * and cannot be read after a restart until the phone is unlocked; this copy can, so reminders still arrive after a
 * night-time restart that nobody unlocks.
 */
class BootMirror(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun write(alarms: List<MirroredAlarm>) {
        // commit, not apply: the phone may be about to restart.
        prefs.edit().putString(KEY, json.encodeToString(serializer, alarms.sortedBy { it.at })).commit()
    }

    fun read(): List<MirroredAlarm> =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: emptyList()

    /** The entry an alarm armed for [code] at [at] was made from. */
    fun find(code: Int, at: Long): MirroredAlarm? = read().firstOrNull { it.code == code && it.at == at }

    /** For each request code, the first entry after [after]: what to arm now. */
    fun nextPerCode(after: Long): List<MirroredAlarm> =
        read().filter { it.at > after }.groupBy { it.code }.map { (_, list) -> list.minBy { it.at } }

    private companion object {
        const val FILE = "boot_mirror"
        const val KEY = "alarms"
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(MirroredAlarm.serializer())
    }
}
