package app.dailylife.programme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps programme photos in the app's private files and nowhere else: never uploaded.
 * Each photo is a JPEG whose long edge is at most [MAX_EDGE] px.
 */
class PhotoStore(filesDir: File) {
    private val dir = File(filesDir, "programme-photos")

    /** Downscales the picked image and stores it; returns its file name, or null if it is not a readable image. */
    suspend fun save(input: InputStream): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = input.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching null
            val long = maxOf(decoded.width, decoded.height)
            var bmp = if (long > MAX_EDGE) {
                val k = MAX_EDGE.toFloat() / long
                Bitmap.createScaledBitmap(decoded, maxOf(1, Math.round(decoded.width * k)), maxOf(1, Math.round(decoded.height * k)), true)
            } else decoded
            val degrees = orientation(bytes)
            if (degrees != 0) {
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
            }
            dir.mkdirs()
            val name = "${UUID.randomUUID()}.jpg"
            val target = File(dir, name)
            val temp = File(dir, "$name.tmp")
            temp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            if (!temp.renameTo(target)) { temp.delete(); return@runCatching null }
            name
        }.getOrNull()
    }

    fun file(name: String): File = File(dir, File(name).name)

    fun delete(name: String) {
        file(name).delete()
    }

    private fun orientation(bytes: ByteArray): Int = runCatching {
        when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    companion object {
        const val MAX_EDGE = 1600
        private const val QUALITY = 85
    }
}
