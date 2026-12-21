package app.dailylife.learn

import app.dailylife.stopForTest
import app.dailylife.HANG_GUARD_MS
import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.learn.LessonStatus
import app.dailylife.core.learn.TodayPick
import app.dailylife.data.AppDatabase
import app.dailylife.data.LearnReviewEntity
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private class MutableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?) = this
    override fun instant(): Instant = now
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearnViewModelTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: LearnRepository
    private val clock = MutableClock(Instant.parse("2026-12-22T02:30:00Z"))
    private val assets = mutableMapOf<String, String>()
    private val sample: String =
        javaClass.getResourceAsStream("/learn/sample-path.json")!!.bufferedReader().use { it.readText() }
    private val d21 = LocalDate.of(2026, 12, 21)

    private fun variant(id: String, topic: String): String =
        sample.replaceFirst(Regex("\"id\":\\s*\"[^\"]+\""), "\"id\": \"$id\"")
            .replaceFirst(Regex("\"topic\":\\s*\"[^\"]+\""), "\"topic\": \"$topic\"")

    private fun serve(vararg paths: Pair<String, String>) {
        assets["content/learn/index.json"] = """{"schema":1,"paths":[${
            paths.joinToString(",") { (id, _) -> """{"id":"$id","version":1,"file":"learn/paths/$id.json"}""" }
        }]}"""
        paths.forEach { (id, topic) -> assets["content/learn/paths/$id.json"] = variant(id, topic) }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "content").deleteRecursively()
        context.getSharedPreferences("learn_library", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = LearnRepository(db)
        serve("path-a" to "money", "path-b" to "body")
    }

    @After
    fun tearDown() {
        models.forEach { it.stopForTest() }
        db.close()
    }

    private val models = mutableListOf<LearnViewModel>()

    private fun vm() = LearnViewModel(
        LearnLibrary(context, fetch = { null }, clock = clock, readAsset = { assets[it] }),
        repo,
        clock,
    ).also { models += it }

    /** Lets the view model's flows run until [done] holds on its state. */
    private fun LearnViewModel.await(done: (LearnHomeUi) -> Boolean): LearnHomeUi {
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            ui.value?.takeIf(done)?.let { return it }
            Thread.sleep(10)
        }
        throw AssertionError("view model state never matched: ${ui.value}")
    }

    private fun at(time: String) {
        clock.now = Instant.parse(time)
    }

    @Test
    fun finishAt0230CountsForYesterday() = runBlocking {
        val vm = vm()
        vm.finishLesson("path-a", "lesson-1", 3, emptyList())
        assertEquals(d21, repo.progress.first().getValue("path-a").getValue("lesson-1").firstDone)

        val before = vm.await { it.started.isNotEmpty() }
        assertEquals(LessonStatus.WAITING, before.started.single().status)
        assertEquals(TodayPick.DoneForToday, before.pick)

        at("2026-12-22T04:01:00Z")
        vm.refreshDay()
        val after = vm.await { it.today == LocalDate.of(2026, 12, 22) }
        assertEquals(LessonStatus.OPEN, after.started.single().status)
        assertEquals("lesson-2", after.started.single().next!!.id)
        assertEquals("lesson-2", (after.pick as TodayPick.Open).lesson.id)
    }

    @Test
    fun pickFollowsRules() = runBlocking {
        at("2026-12-22T10:00:00Z")
        val vm = vm()
        val fresh = vm.await { it.notStarted.size == 2 }
        // Nothing started: the first path in topic order (money before body).
        val first = fresh.pick as TodayPick.Open
        assertEquals("path-a", first.path.id)
        assertEquals(0, first.index)

        vm.finishLesson("path-b", "lesson-1", 2, listOf("q1-1"))
        val done = vm.await { it.started.isNotEmpty() }
        assertEquals(TodayPick.DoneForToday, done.pick)
        assertEquals("path-b", done.lastDone!!.path.id)
        assertEquals(2, done.lastDone!!.score)
        assertEquals(listOf("path-a"), done.notStarted.map { it.path.id })

        at("2026-12-23T10:00:00Z")
        vm.refreshDay()
        val next = vm.await { it.today == LocalDate.of(2026, 12, 23) }
        val pick = next.pick as TodayPick.Open
        assertEquals("path-b", pick.path.id)
        assertEquals("lesson-2", pick.lesson.id)
        assertEquals(1, pick.index)
    }

    @Test
    fun reviewsLimitedToFiveAndDropMissing() = runBlocking {
        at("2026-12-22T10:00:00Z")
        val vm1 = vm()
        listOf("lesson-1" to "q1", "lesson-2" to "q2", "lesson-3" to "q3").forEach { (lesson, q) ->
            vm1.finishLesson("path-a", lesson, 0, listOf("$q-1", "$q-2", "$q-3"))
        }
        db.learnDao().insertReviews(listOf(LearnReviewEntity("gone", "path-a", "lesson-1", d21.toEpochDay(), 1)))
        assertEquals(10, repo.reviews.first().size)

        at("2026-12-23T10:00:00Z")
        val vm2 = vm()
        val ui = vm2.await { it.dueReviews.isNotEmpty() }
        assertEquals(5, ui.dueReviews.size)
        assertFalse(ui.dueReviews.any { it.questionId == "gone" })
        val end = System.currentTimeMillis() + HANG_GUARD_MS
        while ("gone" in repo.reviews.first().map { it.questionId } && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals(9, repo.reviews.first().size)
    }

    @Test
    fun emptyLibraryKeepsReviews() = runBlocking {
        serve()
        db.learnDao().insertReviews(listOf(LearnReviewEntity("q1-1", "path-a", "lesson-1", d21.toEpochDay(), 1)))
        val vm = vm()
        val ui = vm.await { true }
        assertTrue(ui.dueReviews.isEmpty())
        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertEquals(listOf("q1-1"), repo.reviews.first().map { it.questionId })
    }

    @Test
    fun streakFromDays() = runBlocking {
        val vm = vm()
        at("2026-12-19T10:00:00Z")
        vm.finishLesson("path-a", "lesson-1", 3, emptyList())
        at("2026-12-20T10:00:00Z")
        vm.finishLesson("path-a", "lesson-2", 3, emptyList())
        at("2026-12-21T10:00:00Z")
        vm.finishLesson("path-a", "lesson-3", 3, emptyList())
        vm.refreshDay()
        assertEquals(3, vm.await { it.today == d21 && it.streak == 3 }.streak)

        // Yesterday still counts until today ends; two idle days break it.
        at("2026-12-22T10:00:00Z")
        vm.refreshDay()
        assertEquals(3, vm.await { it.today == d21.plusDays(1) }.streak)
        at("2026-12-23T10:00:00Z")
        vm.refreshDay()
        assertEquals(0, vm.await { it.today == d21.plusDays(2) }.streak)
        assertNotNull(vm.ui.value)
    }

    @Test
    fun doneForTodayShowsTheLessonFinishedLast() = runBlocking {
        at("2026-12-22T10:00:00Z")
        val vm = vm()
        vm.await { it.notStarted.size == 2 }
        // Topic order is path-a (money) then path-b (body); path-a was finished last, so it is the one shown.
        vm.finishLesson("path-b", "lesson-1", 2, emptyList())
        vm.await { it.started.size == 1 }
        vm.finishLesson("path-a", "lesson-1", 3, emptyList())
        val done = vm.await { it.started.size == 2 }
        assertEquals("path-a", done.lastDone!!.path.id)
        assertEquals(3, done.lastDone!!.score)
    }

    @Test
    fun finishingALessonNotInThePathSavesNothing() = runBlocking {
        at("2026-12-22T10:00:00Z")
        val vm = vm()
        vm.await { it.notStarted.size == 2 }
        vm.finishLesson("path-a", "no-such-lesson", 3, listOf("q1-1"))
        vm.finishLesson("path-a", "lesson-1", 3, emptyList())
        vm.await { it.started.size == 1 }
        assertEquals(setOf("lesson-1"), repo.progress.first().getValue("path-a").keys)
        assertTrue(repo.reviews.first().isEmpty())
    }
}
