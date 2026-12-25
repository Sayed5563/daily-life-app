package app.dailylife.save

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.settings.Lang
import app.dailylife.core.things.Thing
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.meals.MadeUp
import app.dailylife.run.MadeUpRuns
import app.dailylife.stopForTest
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.theme.Backdrop
import app.dailylife.ui.theme.DailyLifeTheme
import app.dailylife.ui.theme.Design
import app.dailylife.ui.theme.Paint
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Everything here is made up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2400dp", application = TodayTestApp::class)
class EverythingTest {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val c get() = app.container
    private val everything by lazy { Everything(app, c) }
    private val sql get() = c.db.openHelper.writableDatabase
    private val photo get() = File(app.filesDir, "programme-photos/one.jpg")
    private val adhan get() = File(app.filesDir, "adhan")

    @After fun tearDown() = c.db.close()

    private fun exec(vararg all: String) = all.forEach { sql.execSQL(it) }

    private fun fill() = runBlocking {
        exec(
            "INSERT INTO prayer_marks VALUES ('2027-03-01','FAJR',1),('2027-03-01','ASR',0)",
            "INSERT INTO limit_records VALUES (1,'2027-03-01','b','2027-03-01T10:00:00Z',30,31,1)",
            "INSERT INTO reading_entries VALUES (1,'2027-03-01','book',10,10),(2,'2027-03-01','book',10,10)",
            "INSERT INTO challenges VALUES (5,'2027-03-01',NULL,NULL,'Walk',1,'nice')",
            "INSERT INTO practice_entries VALUES (1,'2027-03-01','skill',NULL,20,'')",
            "INSERT INTO lock_off_events VALUES (1,77)",
            "INSERT INTO books VALUES ('book','Tales',NULL,20,1)",
            "INSERT INTO skills VALUES ('skill','Guitar','[]')",
            "INSERT INTO done_blocks VALUES ('2027-03-01','b')",
            "INSERT INTO override_days VALUES ('2027-03-02')",
            "INSERT INTO programme_runs VALUES ('r1','p','EASY',20000,NULL,'STOPPED',3,0,'{}',1)",
            "INSERT INTO programme_days VALUES ('r1',1,20000,1,'done','one.jpg')",
            "INSERT INTO learn_lessons VALUES ('p1','l1',20000,3,20000)",
            "INSERT INTO learn_reviews VALUES ('q1','p1','l1',20001,1)",
            "INSERT INTO learn_days VALUES (20000)",
            "INSERT INTO learn_paths_done VALUES ('p1',20000)",
            "DELETE FROM template_blocks WHERE template = 'STUDENT' AND position = 0",
        )
        c.meals.add(MadeUp.text(MadeUp.plan), MadeUp.today)
        c.meals.add(MadeUp.oldCopy(MadeUp.OLD_DAYS), MadeUp.today)
        c.runs.add(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, 3))
        c.wake.save(WakeAlarm(0, LocalTime.of(7, 0), "Up", DayOfWeek.entries.toSet(), true))
        c.settings.update { it.copy(things = listOf(Thing("t1", "Water plants", null, DayOfWeek.entries.toSet())), reminderMinutes = 25, adhanName = "Mine") }
        photo.parentFile!!.mkdirs(); photo.writeText("a picture"); adhan.writeText("a sound")
    }

    /** As on a new phone, after the first questions. */
    private fun wipe() = runBlocking {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { c.db.clearAllTables() }
        c.plan.seedIfEmpty()
        c.wake.alarms.value.forEach { c.wake.delete(it.id) }
        c.settings.update { it.copy(things = emptyList(), reminderMinutes = 15, adhanName = null) }
        photo.delete(); adhan.delete()
        Unit
    }

    /** Every row of every table, without the numbers that mean nothing. */
    private fun all(): Map<String, List<String>> = sql.query("SELECT name FROM sqlite_master WHERE type='table'").use { t ->
        buildList { while (t.moveToNext()) add(t.getString(0)) }
    }.filter { it != "sqlite_sequence" }.associateWith { table ->
        sql.query("SELECT * FROM `$table`").use { q ->
            buildList {
                while (q.moveToNext()) add((0 until q.columnCount).filter { q.getColumnName(it) !in setOf("id", "addedAt", "changedAt") || q.getType(it) == 3 }.joinToString { "${q.getColumnName(it)}=${q.getString(it)}" })
            }.sorted()
        }
    }

    private fun save(): ByteArray = runBlocking {
        val out = ByteArrayOutputStream()
        everything.write({ out }, { out.toByteArray().inputStream() })
        out.toByteArray()
    }

    private fun open(file: ByteArray) = runBlocking { everything.open(file.inputStream()) }
    private fun add(file: ByteArray, all: Boolean = true) = runBlocking { open(file).first!!.let { o -> everything.add(o, all).also { o.close() } as Restored.Done } }

    @Test fun everythingComesBackOnAnEmptyPhone() {
        fill()
        val before = all()
        assertTrue("nothing in " + before.filter { it.value.isEmpty() }.keys, before.filter { it.value.isEmpty() }.keys == setOf("override_blocks"))
        val file = save()
        wipe()
        val done = add(file)
        assertTrue("$done", done.matches)
        val after = all()
        before.keys.forEach { assertEquals(it, before[it], after[it]) }
        assertEquals("Up", c.wake.alarms.value.single().name)
        assertEquals("a picture" to "a sound", photo.readText() to adhan.readText())
        val s = runBlocking { c.settings.settings.first() }
        assertEquals(listOf("Water plants", 25, "Mine"), listOf(s.things.single().name, s.reminderMinutes, s.adhanName))
        // Nothing of the work is left lying about.
        assertEquals(emptyList<String>(), app.cacheDir.list()!!.filter { it.startsWith("save-") || it.startsWith("add-") || it.startsWith("everything") })
    }

    @Test fun theColoursComeBackToo() {
        fill()
        val mine = Design(Paint.GREEN, Backdrop.TINTED)
        app.saveDesign(mine)
        val file = save()
        app.saveDesign(Design())
        assertTrue(add(file).matches)
        assertEquals(mine, app.savedDesign())
        app.saveDesign(Design())
    }

    @Test fun addingTwiceAddsNothing() {
        fill()
        val before = all()
        val file = save()
        repeat(2) { assertTrue(add(file).matches) }
        assertEquals(before, all())
        assertEquals(1, c.wake.alarms.value.size)
    }

    @Test fun whatIsHereStays() {
        fill()
        val file = save()
        wipe()
        exec(
            "INSERT INTO prayer_marks VALUES ('2027-03-01','FAJR',0)", "INSERT INTO books VALUES ('mine','Mine',NULL,1,1)", "INSERT INTO reading_entries VALUES (1,'2027-03-09','mine',3,4)",
            "INSERT INTO challenges VALUES (9,'2027-03-01',NULL,NULL,'Sing',0,'')",
        )
        runBlocking { c.settings.update { it.copy(things = listOf(Thing("t2", "Call home", null, DayOfWeek.entries.toSet()))) } }
        val done = add(file)
        assertFalse("another challenge was here on that day", done.matches)
        val rows = all()
        assertTrue("date=2027-03-01, slot=FAJR, onTime=0" in rows.getValue("prayer_marks"))
        assertEquals(listOf("id=book, title=Tales, totalPages=null, currentPage=20, isCurrent=0", "id=mine, title=Mine, totalPages=null, currentPage=1, isCurrent=1"), rows["books"])
        assertEquals(3, rows.getValue("reading_entries").size)
        assertTrue(rows.getValue("challenges").single().contains("Sing"))
        assertEquals(setOf("Water plants", "Call home"), runBlocking { c.settings.settings.first() }.things.map { it.name }.toSet())
    }

    @Test fun onlyThreePartsCanBeAdded() {
        fill()
        val file = save()
        wipe()
        val done = add(file, all = false)
        assertTrue("$done", done.matches)
        assertEquals(setOf(CheckLine.Name.ALARMS, CheckLine.Name.MEALS, CheckLine.Name.RUNS), done.lines.map { it.name }.toSet())
        assertEquals(0, all().getValue("prayer_marks").size)
        assertEquals(15, runBlocking { c.settings.settings.first() }.reminderMinutes)
        assertFalse(photo.exists())
    }

    private fun change(file: ByteArray, each: (String, ByteArray) -> ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            ZipInputStream(file.inputStream()).use { i ->
                generateSequence { i.nextEntry }.forEach { e -> each(e.name, i.readBytes())?.let { z.putNextEntry(ZipEntry(e.name)); z.write(it); z.closeEntry() } }
            }
        }
        return out.toByteArray()
    }

    @Test fun badFilesChangeNothing() {
        fill()
        val file = save()
        val before = all()
        listOf(ByteArray(0), "hello".toByteArray(), "PK".toByteArray(), "{}".toByteArray(), file.copyOf(file.size / 2)).forEach {
            val r = runCatching { open(it) }.getOrNull()
            assertTrue("${it.size}: ${r?.second}", r == null || r.first == null && r.second == Restored.Wrong)
        }
        val newer = change(file) { n, b -> if (n == "everything.json") b.decodeToString().replace("\"database\":5", "\"database\":6").toByteArray() else b }
        assertEquals(Restored.TooNew, open(newer).second)
        wipe()
        val empty = all()
        val damaged = change(file) { n, b -> if (n == "rows.db") "rubbish".repeat(500).toByteArray() else b }
        val missing = change(file) { n, b -> if (n == "rows.db") null else b }
        listOf(damaged, missing).forEach { bad -> assertTrue(runCatching { add(bad) }.isFailure || all() == empty) ; assertEquals(empty, all()) }
        assertTrue(before != empty)
    }

    /** A photo's name in a file cannot lead out of the folder. */
    @Test fun aNameCannotLeaveItsFolder() {
        fill()
        val bad = change(save()) { _, b -> b }.let { f ->
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { z ->
                ZipInputStream(f.inputStream()).use { i -> generateSequence { i.nextEntry }.forEach { e -> z.putNextEntry(ZipEntry(e.name)); z.write(i.readBytes()); z.closeEntry() } }
                z.putNextEntry(ZipEntry("photos/../../evil.txt")); z.write(1); z.closeEntry()
            }
            out.toByteArray()
        }
        add(bad)
        assertFalse(File(app.filesDir, "evil.txt").exists() || File(app.filesDir.parentFile, "evil.txt").exists())
    }

    @Test fun oldFilesWorkHereToo() {
        val (asked, done) = open(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, 3).toByteArray())
        assertNull(asked)
        assertTrue((done as Restored.Old).runs != null)
        assertEquals(3, runBlocking { c.runs.runs.first() }.size)
        assertTrue((open(MadeUp.text(MadeUp.plan).toByteArray()).second as Restored.Old).meals != null)
    }

    @Test fun onTheScreen() {
        fill()
        val vm = SaveViewModel(everything, c) {}
        rule.setContent { DailyLifeTheme(Lang.EN) { SaveScreen(vm) {} } }
        fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.waitForIdle(); rule.onAllNodes(hasTestTag(tag), true).fetchSemanticsNodes().isNotEmpty() }
        val file = Uri.fromFile(File(app.cacheDir, "mine.zip"))
        vm.save(app.contentResolver, file)
        waitFor("save_result")
        vm.open(app.contentResolver, file)
        waitFor("save_ask")
        wipe()
        rule.onNodeWithTag("save_add_all").performScrollTo().performClick()
        waitFor("save_result")
        rule.onNodeWithTag("save_text", true).assertTextContains("Everything matches.")
        assertEquals(1, c.wake.alarms.value.size)
        vm.stopForTest()
    }
}
