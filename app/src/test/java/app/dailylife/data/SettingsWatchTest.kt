package app.dailylife.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsWatchTest {
    @get:Rule val folder = TemporaryFolder()

    /** DataStore 1.1.7 can leave whoever begins to watch in the moment of a save with the old value for good. */
    @Test fun whoeverBeginsToWatchDuringASaveGetsTheNewValue() = runBlocking {
        val store = SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "s.preferences_pb") })
        for (round in 1..ROUNDS) {
            val at = Instant.ofEpochMilli(round.toLong())
            val save = launch(Dispatchers.IO) { store.setLimitNotifiedEndsAt(at) }
            val watchers = List(WATCHERS) { async(Dispatchers.Default) { delay(it % 3L); withTimeoutOrNull(WAIT_MS) { store.limitNotifiedEndsAt.first { it == at } } } }
            save.join()
            assertEquals("Watchers left with the old value in round $round", 0, watchers.awaitAll().count { it == null })
        }
    }

    private companion object {
        const val ROUNDS = 300
        const val WATCHERS = 12
        const val WAIT_MS = 5_000L
    }
}
