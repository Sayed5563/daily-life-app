package app.dailylife.programme

import android.content.Context
import app.dailylife.core.programme.Programme
import java.io.File
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The programme library: the bundled starter set merged with downloaded copies cached in app storage.
 * A download never replaces anything unless it is valid, so the library is never empty.
 */
class LibraryStore(
    context: Context,
    private val fetch: suspend (url: String) -> String?,
    private val clock: Clock,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cacheDir = File(appContext.filesDir, "content/programmes")
    private val lock = Mutex()

    private val bundled: List<Programme> = loadBundled()
    private val _programmes = MutableStateFlow(ContentJson.merge(bundled, loadCached()))
    val programmes: StateFlow<List<Programme>> = _programmes

    fun programme(id: String): Programme? = _programmes.value.firstOrNull { it.id == id }

    /** Fetches the library if the last successful check is over 24 hours old. True if anything changed. */
    suspend fun refreshIfDue(): Boolean = lock.withLock {
        val last = prefs.getLong(KEY_LAST_FETCH, 0L)
        val now = clock.millis()
        if (last in 1..now && Duration.ofMillis(now - last) < MIN_INTERVAL) return false
        try {
            val index = fetch(LibraryFetcher.BASE + "index.json")?.let(ContentJson::parseIndex) ?: return false
            prefs.edit().putLong(KEY_LAST_FETCH, now).apply()
            var changed = false
            for (entry in index) {
                if (!isSafe(entry)) continue
                val known = programme(entry.id)?.version ?: 0
                if (entry.version <= known) continue
                val body = fetch(LibraryFetcher.BASE + entry.file) ?: continue
                val parsed = ContentJson.parseProgramme(body) ?: continue
                if (parsed.id != entry.id || parsed.version <= known) continue
                if (!writeAtomically(entry.id, body)) continue
                changed = true
            }
            if (changed) _programmes.value = ContentJson.merge(bundled, loadCached())
            changed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun writeAtomically(id: String, body: String): Boolean = runCatching {
        cacheDir.mkdirs()
        val target = File(cacheDir, "$id.json")
        val temp = File(cacheDir, "$id.json.tmp")
        temp.writeText(body, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            temp.delete()
            return false
        }
        true
    }.getOrDefault(false)

    private fun loadBundled(): List<Programme> {
        val index = readAsset("content/index.json")?.let(ContentJson::parseIndex) ?: return emptyList()
        return index.mapNotNull { e ->
            if (!isSafe(e)) null else readAsset("content/${e.file}")?.let(ContentJson::parseProgramme)
        }
    }

    private fun loadCached(): List<Programme> =
        cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching { ContentJson.parseProgramme(f.readText(Charsets.UTF_8)) }.getOrNull()
                ?.takeIf { it.id + ".json" == f.name }
        }

    private fun readAsset(path: String): String? =
        runCatching { appContext.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull()

    companion object {
        private const val PREFS = "programme_library"
        private const val KEY_LAST_FETCH = "last_fetch_ms"
        private val MIN_INTERVAL: Duration = Duration.ofHours(24)
        private val SAFE_ID = Regex("[a-z0-9][a-z0-9-]{0,63}")

        /** Only `programmes/<id>.json` for the entry's own id: no "..", no absolute URLs, no other paths. */
        internal fun isSafe(entry: IndexEntry): Boolean =
            SAFE_ID.matches(entry.id) && entry.file == "programmes/${entry.id}.json"
    }
}
