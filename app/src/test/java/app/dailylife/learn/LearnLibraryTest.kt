package app.dailylife.learn

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.dailylife.programme.LibraryFetcher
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

private class TestClock(var now: Instant) : Clock() {
    override fun getZone() = ZoneOffset.UTC
    override fun withZone(zone: java.time.ZoneId?) = this
    override fun instant(): Instant = now
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearnLibraryTest {
    private lateinit var context: Context
    private val clock = TestClock(Instant.parse("2026-12-19T10:00:00Z"))
    private val remote = mutableMapOf<String, String>()
    private val requested = mutableListOf<String>()
    private val base = LibraryFetcher.BASE
    private val sample: String =
        javaClass.getResourceAsStream("/learn/sample-path.json")!!.bufferedReader().use { it.readText() }
    private val assets = mutableMapOf<String, String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "content").deleteRecursively()
        context.getSharedPreferences("learn_library", Context.MODE_PRIVATE).edit().clear().commit()
        assets["content/learn/index.json"] = indexOf(Triple("sample-path", 1, "learn/paths/sample-path.json"))
        assets["content/learn/paths/sample-path.json"] = sample
    }

    private fun library() = LearnLibrary(
        context,
        fetch = { url -> requested += url; remote[url] },
        clock = clock,
        readAsset = { assets[it] },
    )

    /** The sample with its id, version and topic changed. */
    private fun variant(id: String, version: Int, topic: String = "money"): String =
        sample.replaceFirst(Regex("\"id\":\\s*\"[^\"]+\""), "\"id\": \"$id\"")
            .replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $version")
            .replaceFirst(Regex("\"topic\":\\s*\"[^\"]+\""), "\"topic\": \"$topic\"")

    /** Drops the last lesson, so the path has 9 and is invalid. */
    private fun nineLessons(json: String): String {
        val at = json.lastIndexOf("{\n  \"id\": \"lesson-10\"").takeIf { it >= 0 }
            ?: json.lastIndexOf("\"id\": \"lesson-10\"").let { json.lastIndexOf('{', it) }
        val comma = json.lastIndexOf(',', at)
        val end = json.lastIndexOf(']')
        return json.substring(0, comma) + json.substring(end)
    }

    private fun indexOf(vararg entries: Triple<String, Int, String>, schema: Int = 1): String =
        """{"schema":$schema,"paths":[${
            entries.joinToString(",") { (id, v, f) -> """{"id":"$id","version":$v,"file":"$f"}""" }
        }]}"""

    private fun serve(id: String, version: Int, topic: String = "money", body: String? = null) {
        remote[base + "learn/paths/$id.json"] = body ?: variant(id, version, topic)
    }

    @Test
    fun loadsBundled() {
        val lib = library()
        assertEquals(listOf("sample-path"), lib.paths.value.map { it.id })
        assertEquals(10, lib.path("sample-path")!!.lessons.size)
        assertNull(lib.path("nope"))
    }

    @Test
    fun emptyBundledIndexGivesNoPaths() {
        assets["content/learn/index.json"] = indexOf()
        assertTrue(library().paths.value.isEmpty())
    }

    @Test
    fun newerVersionReplaces() = runBlocking {
        val lib = library()
        remote[base + "learn/index.json"] = indexOf(Triple("sample-path", 2, "learn/paths/sample-path.json"))
        serve("sample-path", 2)
        assertTrue(lib.refreshIfDue())
        assertEquals(2, lib.path("sample-path")!!.version)
        assertEquals(1, lib.paths.value.size)
    }

    @Test
    fun newPathAddedAndSorted() = runBlocking {
        val lib = library()
        remote[base + "learn/index.json"] = indexOf(Triple("a-body", 1, "learn/paths/a-body.json"))
        serve("a-body", 1, topic = "body")
        assertTrue(lib.refreshIfDue())
        // Sorted with LearnRules.sortPaths: money before body (topic order), then id.
        assertEquals(setOf("sample-path", "a-body"), lib.paths.value.map { it.id }.toSet())
        assertEquals(app.dailylife.core.learn.LearnRules.sortPaths(lib.paths.value), lib.paths.value)
    }

    @Test
    fun badPathKeepsLastGoodCopy() = runBlocking {
        assets.clear()
        assets["content/learn/index.json"] = indexOf()
        val lib = library()
        // Cache v2 good for "a-money" and v1 good for "b-body".
        remote[base + "learn/index.json"] = indexOf(
            Triple("a-money", 2, "learn/paths/a-money.json"),
            Triple("b-body", 1, "learn/paths/b-body.json"),
        )
        serve("a-money", 2)
        serve("b-body", 1, topic = "body")
        assertTrue(lib.refreshIfDue())
        assertEquals(2, lib.path("a-money")!!.version)

        // A day later: a-money v3 has 9 lessons (bad), b-body v2 is good.
        clock.now = clock.now.plus(Duration.ofHours(25))
        remote[base + "learn/index.json"] = indexOf(
            Triple("a-money", 3, "learn/paths/a-money.json"),
            Triple("b-body", 2, "learn/paths/b-body.json"),
        )
        serve("a-money", 3, body = nineLessons(variant("a-money", 3)))
        serve("b-body", 2, topic = "body")
        assertTrue(lib.refreshIfDue())
        assertEquals(2, lib.path("a-money")!!.version)
        assertEquals(2, lib.path("b-body")!!.version)

        // The good copy of the bad path survives a restart.
        val again = library()
        assertEquals(2, again.path("a-money")!!.version)
        assertEquals(2, again.path("b-body")!!.version)
    }

    @Test
    fun unsafeFileIgnored() = runBlocking {
        val lib = library()
        val bad = listOf(
            "../x.json",
            "learn/paths/../../x.json",
            "https://evil.example/learn/paths/sample-path.json",
            "programmes/sample-path.json",
            "learn/paths/other.json",
            "/learn/paths/sample-path.json",
            "learn/paths/sample-path.json?x=1",
            "learn/paths//sample-path.json",
        )
        bad.forEach { f ->
            remote[base + "learn/index.json"] = indexOf(Triple("sample-path", 2, f))
            lib.refreshIfDue()
            clock.now = clock.now.plus(Duration.ofHours(25))
        }
        assertTrue(requested.all { it == base + "learn/index.json" })
        assertEquals(1, lib.path("sample-path")!!.version)
    }

    @Test
    fun onlyOncePer24h() = runBlocking {
        val lib = library()
        remote[base + "learn/index.json"] = indexOf()
        lib.refreshIfDue()
        assertEquals(1, requested.size)
        clock.now = clock.now.plus(Duration.ofHours(23))
        lib.refreshIfDue()
        assertEquals(1, requested.size)
        clock.now = clock.now.plus(Duration.ofHours(1))
        lib.refreshIfDue()
        assertEquals(2, requested.size)
    }

    @Test
    fun fetchFailureChangesNothing() = runBlocking {
        val lib = library()
        // Index is not served at all.
        assertFalse(lib.refreshIfDue())
        // Index is served but the path file is not.
        remote[base + "learn/index.json"] = indexOf(Triple("sample-path", 2, "learn/paths/sample-path.json"))
        assertFalse(lib.refreshIfDue())
        assertEquals(1, lib.path("sample-path")!!.version)
        assertFalse(File(context.filesDir, "content/learn/paths/sample-path.json").exists())
    }

    @Test
    fun programmeIndexIsNotReadAsLearnIndex() = runBlocking {
        val lib = library()
        remote[base + "learn/index.json"] = """{"schema":1,"programmes":[]}"""
        assertFalse(lib.refreshIfDue())
        assertEquals(listOf(base + "learn/index.json"), requested)
    }
}
