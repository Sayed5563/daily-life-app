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
        for (film in Move.entries.mapNotNull(::film).filter { it.part == 1f }) {
            val pictures = film.load(context)
            assertEquals(film.name, film.count, pictures.size)
            assertEquals("no more than are used: ${film.name}", film.count, context.assets.list("man")!!.count { it.startsWith("${film.name}-") })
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
        assertTrue(Film("nobody", Pace.DOWN, 3).load(context).isEmpty())
    }

    @Test
    fun `he goes all the way, comes back, and is slower with gravity`() {
        val down = Times(Pace.DOWN, slow = false)
        assertEquals(0f, down.part(0f), 0f)
        assertEquals(1f, down.part(down.end), 0f)
        assertEquals(0f, down.part(down.all), 0f)
        assertTrue(down.down(0f) && !down.down(down.all))
        val up = Times(Pace.UP, slow = false)
        assertTrue(!up.down(0f) && up.down(up.all))
        assertTrue("up is the quick way", up.end < down.end)
        assertTrue(Times(Pace.DOWN, slow = true).all > down.all)
        // Round and round, without a jump.
        assertEquals(1f, Times(Pace.ROUND, false).let { it.part(it.all) }, 0f)
    }

    @Test
    fun `half squats go half way, and one picture is enough when nothing may move`() {
        assertEquals(13, film(Move.WARM_SQUAT)!!.load(context).size)
        assertEquals(1, film(Move.SQUAT)!!.load(context, still = true).size)
    }
}
