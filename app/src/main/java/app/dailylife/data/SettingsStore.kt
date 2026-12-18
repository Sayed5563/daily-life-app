package app.dailylife.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.LockState
import app.dailylife.core.settings.AppSettings
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Preferences DataStore holding one JSON string per value; a missing or unreadable value reads as its default. */
class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(
        context: Context,
        produceFile: () -> File = { context.preferencesDataStoreFile("daily-life") },
    ) : this(PreferenceDataStoreFactory.create(produceFile = produceFile))

    val settings: Flow<AppSettings> = store.data.map { p ->
        decode(p[SETTINGS], AppSettings()) { json.decodeFromString(AppSettingsDto.serializer(), it).toSettings() }
    }

    suspend fun update(f: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val current = decode(p[SETTINGS], AppSettings()) {
                json.decodeFromString(AppSettingsDto.serializer(), it).toSettings()
            }
            p[SETTINGS] = json.encodeToString(AppSettingsDto.serializer(), f(current).toDto())
        }
    }

    val lockState: Flow<LockState> = store.data.map { p ->
        decode(p[LOCK], LockState()) { json.decodeFromString(LockStateDto.serializer(), it).toLockState() }
    }

    suspend fun updateLock(f: (LockState) -> LockState) {
        store.edit { p ->
            val current = decode(p[LOCK], LockState()) {
                json.decodeFromString(LockStateDto.serializer(), it).toLockState()
            }
            p[LOCK] = json.encodeToString(LockStateDto.serializer(), f(current).toDto())
        }
    }

    val activeLimit: Flow<TimeLimitSession?> = store.data.map { p ->
        decode(p[LIMIT], null) { json.decodeFromString(TimeLimitSessionDto.serializer(), it).toSession() }
    }

    suspend fun setActiveLimit(s: TimeLimitSession?) {
        store.edit { p ->
            if (s == null) p.remove(LIMIT)
            else p[LIMIT] = json.encodeToString(TimeLimitSessionDto.serializer(), s.toDto())
        }
    }

    private fun <T> decode(raw: String?, default: T, parse: (String) -> T): T =
        if (raw == null) default else runCatching { parse(raw) }.getOrDefault(default)

    private companion object {
        val SETTINGS = stringPreferencesKey("settings")
        val LOCK = stringPreferencesKey("lockState")
        val LIMIT = stringPreferencesKey("activeLimit")
    }
}
