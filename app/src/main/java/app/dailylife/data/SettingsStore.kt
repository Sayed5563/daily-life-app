package app.dailylife.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.LockState
import app.dailylife.core.settings.AppSettings
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Preferences DataStore holding one JSON string per value; a missing or unreadable value reads as its default. */
class SettingsStore(private val store: DataStore<Preferences>) {
    constructor(
        context: Context,
        produceFile: () -> File = { context.preferencesDataStoreFile("daily-life") },
    ) : this(PreferenceDataStoreFactory.create(produceFile = produceFile))

    /** What is saved, null until it is first read. */
    private val saved = MutableStateFlow<Preferences?>(null)
    private val turn = Mutex()

    /**
     * What is saved, and everything new. DataStore is never asked while it saves: it lets others read while it changes the file
     * over, and then says that nothing is saved at all, or leaves whoever begins to watch with the old value for good
     * (their b/431787506, mended in 1.3.0, which needs a newer Kotlin than this app has).
     */
    private val data: Flow<Preferences> = flow {
        if (saved.value == null) alone { if (saved.value == null) saved.value = store.data.first() }
        emitAll(saved.filterNotNull())
    }

    private suspend fun save(change: (MutablePreferences) -> Unit) = alone { saved.value = store.edit { change(it) } }

    /**
     * One at a time, and to the end once begun, so that what is saved and what is shown stay the same. Off the main thread:
     * the turn must also be given back while the main thread waits for its own.
     */
    private suspend fun alone(work: suspend () -> Unit) {
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable + Dispatchers.IO) { turn.withLock { work() } }
    }

    val settings: Flow<AppSettings> = data.map { p ->
        decode(p[SETTINGS], AppSettings()) { json.decodeFromString(AppSettingsDto.serializer(), it).toSettings() }
    }

    suspend fun update(f: (AppSettings) -> AppSettings) {
        save { p ->
            val current = decode(p[SETTINGS], AppSettings()) {
                json.decodeFromString(AppSettingsDto.serializer(), it).toSettings()
            }
            p[SETTINGS] = json.encodeToString(AppSettingsDto.serializer(), f(current).toDto())
        }
    }

    val lockState: Flow<LockState> = data.map { p ->
        decode(p[LOCK], LockState()) { json.decodeFromString(LockStateDto.serializer(), it).toLockState() }
    }

    suspend fun updateLock(f: (LockState) -> LockState) {
        save { p ->
            val current = decode(p[LOCK], LockState()) {
                json.decodeFromString(LockStateDto.serializer(), it).toLockState()
            }
            p[LOCK] = json.encodeToString(LockStateDto.serializer(), f(current).toDto())
        }
    }

    val activeLimit: Flow<TimeLimitSession?> = data.map { p ->
        decode(p[LIMIT], null) { json.decodeFromString(TimeLimitSessionDto.serializer(), it).toSession() }
    }

    suspend fun setActiveLimit(s: TimeLimitSession?) {
        save { p ->
            if (s == null) p.remove(LIMIT)
            else p[LIMIT] = json.encodeToString(TimeLimitSessionDto.serializer(), s.toDto())
        }
    }

    /** The time-limit end ("Time's up") already announced; stops the alarm re-firing for the same session end. */
    val limitNotifiedEndsAt: Flow<Instant?> = data.map { p -> p[LIMIT_NOTIFIED]?.let { Instant.ofEpochMilli(it) } }

    suspend fun setLimitNotifiedEndsAt(at: Instant?) {
        save { p ->
            if (at == null) p.remove(LIMIT_NOTIFIED) else p[LIMIT_NOTIFIED] = at.toEpochMilli()
        }
    }

    /** The night whose night-reading screen has already opened by itself; it opens once per night. */
    val readingShownNight: Flow<LocalDate?> = data.map { p ->
        p[READING_SHOWN]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }

    suspend fun setReadingShownNight(night: LocalDate?) {
        save { p ->
            if (night == null) p.remove(READING_SHOWN) else p[READING_SHOWN] = night.toString()
        }
    }

    /** Set when the phone's time zone changed away from the city's; cleared when a city is saved (R24). */
    val zoneChangedNotice: Flow<Boolean> = data.map { p -> p[ZONE_NOTICE] == true }

    suspend fun setZoneChangedNotice(on: Boolean) {
        save { p -> if (on) p[ZONE_NOTICE] = true else p.remove(ZONE_NOTICE) }
    }

    private fun <T> decode(raw: String?, default: T, parse: (String) -> T): T =
        if (raw == null) default else runCatching { parse(raw) }.getOrDefault(default)

    private companion object {
        val SETTINGS = stringPreferencesKey("settings")
        val LOCK = stringPreferencesKey("lockState")
        val LIMIT = stringPreferencesKey("activeLimit")
        val LIMIT_NOTIFIED = longPreferencesKey("limitNotifiedEndsAt")
        val READING_SHOWN = stringPreferencesKey("readingShownNight")
        val ZONE_NOTICE = booleanPreferencesKey("zoneChangedNotice")
    }
}
