package app.dailylife.content

import android.content.Context
import app.dailylife.programme.IndexEntry
import app.dailylife.programme.LibraryFetcher
import java.io.File
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A content library: the bundled set merged with downloaded copies cached in app storage.
 * A download never replaces anything unless it is valid, so the library is never empty.
 *
 * [folder] is both the cache folder (under `content/`) and the only place entries may point to:
 * an entry is safe only if its file is exactly `<folder>/<id>.json`.
 * [readAsset] reads a bundled file by its path under the app's assets (injectable for tests).
 */
class ContentStore<T>(
    context: Context,
    private val prefsName: String,
    private val folder: String,
    private val indexPath: String,
    private val parseIndex: (String) -> List<IndexEntry>?,
    private val parse: (String) -> T?,
    private val idOf: (T) -> String,
    private val versionOf: (T) -> Int,
    private val merge: (List<T>, List<T>) -> List<T>,
    private val fetch: suspend (url: String) -> String?,
    private val clock: Clock,
    private val readAsset: (String) -> String? = assetReader(context),
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val cacheDir = File(File(appContext.filesDir, "content"), folder)
    private val lock = Mutex()

    private val bundled: List<T> = loadBundled()
    private val _items = MutableStateFlow(merge(bundled, loadCached()))
    val items: StateFlow<List<T>> = _items

    fun item(id: String): T? = _items.value.firstOrNull { idOf(it) == id }

    /** Fetches the library if the last successful check is over 24 hours old. True if anything changed. */
    suspend fun refreshIfDue(): Boolean = lock.withLock {
        val last = prefs.getLong(KEY_LAST_FETCH, 0L)
        val now = clock.millis()
        if (last in 1..now && Duration.ofMillis(now - last) < MIN_INTERVAL) return false
        try {
            val index = fetch(LibraryFetcher.BASE + indexPath)?.let(parseIndex) ?: return false
            prefs.edit().putLong(KEY_LAST_FETCH, now).apply()
            var changed = false
            for (entry in index) {
                if (!isSafe(entry)) continue
                val known = item(entry.id)?.let(versionOf) ?: 0
                if (entry.version <= known) continue
                val body = fetch(LibraryFetcher.BASE + entry.file) ?: continue
                val parsed = parse(body) ?: continue
                if (idOf(parsed) != entry.id || versionOf(parsed) <= known) continue
                if (!writeAtomically(entry.id, body)) continue
                changed = true
            }
            if (changed) _items.value = merge(bundled, loadCached())
            changed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Only `<folder>/<id>.json` for the entry's own id: no "..", no absolute URLs, no other paths. */
    internal fun isSafe(entry: IndexEntry): Boolean =
        SAFE_ID.matches(entry.id) && entry.file == "$folder/${entry.id}.json"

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

    private fun loadBundled(): List<T> {
        val index = readAsset("content/$indexPath")?.let(parseIndex) ?: return emptyList()
        return index.mapNotNull { e ->
            if (!isSafe(e)) null else readAsset("content/${e.file}")?.let(parse)
        }
    }

    private fun loadCached(): List<T> =
        cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching { parse(f.readText(Charsets.UTF_8)) }.getOrNull()
                ?.takeIf { idOf(it) + ".json" == f.name }
        }

    companion object {
        private const val KEY_LAST_FETCH = "last_fetch_ms"
        private val MIN_INTERVAL: Duration = Duration.ofHours(24)
        private val SAFE_ID = Regex("[a-z0-9][a-z0-9-]{0,63}")

        /** Reads a bundled file from the app's assets, or null if it is missing or unreadable. */
        fun assetReader(context: Context): (String) -> String? = { path ->
            runCatching {
                context.applicationContext.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
        }
    }
}
