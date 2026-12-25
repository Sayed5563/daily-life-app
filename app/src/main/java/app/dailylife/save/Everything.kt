package app.dailylife.save

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import app.dailylife.AppContainer
import app.dailylife.programme.RunState
import app.dailylife.core.settings.AppSettings
import app.dailylife.data.ALL_MIGRATIONS
import app.dailylife.focus.FocusTracker
import app.dailylife.me.settings.FeatureSwitch
import app.dailylife.data.AppDatabase
import app.dailylife.data.AppSettingsDto
import app.dailylife.data.toDto
import app.dailylife.data.toSettings
import app.dailylife.meals.MealsAdded
import app.dailylife.run.RunsAdded
import app.dailylife.wake.WakeBackup
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What is in a file, to show before anything is added. */
@Serializable
data class SavedCounts(val alarms: Int, val mealDays: Int, val runs: Int, val prayers: Int, val things: Int, val photos: Int, val other: Int, val focus: Int = 0)

/** One line of the check: how many the file has, and how many of those are in the app now. */
data class CheckLine(val name: Name, val file: Int, val app: Int) {
    enum class Name { ALARMS, MEALS, RUNS, PRAYERS, THINGS, FOCUS, PHOTOS, OTHER }
}

sealed interface Restored {
    /** Not a file of this app or of the old ones. */
    data object Wrong : Restored

    /** Saved by a newer version of the app. */
    data object TooNew : Restored

    /** [lostSounds]: alarms whose own sound was not in the file. [newRuns]: a running plan that was added from the file, and so on. */
    data class Done(val lines: List<CheckLine>, val lostSounds: Int) : Restored {
        val matches: Boolean get() = lines.all { it.file == it.app } && lostSounds == 0
    }

    /** One of the old files: a plan, a copy of the old apps, or only alarms. */
    data class Old(val meals: MealsAdded?, val runs: RunsAdded?, val alarms: WakeBackup.Added?) : Restored
}

/**
 * Everything the app knows, in one file, and back. Adding a file only adds: nothing that is in the app is removed or changed,
 * except that the settings become those of the file when the whole file is added.
 */
class Everything(context: Context, private val container: AppContainer) {
    private val app = context.applicationContext
    private val db get() = container.db

    @Serializable
    private data class Saved(val dailyLifeEverything: Int, val savedAt: String, val database: Int, val counts: SavedCounts, val settings: AppSettingsDto, val look: String, val design: Map<String, String> = emptyMap())

    /** [file] is the app's own copy; it is deleted by [close]. */
    class Opened internal constructor(internal val file: File, val at: Instant, val counts: SavedCounts, internal val settings: AppSettings, internal val look: String, internal val design: Map<String, String>) {
        fun close() { file.delete() }
    }

    /** Writes the file, and answers only when [again] reads back the same bytes. */
    suspend fun write(out: () -> OutputStream, again: () -> InputStream): SavedCounts {
        val zip = temp()
        try {
            val counts = pack(zip)
            out().use { o -> zip.inputStream().use { it.copyTo(o) } }
            check(again().use { a -> zip.inputStream().use { b -> same(a, b) } }) { "What was written is not what can be read" }
            return counts
        } finally {
            zip.delete()
        }
    }

    private suspend fun pack(zip: File): SavedCounts {
        val meals = container.meals.save()
        val runs = container.runs.save()
        val alarms = temp()
        val rows = File(app.cacheDir, "save-${UUID.randomUUID()}.db")
        try {
            alarms.outputStream().use { WakeBackup(container.wake, container.wakeSounds, app.cacheDir).write(it) }
            val settings = container.settings.settings.first()
            val photos = photoFiles()
            val copy = open(rows)
            try {
                db.withTransaction {
                    val from = db.openHelper.writableDatabase
                    val to = copy.openHelper.writableDatabase
                    to.beginTransaction()
                    try {
                        for (table in tables(from)) from.rows(table) { to.insert(table, SQLiteDatabase.CONFLICT_ABORT, it) }
                        to.setTransactionSuccessful()
                    } finally {
                        to.endTransaction()
                    }
                }
                val counts = copy.openHelper.writableDatabase.let { c ->
                    // One file, without the log beside it.
                    c.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                    val all = tables(c).associateWith { c.count(it) }
                    SavedCounts(
                        container.wake.alarms.value.count { !it.timer }, mealDays(), container.runs.runs.first().size, all.getValue(PRAYERS), settings.things.size, photos.size,
                        all.filterKeys { it != PRAYERS }.values.sum(), container.focus.state.value.spans.size,
                    )
                }
                copy.close()
                ZipOutputStream(zip.outputStream()).use { z ->
                    fun put(name: String, input: InputStream) {
                        z.putNextEntry(ZipEntry(name))
                        input.use { it.copyTo(z) }
                        z.closeEntry()
                    }
                    val saved = Saved(1, container.clock.instant().toString(), DATABASE, counts, settings.toDto(), app.lookPrefs.getString(LOOK, null).orEmpty(), app.savedDesign().names())
                    put(LIST, json.encodeToString(Saved.serializer(), saved).byteInputStream())
                    put(ROWS, rows.inputStream())
                    put(MEALS, meals.byteInputStream())
                    put(RUNS, runs.byteInputStream())
                    put(ALARMS, alarms.inputStream())
                    put(FOCUS, FocusTracker.text(container.focus.state.value.copy(run = null)).byteInputStream())
                    adhan.takeIf { it.isFile }?.let { put(ADHAN, it.inputStream()) }
                    photos.forEach { put(PHOTOS + it.name, it.inputStream()) }
                }
                return counts
            } finally {
                copy.close()
            }
        } finally {
            alarms.delete()
            deleteDatabase(rows)
        }
    }

    private suspend fun mealDays() = container.meals.book.first().days.size

    /** Looks into a file. An old file has nothing to ask about, so it is added at once ([Restored.Old]). */
    suspend fun open(input: InputStream): Pair<Opened?, Restored?> {
        val file = temp()
        var keep = false
        try {
            input.use { i -> file.outputStream().use { o -> if (!i.copyUpTo(o, MAX_FILE)) return null to Restored.Wrong } }
            val zip = file.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
            if (!zip) return null to old(file)
            val saved = ZipFile(file).use { z -> z.getEntry(LIST)?.let { e -> json.decodeFromString(Saved.serializer(), z.text(e)) } }
                ?: return null to (WakeBackup(container.wake, container.wakeSounds, app.cacheDir).read(file.inputStream())?.let { Restored.Old(null, null, it) } ?: Restored.Wrong)
            if (saved.dailyLifeEverything > 1 || saved.database > DATABASE) return null to Restored.TooNew
            keep = true
            return Opened(file, Instant.parse(saved.savedAt), saved.counts, saved.settings.toSettings(), saved.look, saved.design) to null
        } finally {
            if (!keep) file.delete()
        }
    }

    private suspend fun old(file: File): Restored {
        if (file.length() > MAX_TEXT) return Restored.Wrong
        val text = file.readText()
        val meals = container.meals.add(text, container.today()).takeIf { it != MealsAdded.Wrong }
        val runs = container.runs.add(text).takeIf { it != RunsAdded.Wrong }
        val alarms = WakeBackup(container.wake, container.wakeSounds, app.cacheDir).read(file.inputStream())
        return if (meals == null && runs == null && alarms == null) Restored.Wrong else Restored.Old(meals, runs, alarms)
    }

    /** Adds [opened]. With [all] false only alarms, meals and running. */
    suspend fun add(opened: Opened, all: Boolean): Restored = ZipFile(opened.file).use { z ->
        fun need(name: String) = z.getEntry(name) ?: throw IllegalArgumentException("$name is missing")
        val lines = mutableListOf<CheckLine>()
        // Everything is read once first, which also finds damage: nothing has been added yet.
        for (name in listOf(MEALS, RUNS, ALARMS)) need(name)
        val nothing = object : OutputStream() { override fun write(b: Int) = Unit; override fun write(b: ByteArray, off: Int, len: Int) = Unit }
        for (e in z.entries()) z.getInputStream(e).use { it.copyTo(nothing) }
        val rows = File(app.cacheDir, "add-${UUID.randomUUID()}.db")
        try {
            if (all) {
                z.getInputStream(need(ROWS)).use { i -> rows.outputStream().use { i.copyTo(it) } }
                val from = open(rows)
                try {
                    val rowsIn = from.openHelper.writableDatabase
                    // A damaged database opens as an empty one.
                    val counts = tables(rowsIn).associateWith { rowsIn.count(it) }
                    check(counts[PRAYERS] == opened.counts.prayers && counts.values.sum() == opened.counts.prayers + opened.counts.other) { "Rows are missing" }
                    lines += addRows(rowsIn)
                } finally {
                    from.close()
                }
            }
        } finally {
            deleteDatabase(rows)
        }

        val meals = container.meals.add(z.text(need(MEALS)), container.today())
        if (opened.counts.mealDays > 0 || meals is MealsAdded.Days) {
            lines.add(0, CheckLine(CheckLine.Name.MEALS, opened.counts.mealDays, (meals as? MealsAdded.Days)?.app?.days ?: 0))
        }
        val runs = container.runs.add(z.text(need(RUNS)))
        lines.add(1.coerceAtMost(lines.size), CheckLine(CheckLine.Name.RUNS, opened.counts.runs, (runs as? RunsAdded.Runs)?.app?.count ?: 0))
        val alarms = WakeBackup(container.wake, container.wakeSounds, app.cacheDir).read(z.getInputStream(need(ALARMS)))
        lines.add(0, CheckLine(CheckLine.Name.ALARMS, opened.counts.alarms, alarms?.let { it.added + it.already } ?: 0))

        if (all) {
            var photos = 0
            val dir = File(app.filesDir, PHOTO_DIR)
            for (e in z.entries()) {
                if (!e.name.startsWith(PHOTOS)) continue
                // Only the last part of the name, so a file can never be put anywhere else.
                val target = File(dir, File(e.name).name)
                if (!target.exists()) {
                    dir.mkdirs()
                    val new = File(dir, target.name + ".tmp")
                    z.getInputStream(e).use { i -> new.outputStream().use { i.copyTo(it) } }
                    check(new.renameTo(target))
                }
                photos++
            }
            lines += CheckLine(CheckLine.Name.PHOTOS, opened.counts.photos, photos)
            z.getEntry(ADHAN)?.let { e ->
                val new = File(app.filesDir, "adhan.new")
                z.getInputStream(e).use { i -> new.outputStream().use { i.copyTo(it) } }
                check(new.renameTo(adhan))
            }
            container.settings.update { mine ->
                val ids = opened.settings.things.map { it.id }.toSet()
                opened.settings.copy(
                    lang = mine.lang, setupDone = mine.setupDone || opened.settings.setupDone, place = opened.settings.place ?: mine.place,
                    things = opened.settings.things + mine.things.filter { it.id !in ids },
                )
            }
            z.getEntry(FOCUS)?.let { e ->
                val old = FocusTracker.read(z.text(e))
                container.focus.add(old)
                val here = container.focus.state.value.spans.toSet()
                lines += CheckLine(CheckLine.Name.FOCUS, old.spans.size, old.spans.count { it in here })
            }
            FeatureSwitch(app, container).apply()
            if (opened.design.isNotEmpty()) app.saveDesign(designOf(opened.design))
            opened.look.takeIf { it.isNotEmpty() }?.let { name -> Look.entries.firstOrNull { it.name == name }?.let { app.saveLook(it) } }
            val things = container.settings.settings.first().things.map { it.id }.toSet()
            lines += CheckLine(CheckLine.Name.THINGS, opened.settings.things.size, opened.settings.things.count { it.id in things })
        }
        Restored.Done(lines.filter { it.file > 0 || it.app > 0 }, alarms?.lostSounds ?: 0)
    }

    /** Copies what is missing, table after table, and counts how much of the file is here afterwards. */
    private suspend fun addRows(from: SupportSQLiteDatabase): List<CheckLine> = db.withTransaction {
        val to = db.openHelper.writableDatabase
        // The days this app came with are nobody's own yet, so they make room for those of the file.
        if (from.count("template_blocks") > 0 && container.plan.isBuiltIn()) to.execSQL("DELETE FROM template_blocks")
        val here = to.texts("SELECT date FROM override_days")
        val going = to.texts("SELECT programmeId FROM programme_runs WHERE state = '${RunState.ACTIVE.name}'")
        val runsHere = to.texts("SELECT id FROM programme_runs")
        val hasWeek = to.count("template_blocks") > 0
        val hasBook = to.count("books", "isCurrent = 1") > 0
        // What the app has its own of, and only one can be.
        fun leaveOut(table: String, row: ContentValues): Boolean = when (table) {
            "template_blocks" -> hasWeek
            "override_blocks" -> row.getAsString("date") in here
            "programme_runs" -> row.getAsString("state") == RunState.ACTIVE.name && row.getAsString("id") !in runsHere && row.getAsString("programmeId") in going
            else -> false
        }
        var prayers = 0 to 0
        var other = 0 to 0
        val leftRuns = mutableSetOf<String>()
        for (table in tables(from)) {
            var file = 0
            var app = 0
            val times = mutableMapOf<String, Int>()
            from.rows(table) { row ->
                if (leaveOut(table, row)) {
                    if (table == "programme_runs") leftRuns += row.getAsString("id")
                    file++
                    if (to.times(table, row) > 0) app++
                    return@rows
                }
                if (table == "programme_days" && row.getAsString("runId") in leftRuns) { file++; return@rows }
                if (table == "books" && hasBook) row.put("isCurrent", 0)
                file++
                if (table in NUMBERED) {
                    // The number means nothing outside its own app: the same row is one with the same content.
                    row.remove("id")
                    // Two that are quite the same in the file (ten pages, twice) are two here as well.
                    val nth = times.merge(row.keySet().joinToString("\u0000") { "${row.get(it)}" }, 1, Int::plus)!!
                    if (to.times(table, row) < nth) to.insert(table, SQLiteDatabase.CONFLICT_IGNORE, row)
                    if (to.times(table, row) >= nth) app++
                } else {
                    to.insert(table, SQLiteDatabase.CONFLICT_IGNORE, row)
                    if (to.times(table, ContentValues().apply { to.keys(table).forEach { k -> putAny(k, row.get(k)) } }) > 0) app++
                }
            }
            if (table == PRAYERS) prayers = file to app else other = other.first + file to other.second + app
        }
        listOf(CheckLine(CheckLine.Name.PRAYERS, prayers.first, prayers.second), CheckLine(CheckLine.Name.OTHER, other.first, other.second))
    }

    private val adhan get() = File(app.filesDir, "adhan")
    private fun photoFiles() = File(app.filesDir, PHOTO_DIR).listFiles { f -> f.isFile && f.name.endsWith(".jpg") }.orEmpty().toList()
    private fun temp() = File.createTempFile("everything", null, app.cacheDir)

    /** A second database of the same shape; an older one is brought up to date by opening it. */
    private fun open(file: File): AppDatabase = Room.databaseBuilder(app, AppDatabase::class.java, file.path)
        .addMigrations(*ALL_MIGRATIONS).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()

    private fun deleteDatabase(file: File) { SQLiteDatabase.deleteDatabase(file) }

    private fun ZipFile.text(e: ZipEntry): String {
        val out = java.io.ByteArrayOutputStream()
        require(getInputStream(e).use { it.copyUpTo(out, MAX_TEXT) }) { "${e.name} is too long" }
        return out.toByteArray().decodeToString()
    }

    private companion object {
        const val DATABASE = 5
        const val LIST = "everything.json"
        const val ROWS = "rows.db"
        const val MEALS = "meals.json"
        const val RUNS = "runs.json"
        const val ALARMS = "alarms.zip"
        const val FOCUS = "focus.json"
        const val ADHAN = "adhan"
        const val PHOTOS = "photos/"
        const val PHOTO_DIR = "programme-photos"
        const val PRAYERS = "prayer_marks"
        const val MAX_FILE = 2_000L * 1024 * 1024
        const val MAX_TEXT = 50L * 1024 * 1024
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** They have files of their own in the zip, with their own rules for adding. */
        val OWN = setOf("meal_plans", "meal_days", "runs", "run_state")

        /** Tables whose key is only a running number. */
        val NUMBERED = setOf("limit_records", "reading_entries", "challenges", "practice_entries", "lock_off_events")

        fun tables(db: SupportSQLiteDatabase): List<String> =
            db.texts("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").filter { it !in OWN && !it.startsWith("sqlite_") && it != "android_metadata" && it != "room_master_table" }
                // The runs of programmes before their days, the blocks of a changed day before the day.
                .sortedBy { listOf("programme_runs", "programme_days", "override_blocks", "override_days").indexOf(it) }

        fun SupportSQLiteDatabase.texts(sql: String): List<String> = query(sql).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        fun SupportSQLiteDatabase.count(table: String, where: String = "1"): Int = query("SELECT COUNT(*) FROM `$table` WHERE $where").use { it.moveToFirst(); it.getInt(0) }
        fun SupportSQLiteDatabase.keys(table: String): List<String> =
            query("PRAGMA table_info(`$table`)").use { c -> buildList { while (c.moveToNext()) if (c.getInt(c.getColumnIndexOrThrow("pk")) > 0) add(c.getString(c.getColumnIndexOrThrow("name"))) } }

        /** How often [row] is in [table]. */
        fun SupportSQLiteDatabase.times(table: String, row: ContentValues): Int {
            val columns = row.keySet().toList()
            return query("SELECT COUNT(*) FROM `$table` WHERE ${columns.joinToString(" AND ") { "`$it` IS ?" }}", columns.map(row::get).toTypedArray()).use { it.moveToFirst(); it.getInt(0) }
        }

        fun SupportSQLiteDatabase.rows(table: String, each: (ContentValues) -> Unit) = query("SELECT * FROM `$table`").use { c ->
            while (c.moveToNext()) {
                val row = ContentValues()
                for (i in 0 until c.columnCount) when (c.getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> row.putNull(c.getColumnName(i))
                    Cursor.FIELD_TYPE_INTEGER -> row.put(c.getColumnName(i), c.getLong(i))
                    Cursor.FIELD_TYPE_FLOAT -> row.put(c.getColumnName(i), c.getDouble(i))
                    else -> row.put(c.getColumnName(i), c.getString(i))
                }
                each(row)
            }
        }

        fun ContentValues.putAny(key: String, value: Any?) = when (value) {
            null -> putNull(key)
            is Long -> put(key, value)
            is Int -> put(key, value)
            is Double -> put(key, value)
            else -> put(key, value.toString())
        }

        /** False when there is more than [max]. */
        fun InputStream.copyUpTo(out: OutputStream, max: Long): Boolean {
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = read(buffer)
                if (n < 0) return true
                total += n
                if (total > max) return false
                out.write(buffer, 0, n)
            }
        }

        fun same(a: InputStream, b: InputStream): Boolean {
            val x = a.buffered()
            val y = b.buffered()
            while (true) {
                val n = x.read()
                if (n != y.read()) return false
                if (n < 0) return true
            }
        }
    }
}

/** The day it is where the user prays, like everywhere in the app. */
internal suspend fun AppContainer.today(): LocalDate = clock.instant().atZone(settings.settings.first().place?.zone ?: clock.zone).toLocalDate()
