package app.dailylife.adhan

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The adhan recording the user picked: the app keeps its own copy, so moving or deleting the original changes nothing. */
class AdhanFile(private val context: Context, private val isAudio: (File) -> Boolean = ::hasSound) {
    val file = File(context.filesDir, "adhan")

    /** Copies [uri] in and returns its name; null, keeping the recording there was, when it is not a sound or is too big. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        val copy = File(context.filesDir, "adhan.new")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            input.use { from ->
                copy.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return@withContext null
                        to.write(buffer, 0, n)
                    }
                }
            }
            if (!isAudio(copy)) return@withContext null
            if (!copy.renameTo(file)) throw IOException("Could not keep the recording")
            nameOf(uri)
        } finally {
            copy.delete()
        }
    }

    private fun nameOf(uri: Uri): String {
        val shown = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return (shown ?: uri.lastPathSegment.orEmpty()).substringBeforeLast('.').ifBlank { "Adhan" }
    }

    companion object {
        const val MAX_BYTES = 40L * 1024 * 1024

        internal fun hasSound(file: File): Boolean {
            val r = MediaMetadataRetriever()
            return try {
                r.setDataSource(file.path)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            } catch (_: RuntimeException) {
                false
            } finally {
                r.release()
            }
        }
    }
}
