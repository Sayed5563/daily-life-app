package app.dailylife.programme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhotoStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun jpeg(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun size(f: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        return o.outWidth to o.outHeight
    }

    @Test
    fun downscalesLongEdgeTo1600() {
        val store = PhotoStore(tmp.root)
        val name = runBlocking { store.save(ByteArrayInputStream(jpeg(3200, 1000))) }
        assertNotNull(name)
        assertEquals(1600 to 500, size(store.file(name!!)))
    }

    @Test
    fun smallPhotoIsNotEnlarged() {
        val store = PhotoStore(tmp.root)
        val name = runBlocking { store.save(ByteArrayInputStream(jpeg(800, 600))) }!!
        assertEquals(800 to 600, size(store.file(name)))
    }

    @Test
    fun deleteRemovesFile() {
        val store = PhotoStore(tmp.root)
        val name = runBlocking { store.save(ByteArrayInputStream(jpeg(100, 100))) }!!
        assertTrue(store.file(name).exists())
        store.delete(name)
        assertFalse(store.file(name).exists())
    }
}
