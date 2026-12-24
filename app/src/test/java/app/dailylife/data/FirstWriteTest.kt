package app.dailylife.data

import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** On the app's very first start the settings are read while their file is being made. An old DataStore crashed on that. */
class FirstWriteTest {
    @Test
    fun readingWhileTheFileIsFirstWrittenDoesNotFail() = runBlocking(Dispatchers.IO) {
        val dir = Files.createTempDirectory("first").toFile()
        try {
            repeat(1500) { n ->
                val store = SettingsStore(androidx.datastore.preferences.core.PreferenceDataStoreFactory.create { dir.resolve("s$n.preferences_pb") })
                (listOf(async { store.update { it.copy(setupDone = true) } }) + List(6) { async { store.settings.first() } }).awaitAll()
            }
        } finally {
            dir.deleteRecursively()
        }
        Unit
    }
}
