package app.dailylife.programme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class MutableClock(var now: Instant) : Clock() {
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
    override fun instant(): Instant = now
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryStoreTest {
    private lateinit var context: Context
    private val clock = MutableClock(Instant.parse("2026-12-19T10:00:00Z"))
    private val remote = mutableMapOf<String, String>()
    private val requested = mutableListOf<String>()

    private val base = LibraryFetcher.BASE

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "content").deleteRecursively()
        context.getSharedPreferences("programme_library", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun store() = LibraryStore(
        context,
        fetch = { url -> requested += url; remote[url] },
        clock = clock,
    )

    private fun bundledJson(id: String): String =
        context.assets.open("content/programmes/$id.json").bufferedReader().use { it.readText() }

    private fun withVersion(json: String, id: String, version: Int): String =
        json.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $version")
            .replaceFirst(Regex("\"id\":\\s*\"[^\"]+\""), "\"id\": \"$id\"")

    private fun indexOf(vararg entries: Triple<String, Int, String>, schema: Int = 1): String =
        """{"schema":$schema,"programmes":[${
            entries.joinToString(",") { (id, v, f) -> """{"id":"$id","version":$v,"file":"$f"}""" }
        }]}"""

    private fun serve(id: String, version: Int, from: String = "get-fit", body: String? = null) {
        remote[base + "programmes/$id.json"] = body ?: withVersion(bundledJson(from), id, version)
    }

    @Test
    fun bundledShownWithoutNetwork() = runBlocking {
        val s = store()
        assertEquals(8, s.programmes.value.size)
        assertFalse(s.refreshIfDue())
        assertEquals(8, s.programmes.value.size)
    }

    @Test
    fun newerVersionReplacesBundled() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("get-fit", 2, "programmes/get-fit.json"))
        serve("get-fit", 2)
        assertTrue(s.refreshIfDue())
        assertEquals(2, s.programme("get-fit")!!.version)
        assertEquals(8, s.programmes.value.size)
    }

    @Test
    fun newProgrammeAdded() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("new-one", 1, "programmes/new-one.json"))
        serve("new-one", 1)
        assertTrue(s.refreshIfDue())
        assertEquals(9, s.programmes.value.size)
        assertEquals("new-one", s.programme("new-one")!!.id)
    }

    @Test
    fun invalidDownloadIgnored() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(
            Triple("get-fit", 2, "programmes/get-fit.json"),
            Triple("read-daily", 2, "programmes/read-daily.json"),
        )
        serve("get-fit", 2, body = "{not json")
        // Missing Arabic title.
        serve("read-daily", 2, from = "read-daily", body = withVersion(bundledJson("read-daily"), "read-daily", 2)
            .replaceFirst(Regex("\"ar\":\\s*\"[^\"]*\""), "\"ar\": \"\""))
        assertFalse(s.refreshIfDue())
        assertEquals(1, s.programme("get-fit")!!.version)
        assertEquals(1, s.programme("read-daily")!!.version)
        assertEquals(8, s.programmes.value.size)
        assertFalse(File(context.filesDir, "content/programmes/get-fit.json").exists())
    }

    @Test
    fun mismatchedIdInFileIgnored() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("get-fit", 2, "programmes/get-fit.json"))
        serve("get-fit", 2, body = withVersion(bundledJson("read-daily"), "read-daily", 5))
        assertFalse(s.refreshIfDue())
        assertEquals(1, s.programme("read-daily")!!.version)
    }

    @Test
    fun unknownSchemaIgnored() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("get-fit", 2, "programmes/get-fit.json"), schema = 2)
        serve("get-fit", 2)
        assertFalse(s.refreshIfDue())
        assertEquals(1, s.programme("get-fit")!!.version)
        assertEquals(listOf(base + "index.json"), requested)
    }

    @Test
    fun notFetchedTwiceIn24h() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf()
        s.refreshIfDue()
        assertEquals(1, requested.size)
        clock.now = clock.now.plus(Duration.ofHours(23))
        s.refreshIfDue()
        assertEquals(1, requested.size)
    }

    @Test
    fun fetchedAgainAfter24h() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf()
        s.refreshIfDue()
        clock.now = clock.now.plus(Duration.ofHours(24))
        s.refreshIfDue()
        assertEquals(2, requested.size)
    }

    @Test
    fun failedIndexDoesNotStartTheWait() = runBlocking {
        val s = store()
        s.refreshIfDue()
        s.refreshIfDue()
        assertEquals(2, requested.size)
    }

    @Test
    fun cachedSurvivesRestart() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("get-fit", 2, "programmes/get-fit.json"))
        serve("get-fit", 2)
        s.refreshIfDue()
        val again = store()
        assertEquals(2, again.programme("get-fit")!!.version)
        assertEquals(8, again.programmes.value.size)
    }

    @Test
    fun unsafeFilePathsAreNeverFetched() = runBlocking {
        val s = store()
        val bad = listOf(
            "../index.json",
            "programmes/../../secret.json",
            "/programmes/get-fit.json",
            "https://evil.example/programmes/get-fit.json",
            "programmes/other.json",
            "programmes/get-fit.json?x=1",
            "programmes/get-fit.json#a",
            "programmes\\get-fit.json",
            "programmes//get-fit.json",
            "content/programmes/get-fit.json",
        )
        bad.forEach { f ->
            remote[base + "index.json"] = indexOf(Triple("get-fit", 2, f))
            s.refreshIfDue()
            clock.now = clock.now.plus(Duration.ofHours(25))
        }
        assertTrue(requested.all { it == base + "index.json" })
        assertEquals(1, s.programme("get-fit")!!.version)
    }

    @Test
    fun unsafeIdsAreNeverFetched() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("../x", 2, "programmes/../x.json"))
        s.refreshIfDue()
        assertTrue(requested.all { it == base + "index.json" })
        assertNull(s.programme("../x"))
    }

    @Test
    fun requestsCarryNothingButThePath() = runBlocking {
        val s = store()
        remote[base + "index.json"] = indexOf(Triple("get-fit", 2, "programmes/get-fit.json"))
        serve("get-fit", 2)
        s.refreshIfDue()
        assertTrue(requested.all { it.startsWith(base) && !it.contains('?') && !it.contains('#') })
    }
}
