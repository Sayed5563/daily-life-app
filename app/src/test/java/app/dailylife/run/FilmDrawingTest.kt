package app.dailylife.run

import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.core.train.Move
import app.dailylife.today.TodayTestApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TodayTestApp::class)
class FilmDrawingTest {
    private val context get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()

    @Test
    fun `every man has all his pictures, and they are all the same size`() {
        for (film in Move.entries.mapNotNull(::film).distinctBy { it.name }) {
            val pictures = film.load(context)
            assertEquals(film.name, FRAMES, pictures.size)
            assertEquals(film.name, 1, pictures.map { it.width to it.height }.toSet().size)
        }
    }

    @Test
    fun `no picture lies there that nobody shows`() {
        val names = Move.entries.mapNotNull(::film).map { it.name }.toSet()
        assertEquals(names, context.assets.list("man")!!.map { it.substringBefore('-') }.toSet())
    }

    @Test
    fun `a missing picture gives nothing, so that the figure is drawn instead`() {
        assertTrue(Film("nobody", true, androidx.compose.ui.geometry.Offset.Zero).load(context).isEmpty())
    }
}
