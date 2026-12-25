package app.dailylife.save

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.Notifications
import app.dailylife.ui.inLanguage
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [folder]: null while it is off. [failed]: the last try did not work, so there is no new copy. */
data class AutoState(val folder: String? = null, val last: Instant? = null, val failed: Boolean = false, val busy: Boolean = false)

/** The folder the user chose. Files are named by their address, so only the app's own ones are ever touched. */
interface SaveFolder {
    fun keep(folder: String)
    fun release(folder: String)
    fun name(folder: String): String
    fun create(folder: String, name: String): String
    fun write(file: String): OutputStream
    fun read(file: String): InputStream
    fun delete(file: String)
}

private class PhoneFolder(context: Context) : SaveFolder {
    private val files = context.contentResolver
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    override fun keep(folder: String) = files.takePersistableUriPermission(Uri.parse(folder), flags)
    override fun release(folder: String) { runCatching { files.releasePersistableUriPermission(Uri.parse(folder), flags) } }

    override fun name(folder: String): String = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(folder)).substringAfter(':') }.getOrNull().orEmpty().ifBlank { "/" }

    override fun create(folder: String, name: String): String {
        val tree = Uri.parse(folder)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return checkNotNull(DocumentsContract.createDocument(files, parent, "application/zip", name)) { "The folder took no new file" }.toString()
    }

    override fun write(file: String): OutputStream = files.openOutputStream(Uri.parse(file), "wt")!!
    override fun read(file: String): InputStream = files.openInputStream(Uri.parse(file))!!
    override fun delete(file: String) { DocumentsContract.deleteDocument(files, Uri.parse(file)) }
}

/**
 * Once a week a copy of everything, in a folder the user chose. The last [KEEP] copies stay; an older one goes only after a newer one
 * was written and read back.
 */
class AutoSave(context: Context, private val container: AppContainer, private val files: SaveFolder = PhoneFolder(context)) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("auto_save", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AutoState> = _state

    private fun read() = AutoState(
        prefs.getString(FOLDER, null)?.let(files::name), prefs.getLong(LAST, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli), prefs.getBoolean(FAILED, false),
    )

    /** Turns it on for [folder], or moves it there, and makes the first copy at once. */
    suspend fun choose(folder: String) {
        lock.withLock {
            val old = prefs.getString(FOLDER, null)
            try {
                files.keep(folder)
            } catch (e: Exception) {
                Log.w(TAG, "The folder cannot be used", e)
                prefs.edit().putBoolean(FAILED, true).commit()
                _state.value = read()
                return
            }
            if (old != folder) {
                old?.let(files::release)
                // The copies in the old folder stay there: they are the user's now.
                prefs.edit().remove(MADE).remove(PART).commit()
            }
            prefs.edit().putString(FOLDER, folder).putBoolean(FAILED, false).putBoolean(TOLD, false).commit()
        }
        plan(app)
        run(now = true)
    }

    /** The copies that were made stay where they are. */
    suspend fun off() = lock.withLock {
        app.getSystemService(JobScheduler::class.java)?.cancel(JOB)
        prefs.getString(FOLDER, null)?.let(files::release)
        prefs.edit().clear().commit()
        Notifications.cancel(app, Notifications.ID_AUTO_SAVE)
        _state.value = read()
    }

    /** Makes a copy when one is due, or [now]. True unless it went wrong. */
    suspend fun run(now: Boolean = false): Boolean = lock.withLock {
        val folder = prefs.getString(FOLDER, null) ?: return true
        val at = container.clock.instant()
        val last = prefs.getLong(LAST, 0)
        // A last copy in the future means that the clock was wrong then.
        if (!now && last <= at.toEpochMilli() && Duration.between(Instant.ofEpochMilli(last), at) < EVERY) return true
        _state.value = read().copy(busy = true)
        try {
            withContext(Dispatchers.IO) { save(folder, at) }
            prefs.edit().putLong(LAST, at.toEpochMilli()).putBoolean(FAILED, false).putBoolean(TOLD, false).commit()
            Notifications.cancel(app, Notifications.ID_AUTO_SAVE)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "The copy was not made", e)
            // Said once, not every day; on the page itself it can be seen already.
            if (!now && !prefs.getBoolean(TOLD, false)) {
                Notifications.autoSaveFailed(app.inLanguage(container.settings.settings.first().lang))
                prefs.edit().putBoolean(TOLD, true).commit()
            }
            prefs.edit().putBoolean(FAILED, true).commit()
            false
        } finally {
            _state.value = read()
        }
    }

    private suspend fun save(folder: String, at: Instant) {
        // Half a file, from a time the phone stopped the app in the middle.
        prefs.getString(PART, null)?.let(::drop)
        val day = at.atZone(container.clock.zone).toLocalDate()
        val file = files.create(folder, "daily-life-auto-$day.zip")
        prefs.edit().putString(PART, file).commit()
        try {
            Everything(app, container).write({ files.write(file) }, { files.read(file) })
        } catch (e: Throwable) {
            withContext(NonCancellable) { drop(file) }
            throw e
        }
        val made = made()
        // A second copy on one day takes the place of the first, so pressing the button often never costs an older week.
        val (today, older) = made.partition { it.first == day }
        val stay = older.takeLast(KEEP - 1)
        prefs.edit().putString(MADE, (stay + (day to file)).joinToString("\n") { "${it.first} ${it.second}" }).remove(PART).commit()
        (today + (older - stay.toSet())).forEach { (_, old) -> if (old != file) runCatching { files.delete(old) } }
    }

    private fun drop(file: String) {
        runCatching { files.delete(file) }
        prefs.edit().remove(PART).commit()
    }

    private fun made(): List<Pair<LocalDate, String>> = prefs.getString(MADE, null).orEmpty().lines().filter { it.isNotBlank() }.mapNotNull { line ->
        runCatching { LocalDate.parse(line.substringBefore(' ')) to line.substringAfter(' ') }.getOrNull()
    }

    companion object {
        private const val TAG = "AutoSave"
        private const val FOLDER = "folder"
        private const val LAST = "last"
        private const val FAILED = "failed"
        private const val TOLD = "told"
        private const val MADE = "made"
        private const val PART = "part"
        const val KEEP = 4
        const val JOB = 700
        val EVERY: Duration = Duration.ofDays(7)

        /** Looks once a day whether a copy is due, so one that failed is tried again the next day. It survives a restart. */
        fun plan(context: Context) {
            val jobs = context.getSystemService(JobScheduler::class.java) ?: return
            if (jobs.getPendingJob(JOB) != null) return
            runCatching {
                jobs.schedule(
                    JobInfo.Builder(JOB, ComponentName(context, AutoSaveJob::class.java)).setPeriodic(Duration.ofDays(1).toMillis())
                        .setPersisted(true).setRequiresBatteryNotLow(true).build(),
                )
            }.onFailure { Log.e(TAG, "Planning the copy failed", it) }
        }
    }
}

/** Runs only after the first unlock: before that nothing can be read. */
class AutoSaveJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as DailyLifeApp
        job = app.appScope.launch {
            try {
                app.container.autoSave.run()
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return true
    }
}
