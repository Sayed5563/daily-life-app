package app.dailylife.wake

import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import app.dailylife.core.wake.WakeLevel
import app.dailylife.core.wake.WakeTaskKind
import app.dailylife.core.wake.WakeVibration
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject

/** The alarms in one file, with the user's own sounds inside. Adding a file never changes or removes what is there. */
class WakeBackup(private val wake: WakeAlarms, private val sounds: WakeSounds, private val tempDir: File) {
    @Serializable
    private data class Saved(val dailyLifeAlarms: Int, val alarms: List<JsonObject>, val sounds: Map<String, String> = emptyMap())

    /** [lostSounds]: alarms whose own sound was not in the file; they use the built-in one. */
    data class Added(val added: Int, val already: Int, val lostSounds: Int)

    fun write(out: OutputStream) {
        val alarms = wake.alarms.value
        val used = alarms.flatMap { listOf(it.extras.sound, it.extras.after) }.filterNotNull().distinct().filter { sounds.file(it) != null }
        val saved = Saved(
            1, alarms.map { json.encodeToJsonElement(WakeAlarmDto.serializer(), it.plain().copy(on = it.on).toDto()).jsonObject },
            used.associateWith { sounds.name(it).orEmpty() },
        )
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(LIST))
            zip.write(json.encodeToString(Saved.serializer(), saved).toByteArray())
            zip.closeEntry()
            used.forEach { id ->
                zip.putNextEntry(ZipEntry(SOUNDS + id))
                sounds.file(id)?.inputStream()?.use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Adds what is in a file of [write], or in the old alarm app's own export. Null when it is neither. */
    fun read(input: InputStream): Added? {
        val copy = File.createTempFile("alarms", null, tempDir)
        try {
            copy.outputStream().use { if (input.copyLimited(it, MAX_FILE) == null) return null }
            val zip = copy.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
            return runCatching { if (zip) readZip(copy) else readOld(copy) }.getOrNull()
        } finally {
            copy.delete()
        }
    }

    private fun readZip(file: File): Added? = ZipFile(file).use { zip ->
        val list = zip.getEntry(LIST)?.takeIf { it.size <= MAX_LIST } ?: return null
        val saved = json.decodeFromString(Saved.serializer(), zip.getInputStream(list).use { it.reader().readText() })
        // The id of a sound is made again from its content, so a file cannot put one in another's place.
        val ids = saved.sounds.entries.take(MAX_ALARMS).mapNotNull { (id, name) ->
            val entry = zip.getEntry(SOUNDS + id) ?: return@mapNotNull null
            zip.getInputStream(entry).use { sounds.add(it, name) }?.let { id to it }
        }.toMap()
        add(saved.alarms.mapNotNull { runCatching { json.decodeFromJsonElement(WakeAlarmDto.serializer(), it).toAlarm() }.getOrNull() }, ids)
    }

    /** The old app's export holds no sounds, only their names. */
    private fun readOld(file: File): Added? {
        if (file.length() > MAX_LIST) return null
        val root = json.parseToJsonElement(file.readText()) as? JsonObject ?: return null
        val alarms = root["alarms"] as? JsonArray ?: return null
        return add(alarms.mapNotNull { a -> runCatching { old(a.jsonObject) }.getOrNull() }, emptyMap())
    }

    private fun add(all: List<WakeAlarm>, ids: Map<String, String>): Added? {
        if (all.isEmpty()) return null
        var lost = 0
        val alarms = all.take(MAX_ALARMS).map { a ->
            val own = a.extras.sound
            val after = a.extras.after
            val lostNow = own != null && ids[own] == null || after != null && after != WakeExtras.BUILT_IN && ids[after] == null
            if (lostNow) lost++
            a.copy(
                name = a.name.take(MAX_NAME),
                snoozeMinutes = ((a.snoozeMinutes + WakeAlarm.SNOOZE_STEP / 2) / WakeAlarm.SNOOZE_STEP * WakeAlarm.SNOOZE_STEP).coerceIn(WakeAlarm.SnoozeRange),
                extras = a.extras.copy(
                    sound = own?.let(ids::get),
                    after = if (after == null || after == WakeExtras.BUILT_IN) after else ids[after] ?: WakeExtras.BUILT_IN,
                ).sane(),
            )
        }
        val added = wake.add(alarms)
        return Added(added, alarms.size - added, lost)
    }

    private fun old(a: JsonObject): WakeAlarm {
        fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
        fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull
        fun JsonObject.on(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
        fun JsonObject.part(key: String) = this[key] as? JsonObject ?: JsonObject(emptyMap())
        fun own(ref: String?) = ref?.takeIf { it.startsWith("custom:") }
        val everyDay = DayOfWeek.entries.toSet()
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        val pre = a.part("preAlarm")
        val after = a.part("afterStop")
        val task = a.part("wakeUpTask")
        return WakeAlarm(
            0, LocalTime.of(a.number("hour")!!.toInt(), a.number("minute")!!.toInt()), a.text("label").orEmpty(),
            when (a.text("repeat")) {
                "daily" -> everyDay
                "weekdays" -> everyDay - weekend
                "weekends" -> weekend
                // There 0 is Sunday.
                "custom" -> (a["customDays"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.toInt() }
                    .filter { it in 0..6 }.map { DayOfWeek.of(if (it == 0) 7 else it) }.toSet()
                else -> emptySet()
            },
            a.on("enabled"), a.number("snoozeMinutes")?.toInt() ?: WakeAlarm.SNOOZE_DEFAULT,
            extras = WakeExtras(
                sound = own(a.text("soundId")),
                volume = ((a.number("volume") ?: 1.0) * 10).roundToInt() * 10,
                fadeSeconds = a.number("fadeInSeconds")?.toInt() ?: 0,
                vibration = when (a.text("vibration")) { "off" -> WakeVibration.OFF; "strong" -> WakeVibration.STRONG; else -> WakeVibration.NORMAL },
                preMinutes = if (pre.on("enabled")) (((pre.number("minutesBefore") ?: 5.0).toInt() + 4) / 5 * 5).coerceAtLeast(5) else 0,
                after = if (after.on("enabled")) own(after.text("soundId")) ?: WakeExtras.BUILT_IN else null,
                task = when (task.text("type")) { "math" -> WakeTaskKind.MATHS; "code" -> WakeTaskKind.CODE; "sequence" -> WakeTaskKind.ORDER; else -> WakeTaskKind.NONE },
                level = when (task.text("difficulty")) { "medium" -> WakeLevel.MEDIUM; "hard" -> WakeLevel.HARD; else -> WakeLevel.EASY },
                rounds = task.number("rounds")?.toInt() ?: 1,
            ),
        )
    }

    private fun InputStream.copyLimited(out: OutputStream, max: Long): Long? {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) return total
            total += n
            if (total > max) return null
            out.write(buffer, 0, n)
        }
    }

    companion object {
        private const val LIST = "alarms.json"
        private const val SOUNDS = "sounds/"
        private const val MAX_ALARMS = 200
        private const val MAX_LIST = 5L * 1024 * 1024
        private const val MAX_FILE = 300L * 1024 * 1024
        internal const val MAX_NAME = 40
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

/** Only what the user chose, without where it stands now: two alarms that are equal like this are the same alarm. */
internal fun WakeAlarm.plain() = copy(id = 0, on = true, doneUntil = java.time.Instant.EPOCH, snoozedUntil = null, ringing = null, snoozes = 0)
