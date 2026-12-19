package app.dailylife.programme

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.programme.DayText
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.LevelDef
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeDay
import app.dailylife.core.programme.StartCheck
import app.dailylife.core.programme.Text
import app.dailylife.core.programme.Topic
import app.dailylife.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgrammeRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ProgrammeRepository
    private var now: Instant = Instant.parse("2026-12-19T10:00:00Z")
    private var counter = 0

    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    private fun t(s: String) = Text(s, "ع$s")

    private fun programme(id: String = "p1", title: String = "Title", version: Int = 1, days: Int = 7) = Programme(
        id = id, version = version, topic = Topic.SLEEP, area = null, icon = null, days = days,
        nightly = false, reminder = null, title = t(title), why = t("why"), badgeName = t("badge"),
        levels = Level.values().associateWith { LevelDef(t("target")) },
        dayList = (1..days).map { ProgrammeDay(t("task$it"), t("why$it"), t("tip$it"), mapOf(Level.HARD to DayText(t("h$it"), null, null))) },
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = ProgrammeRepository(db, clock) { "run${++counter}" }
    }

    @After
    fun tearDown() = db.close()

    private fun at(s: String) { now = Instant.parse(s) }

    private suspend fun runs() = repo.runs().first()

    @Test
    fun startTodayIsDayOne() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, LocalTime.of(21, 0)).getOrThrow()
        assertEquals(LocalDate.of(2026, 12, 19), run.start)
        assertEquals(LocalTime.of(21, 0), run.reminder)
        assertEquals(7, run.days.size)
        assertEquals(LocalDate.of(2026, 12, 25), run.days.getValue(7).date)
        repo.setDone(run.id, true)
        assertTrue(runs().single().days.getValue(1).done)
    }

    @Test
    fun startTomorrowIsNotStarted() = runBlocking {
        val run = repo.start(programme(), Level.EASY, false, null).getOrThrow()
        assertEquals(LocalDate.of(2026, 12, 20), run.start)
        repo.setDone(run.id, true)
        assertTrue(runs().single().days.values.none { it.done })
        assertTrue(repo.finishDue().isEmpty())
    }

    @Test
    fun fourthActiveIsRefused() = runBlocking {
        listOf("a", "b", "c").forEach { assertTrue(repo.start(programme(it), Level.EASY, true, null).isSuccess) }
        val r = repo.start(programme("d"), Level.EASY, true, null)
        assertEquals(StartCheck.LIMIT_REACHED, (r.exceptionOrNull() as StartRefused).check)
        assertEquals(3, runs().size)
    }

    @Test
    fun sameProgrammeTwiceRefused() = runBlocking {
        repo.start(programme("a"), Level.EASY, true, null).getOrThrow()
        val r = repo.start(programme("a"), Level.HARD, true, null)
        assertEquals(StartCheck.ALREADY_ACTIVE, (r.exceptionOrNull() as StartRefused).check)
    }

    @Test
    fun stoppedProgrammeCanStartAgain() = runBlocking {
        val first = repo.start(programme("a"), Level.EASY, true, null).getOrThrow()
        repo.stop(first.id)
        assertTrue(repo.start(programme("a"), Level.EASY, true, null).isSuccess)
        assertEquals(2, runs().size)
        assertEquals(1, repo.active().first().size)
    }

    @Test
    fun doneAt0030CountsForPreviousDay() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        at("2026-12-20T00:30:00Z")
        repo.setDone(run.id, true)
        val days = runs().single().days
        assertTrue(days.getValue(1).done)
        assertFalse(days.getValue(2).done)
    }

    @Test
    fun doneAt0030OnLastDayCounts() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        at("2026-12-26T00:30:00Z")
        repo.setDone(run.id, true)
        assertTrue(runs().single().days.getValue(7).done)
        assertTrue(repo.finishDue().isEmpty())
    }

    @Test
    fun cannotTickPastDay() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        at("2026-12-20T10:00:00Z")
        repo.setDone(run.id, true)
        repo.saveNote(run.id, "n", null)
        val days = runs().single().days
        assertFalse(days.getValue(1).done)
        assertTrue(days.getValue(2).done)
        assertNull(days.getValue(1).note)
        assertEquals("n", days.getValue(2).note)
    }

    @Test
    fun untickOnCurrentDay() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        repo.setDone(run.id, true)
        repo.setDone(run.id, false)
        assertFalse(runs().single().days.getValue(1).done)
    }

    @Test
    fun stopRecordsDay() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        at("2026-12-21T10:00:00Z")
        repo.stop(run.id)
        val r = runs().single()
        assertEquals(RunState.STOPPED, r.state)
        assertEquals(3, r.stoppedDay)
        repo.setDone(run.id, true)
        assertFalse(runs().single().days.getValue(3).done)
    }

    @Test
    fun finishDueFinishesOnce() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        at("2026-12-25T10:00:00Z")
        assertTrue(repo.finishDue().isEmpty())
        at("2026-12-26T10:00:00Z")
        val done = repo.finishDue()
        assertEquals(listOf(run.id), done.map { it.id })
        assertEquals(RunState.FINISHED, done.single().state)
        assertTrue(repo.finishDue().isEmpty())
        assertFalse(runs().single().finishSeen)
        repo.markFinishSeen(run.id)
        assertTrue(runs().single().finishSeen)
    }

    @Test
    fun snapshotSurvivesLibraryChange() = runBlocking {
        val run = repo.start(programme(title = "Old"), Level.HARD, true, null).getOrThrow()
        val newer = programme(title = "New", version = 2)
        assertEquals("New", newer.title.en)
        val stored = runs().single()
        assertEquals("Old", stored.programme.title.en)
        assertEquals(1, stored.programme.version)
        assertEquals("h1", stored.programme.dayList[0].levels.getValue(Level.HARD).task!!.en)
        assertEquals(run.id, stored.id)
    }

    @Test
    fun reminderCanChange() = runBlocking {
        val run = repo.start(programme(), Level.EASY, true, null).getOrThrow()
        repo.setReminder(run.id, LocalTime.of(7, 5))
        assertEquals(LocalTime.of(7, 5), runs().single().reminder)
        repo.setReminder(run.id, null)
        assertNull(runs().single().reminder)
    }
}
