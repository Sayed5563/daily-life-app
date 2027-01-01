package app.talktofit.exerciseplayer

import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.core.train.Move
import app.dailylife.run.body
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The 3D bodies: every file is there and fits, every mistake can be played, and nothing lies there unused. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BodyFilesTest {
    private val assets = ApplicationProvider.getApplicationContext<DailyLifeApp>().assets
    private val library = ExerciseLibrary(assets, "body")
    private val bodies = Move.entries.mapNotNull(::body).distinctBy { it.id }

    @Test fun everyBodyMovesInEveryForm() {
        assertTrue(bodies.isNotEmpty())
        for (b in bodies) {
            val files = library.files(b.id, ExerciseSex.MALE)
            val skin = Skin(files.clip, files.rig)
            assertEquals(b.id, b.frames, skin.frames)
            assertEquals("${b.id}: a strength for each muscle group", skin.header.counts.size - 1, b.muscles.size)
            val playback = Playback()
            playback.show(skin)
            for (slip in listOf(null) + b.exercise("").mistakes) {
                playback.compare(slip, true)
                repeat(60) { playback.tick(1 / 30f) }
                skin.pose(playback.frame, playback.weights)
                skin.bend()
                if (slip != null) assertTrue("${b.id} ${slip.id}: a place to look at", playback.guide() != null)
            }
        }
    }

    @Test fun nothingLiesThereThatNobodyShows() {
        assertEquals(bodies.map { "${it.id}-male.bin" }.toSet(), assets.list("body/clips")!!.toSet())
        val files = bodies.map { library.files(it.id, ExerciseSex.MALE) }
        assertEquals(files.map { it.clip.header.rig }.toSet(), assets.list("body/rigs")!!.map { it.substringBeforeLast('.') }.toSet())
        assertEquals(files.flatMap { it.equipment.keys }.toSet(), assets.list("body/equipment")!!.map { it.substringBefore('.') }.toSet())
        assertEquals(listOf("male.jpg"), assets.list("body/skins")!!.toList())
    }
}
