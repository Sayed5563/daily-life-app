package app.dailylife.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.ActiveUnlock
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.LockOffEvent
import app.dailylife.core.stats.PrayerMark
import app.dailylife.core.stats.ReadingEntry
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoriesTest {
    private lateinit var db: AppDatabase
    private lateinit var file: File
    private lateinit var store: SettingsStore
    private lateinit var plan: PlanRepository
    private lateinit var logs: LogRepository
    private lateinit var library: LibraryRepository
    private val day = LocalDate.of(2027, 1, 4)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        file = File.createTempFile("settings", ".preferences_pb").also { it.delete() }
        store = SettingsStore(context, produceFile = { file })
        plan = PlanRepository(db)
        logs = LogRepository(db, ZoneId.of("UTC"))
        library = LibraryRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
        file.delete()
    }

    private fun block(id: String, anchor: Anchor = Anchor.Clock(LocalTime.of(9, 0))) =
        Block(id, BlockKind.CUSTOM, "Task $id", anchor, 30, timeLimitMinutes = 20)

    @Test
    fun defaultsWhenNothingStored() = runBlocking {
        assertEquals(app.dailylife.core.settings.AppSettings(), store.settings.first())
        assertEquals(app.dailylife.core.lock.LockState(), store.lockState.first())
        assertNull(store.activeLimit.first())
    }

    @Test
    fun settingsRoundTrip() = runBlocking {
        val leeds = Place("Leeds", Coordinates(53.8, -1.55), ZoneId.of("Europe/London"))
        store.update { it.copy(lang = Lang.AR, place = leeds, nudges = mapOf(PrayerSlot.MAGHRIB_ISHA to 2)) }
        val read = store.settings.first()
        assertEquals(Lang.AR, read.lang)
        assertEquals(leeds, read.place)
        assertEquals(mapOf(PrayerSlot.MAGHRIB_ISHA to 2), read.nudges)
        assertEquals(app.dailylife.core.settings.AppSettings().week, read.week)
    }

    @Test
    fun activeLimitRoundTripAndClear() = runBlocking {
        val s = TimeLimitSession("b1", Instant.parse("2027-01-04T10:00:00Z"), 45, extended = true)
        store.setActiveLimit(s)
        assertEquals(s, store.activeLimit.first())
        store.setActiveLimit(null)
        assertNull(store.activeLimit.first())
    }

    @Test
    fun lockStateRoundTrip() = runBlocking {
        val active = ActiveUnlock("com.google.android.youtube", Instant.parse("2027-01-04T23:40:00Z"))
        store.updateLock { it.copy(unlocksUsed = mapOf(day to 1), active = active) }
        val read = store.lockState.first()
        assertEquals(mapOf(day to 1), read.unlocksUsed)
        assertEquals(active, read.active)
        assertNull(read.wait)
    }

    @Test
    fun seedOnceOnly() = runBlocking {
        plan.seedIfEmpty()
        plan.seedIfEmpty()
        val templates = plan.templateBlocks().first()
        assertEquals(8, templates.getValue(DayTemplate.STUDENT).size)
        DayTemplate.entries.forEach {
            assertEquals(app.dailylife.core.plan.Templates.blocks(it), templates.getValue(it))
        }
    }

    @Test
    fun saveTemplateReplacesAndKeepsAnchors() = runBlocking {
        plan.seedIfEmpty()
        val custom = listOf(block("a"), block("b", Anchor.AfterPrayer(PrayerSlot.FAJR, 25)))
        plan.saveTemplate(DayTemplate.WORKER, custom)
        assertEquals(custom, plan.templateBlocks().first().getValue(DayTemplate.WORKER))
        assertEquals(8, plan.templateBlocks().first().getValue(DayTemplate.STUDENT).size)
    }

    @Test
    fun overrideStoredPerDate() = runBlocking {
        val other = day.plusDays(1)
        plan.saveOverride(day, listOf(block("a"), block("b")))
        plan.saveOverride(other, listOf(block("c")))
        plan.saveOverride(day, listOf(block("d")))
        val read = plan.overrides(day, other).first()
        assertEquals(listOf(block("d")), read.getValue(day))
        assertEquals(listOf(block("c")), read.getValue(other))
        assertEquals(emptyMap<LocalDate, List<Block>>(), plan.overrides(day.plusDays(5), day.plusDays(9)).first())
    }

    @Test
    fun emptyOverrideIsDistinctFromNoOverride() = runBlocking {
        plan.saveOverride(day, emptyList())
        assertEquals(mapOf(day to emptyList<Block>()), plan.overrides(day, day).first())
        plan.saveOverride(day, listOf(block("a")))
        assertEquals(mapOf(day to listOf(block("a"))), plan.overrides(day, day).first())
        plan.saveOverride(day, emptyList())
        assertEquals(mapOf(day to emptyList<Block>()), plan.overrides(day, day).first())
    }

    @Test
    fun doneBlocksToggle() = runBlocking {
        plan.setBlockDone(day, "a", true)
        plan.setBlockDone(day, "b", true)
        plan.setBlockDone(day, "a", false)
        assertEquals(setOf("b"), plan.doneBlockIds(day).first())
    }

    @Test
    fun prayerMarkReplaces() = runBlocking {
        logs.markPrayer(PrayerMark(day, PrayerSlot.FAJR, false))
        logs.markPrayer(PrayerMark(day, PrayerSlot.FAJR, true))
        val marks = logs.logs(day, day).first().prayers
        assertEquals(listOf(PrayerMark(day, PrayerSlot.FAJR, true)), marks)
    }

    @Test
    fun challengeIsOnePerDay() = runBlocking {
        logs.saveChallenge(ChallengeEntry(day, "i1", null, "first", false))
        logs.saveChallenge(ChallengeEntry(day, null, "s1", "second", true, "done well"))
        val read = logs.logs(day, day).first().challenges
        assertEquals(listOf(ChallengeEntry(day, null, "s1", "second", true, "done well")), read)
    }

    @Test
    fun logsFilteredByDateRange() = runBlocking {
        val record = TimeLimitRecord("b1", Instant.parse("2027-01-04T10:00:00Z"), 30, 40, 10)
        for (d in listOf(day.minusDays(1), day, day.plusDays(1))) {
            logs.markPrayer(PrayerMark(d, PrayerSlot.DHUHR_ASR, true))
            logs.addLimit(d, record)
            logs.addReading(ReadingEntry(d, "book", 5, 10))
            logs.addLockOff(LockOffEvent(d.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC)))
        }
        val read = logs.logs(day, day).first()
        assertEquals(listOf(day), read.prayers.map { it.date })
        assertEquals(listOf(day to record), read.limits)
        assertEquals(listOf(day), read.reading.map { it.date })
        assertEquals(listOf(LockOffEvent(day.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC))), read.lockOff)
        assertEquals(3, logs.logs(day.minusDays(1), day.plusDays(1)).first().prayers.size)
    }

    @Test
    fun setCurrentMakesExactlyOneBookCurrent() = runBlocking {
        library.saveBook(Book("a", "A", 100, 0))
        library.saveBook(Book("b", "B", null, 3))
        assertEquals("a", library.currentBook.first()?.id)
        library.setCurrent("b")
        assertEquals(Book("b", "B", null, 3), library.currentBook.first())
        assertEquals(1, db.libraryDao().currentCount())
        library.saveBook(Book("b", "B", 200, 9))
        assertEquals(Book("b", "B", 200, 9), library.currentBook.first())
    }

    @Test
    fun skillsRoundTripAndDelete() = runBlocking {
        val skill = Skill("s1", "Guitar", listOf(SkillStep("1", "Chords", true), SkillStep("2", "Scales")))
        library.saveSkill(skill)
        assertEquals(listOf(skill), library.skills.first())
        library.deleteSkill("s1")
        assertEquals(emptyList<Skill>(), library.skills.first())
    }
}
