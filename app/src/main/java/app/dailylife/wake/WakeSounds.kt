package app.dailylife.wake

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.dailylife.adhan.AdhanFile
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * The user's own alarm sounds. The app keeps a copy of each in storage it can read before the first unlock, named after
 * its content, so the same sound is never kept twice.
 */
class WakeSounds(context: Context, private val isAudio: (File) -> Boolean = AdhanFile::hasSound) {
    private val context = context.applicationContext
    private val safe = this.context.createDeviceProtectedStorageContext()
    private val dir = File(safe.filesDir, "wake_sounds").apply { mkdirs() }
    private val names = safe.getSharedPreferences("wake_sounds", Context.MODE_PRIVATE)

    /** The file of [id], or null when it is the built-in sound or has gone: then the built-in one plays. */
    fun file(id: String?): File? = id?.takeIf(ID::matches)?.let { File(dir, it) }?.takeIf { it.isFile && it.length() > 0 }

    fun name(id: String): String? = names.getString(id, null)

    fun all(): Map<String, String> = names.all.entries.filter { file(it.key) != null }.associate { it.key to it.value.toString() }

    /** Keeps a copy of [uri] and returns its id; null when it is not a sound or is too big. */
    fun add(uri: Uri): String? = context.contentResolver.openInputStream(uri)?.use { add(it, nameOf(uri)) }

    fun add(input: InputStream, name: String): String? {
        val copy = File.createTempFile("new", ".part", dir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            copy.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) return null
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
                out.fd.sync()
            }
            if (!isAudio(copy)) return null
            val id = digest.digest().take(8).joinToString("") { "%02x".format(it) }
            val file = File(dir, id)
            if (!copy.renameTo(file)) return null
            // Its age counts from now, also when it was here before: see [prune].
            file.setLastModified(System.currentTimeMillis())
            names.edit().putString(id, name.take(80).ifBlank { "Sound" }).commit()
            return id
        } finally {
            copy.delete()
        }
    }

    /** Drops sounds no alarm uses. Not on the first day: the alarm may not be saved yet, or be brought back with Undo. */
    fun prune(used: Set<String>) {
        val old = System.currentTimeMillis() - 24 * 60 * 60_000L
        dir.listFiles().orEmpty().filter { it.name !in used && it.lastModified() < old }.forEach { file ->
            if (file.delete()) names.edit().remove(file.name).commit()
        }
    }

    private fun nameOf(uri: Uri): String {
        val shown = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return (shown ?: uri.lastPathSegment.orEmpty()).substringBeforeLast('.')
    }

    companion object {
        const val MAX_BYTES = 20L * 1024 * 1024
        val ID = Regex("[0-9a-f]{16}")
    }
}
