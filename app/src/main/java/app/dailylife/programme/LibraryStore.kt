package app.dailylife.programme

import android.content.Context
import app.dailylife.content.ContentStore
import app.dailylife.core.programme.Programme
import java.time.Clock
import kotlinx.coroutines.flow.StateFlow

/**
 * The programme library: the bundled starter set merged with downloaded copies cached in app storage.
 * A download never replaces anything unless it is valid, so the library is never empty.
 */
class LibraryStore(
    context: Context,
    fetch: suspend (url: String) -> String?,
    clock: Clock,
) {
    private val store = ContentStore(
        context = context,
        prefsName = "programme_library",
        folder = "programmes",
        indexPath = "index.json",
        parseIndex = ContentJson::parseIndex,
        parse = ContentJson::parseProgramme,
        idOf = Programme::id,
        versionOf = Programme::version,
        merge = { bundled, cached -> ContentJson.merge(bundled, cached) },
        fetch = fetch,
        clock = clock,
    )

    val programmes: StateFlow<List<Programme>> = store.items

    fun programme(id: String): Programme? = store.item(id)

    /** Fetches the library if the last successful check is over 24 hours old. True if anything changed. */
    suspend fun refreshIfDue(): Boolean = store.refreshIfDue()
}
