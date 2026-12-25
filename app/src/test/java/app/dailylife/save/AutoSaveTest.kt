package app.dailylife.save

import app.dailylife.TestBase
import android.app.Application
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.Notifications
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AutoSaveTest.App::class)
class AutoSaveTest {
    class App : TestBase() {
        var time: Instant = Instant.parse("2027-03-20T10:00:00Z")
        override val rescheduleOnStart = false
        override fun createContainer() = AppContainer(this, object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId?): Clock = fixed(time, zone)
            override fun instant(): Instant = time
        })
    }

    private class FakeFolder : SaveFolder {
        val made = linkedMapOf<String, ByteArrayOutputStream>()
        var broken = false
        var gone = false
        override fun keep(folder: String) { if (gone) throw SecurityException() }
        override fun release(folder: String) = Unit
        override fun name(folder: String) = folder
        override fun create(folder: String, name: String): String {
            if (gone) throw IOException("gone")
            return generateSequence(0) { it + 1 }.map { "$folder/$name#$it" }.first { it !in made }.also { made[it] = ByteArrayOutputStream() }
        }
        override fun write(file: String) = made.getValue(file)
        override fun read(file: String) = ByteArrayInputStream(made.getValue(file).toByteArray().let { if (broken) it.copyOf(it.size / 2) else it })
        override fun delete(file: String) { made.remove(file) ?: throw IOException("not there") }
    }

    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private val folder = FakeFolder()
    private val auto by lazy { AutoSave(app, app.container, folder) }
    private val shade get() = shadowOf(app.getSystemService(NotificationManager::class.java))
    private fun days() = folder.made.keys.map { it.substringAfter("auto-").substringBefore(".zip") }
    private fun later(days: Long, run: Boolean = true) = runBlocking { app.time += Duration.ofDays(days); if (run) auto.run() else true }

    @Before fun setUp() = shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    @After fun tearDown() = app.container.db.close()

    @Test fun onceAWeekAndTheLastFourStay() = runBlocking {
        auto.run()
        assertTrue("off: nothing happens", folder.made.isEmpty())
        auto.choose("mine")
        assertEquals(listOf("2027-03-20"), days())
        assertNotNull(app.getSystemService(JobScheduler::class.java).getPendingJob(AutoSave.JOB))
        later(6)
        assertEquals(1, folder.made.size)
        later(1)
        assertEquals(listOf("2027-03-20", "2027-03-27"), days())
        repeat(3) { later(7) }
        assertEquals(listOf("2027-03-27", "2027-04-03", "2027-04-10", "2027-04-17"), days())
        // It can be read back like any other copy.
        val (opened, _) = Everything(app, app.container).open(folder.read(folder.made.keys.last()))
        assertNotNull(opened)
        opened!!.close()
    }

    @Test fun manyCopiesOnOneDayCostNoOlderWeek() = runBlocking {
        auto.choose("mine")
        repeat(2) { later(7) }
        repeat(6) { auto.run(now = true) }
        assertEquals(listOf("2027-03-20", "2027-03-27", "2027-04-03"), days())
    }

    @Test fun oneThatGoesWrongLeavesNoHalfFileAndNoOldOneIsLost() = runBlocking {
        auto.choose("mine")
        folder.broken = true
        assertFalse(later(7))
        assertEquals(listOf("2027-03-20"), days())
        assertTrue(auto.state.value.failed)
        assertNotNull(shade.getNotification(Notifications.ID_AUTO_SAVE))
        // Said once, and tried again every day.
        Notifications.cancel(app, Notifications.ID_AUTO_SAVE)
        assertFalse(later(1))
        assertNull(shade.getNotification(Notifications.ID_AUTO_SAVE))
        folder.broken = false
        assertTrue(later(1))
        assertEquals(listOf("2027-03-20", "2027-03-29"), days())
        assertFalse(auto.state.value.failed)
    }

    @Test fun aFolderThatCannotBeUsedIsNotTaken() = runBlocking {
        folder.gone = true
        auto.choose("mine")
        assertEquals(AutoState(failed = true), auto.state.value)
    }

    @Test fun turningItOffOrMovingItKeepsTheCopies() = runBlocking {
        auto.choose("mine")
        auto.choose("other")
        assertEquals(2, folder.made.size)
        auto.off()
        later(30)
        assertEquals(2, folder.made.size)
        assertEquals(AutoState(), auto.state.value)
        assertNull(app.getSystemService(JobScheduler::class.java).getPendingJob(AutoSave.JOB))
    }

    /** The phone's own way of giving a folder, with one that keeps its files in the test's own place. */
    class Files : DocumentsProvider() {
        private val root get() = File(context!!.cacheDir, "picked").apply { mkdirs() }
        override fun onCreate() = true
        override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf())
        override fun queryDocument(id: String, projection: Array<out String>?): Cursor = MatrixCursor(arrayOf())
        override fun queryChildDocuments(id: String, projection: Array<out String>?, order: String?): Cursor = MatrixCursor(arrayOf())
        override fun isChildDocument(parent: String, id: String) = id.startsWith(parent)
        override fun createDocument(parent: String, mime: String, name: String): String = "$parent/$name".also { File(root, name).createNewFile() }
        override fun deleteDocument(id: String) { check(File(root, id.substringAfterLast('/')).delete()) }
        override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
            ParcelFileDescriptor.open(File(root, id.substringAfterLast('/')), ParcelFileDescriptor.parseMode(mode))
    }

    @Test fun theRealWayThroughThePhonesFolders() = runBlocking {
        Robolectric.buildContentProvider(Files::class.java).create(ProviderInfo().apply {
            authority = "test.files"; exported = true; grantUriPermissions = true
            readPermission = "android.permission.MANAGE_DOCUMENTS"; writePermission = "android.permission.MANAGE_DOCUMENTS"
        })
        val real = app.container.autoSave
        real.choose(DocumentsContract.buildTreeDocumentUri("test.files", "primary:Documents/Mine").toString())
        assertEquals("Documents/Mine", real.state.value.folder)
        assertFalse(real.state.value.failed)
        val kept = File(app.cacheDir, "picked")
        assertEquals(listOf("daily-life-auto-2027-03-20.zip"), kept.list()!!.toList())
        repeat(4) { app.time += Duration.ofDays(7); assertTrue(real.run()) }
        assertEquals(4, kept.list()!!.size)
    }
}
