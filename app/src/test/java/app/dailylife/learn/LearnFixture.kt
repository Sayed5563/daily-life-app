package app.dailylife.learn

import app.dailylife.stopForTest
import app.dailylife.HANG_GUARD_MS
import android.content.Context
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.learn.LearnPath
import app.dailylife.data.AppDatabase
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.robolectric.Shadows.shadowOf

internal class FixtureClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?) = this
    override fun instant(): Instant = now
}

/** A real in-memory database, repository, library (one path, id "path-a") and Learn view model for the lesson and quiz tests. */
internal class LearnFixture(startAt: String = "2026-12-22T10:00:00Z") {
    val context: Context = ApplicationProvider.getApplicationContext()
    val clock = FixtureClock(Instant.parse(startAt))
    val db: AppDatabase
    val repo: LearnRepository
    val library: LearnLibrary
    val learn: LearnViewModel
    val path: LearnPath

    init {
        File(context.filesDir, "content").deleteRecursively()
        context.getSharedPreferences("learn_library", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = LearnRepository(db)
        val sample = javaClass.getResourceAsStream("/learn/sample-path.json")!!.bufferedReader().use { it.readText() }
            .replaceFirst(Regex("\"id\":\\s*\"[^\"]+\""), "\"id\": \"path-a\"")
        val assets = mapOf(
            "content/learn/index.json" to """{"schema":1,"paths":[{"id":"path-a","version":1,"file":"learn/paths/path-a.json"}]}""",
            "content/learn/paths/path-a.json" to sample,
        )
        library = LearnLibrary(context, fetch = { null }, clock = clock, readAsset = { assets[it] })
        learn = LearnViewModel(library, repo, clock)
        path = LearnJson.parsePath(sample)!!
    }

    /** Runs the main looper until [done] holds. */
    fun await(what: String = "condition", done: () -> Boolean) {
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("never happened: $what")
    }

    private val models = mutableListOf<ViewModel>()

    /** Remembers a view model that uses this database, to be stopped before it closes. */
    fun <T : ViewModel> using(vm: T): T = vm.also { models += it }

    fun close() {
        (models + learn).forEach { it.stopForTest() }
        db.close()
    }
}
