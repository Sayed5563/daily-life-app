package app.dailylife.learn

import android.content.Context
import app.dailylife.content.ContentStore
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LearnRules
import java.time.Clock
import kotlinx.coroutines.flow.StateFlow

/**
 * The Learn library: bundled paths merged with downloaded copies. A path that fails validation
 * keeps its last good copy, and every other path still updates.
 */
class LearnLibrary(
    context: Context,
    fetch: suspend (url: String) -> String?,
    clock: Clock,
    readAsset: (String) -> String? = ContentStore.assetReader(context),
) {
    private val store = ContentStore(
        context = context,
        prefsName = "learn_library",
        folder = "learn/paths",
        indexPath = "learn/index.json",
        parseIndex = LearnJson::parseIndex,
        parse = LearnJson::parsePath,
        idOf = LearnPath::id,
        versionOf = LearnPath::version,
        merge = { bundled, cached -> LearnRules.sortPaths(LearnJson.merge(bundled, cached)) },
        fetch = fetch,
        clock = clock,
        readAsset = readAsset,
    )

    /** Already sorted with [LearnRules.sortPaths]. */
    val paths: StateFlow<List<LearnPath>> = store.items

    fun path(id: String): LearnPath? = store.item(id)

    suspend fun refreshIfDue(): Boolean = store.refreshIfDue()
}
