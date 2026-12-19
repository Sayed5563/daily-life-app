package app.dailylife.programme

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.dailylife.core.programme.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StarterSetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun asset(path: String) =
        context.assets.open("content/$path").bufferedReader().use { it.readText() }

    private val index get() = ContentJson.parseIndex(asset("index.json"))!!

    private val programmes: List<Programme>
        get() = index.map { ContentJson.parseProgramme(asset(it.file))!! }

    @Test
    fun indexListsEightProgrammes() {
        assertEquals(8, index.size)
        assertEquals(8, index.map { it.id }.toSet().size)
    }

    @Test
    fun everyBundledProgrammeValidates() {
        index.forEach { entry ->
            val p = ContentJson.parseProgramme(asset(entry.file))
            assertNotNull("${entry.file} is invalid", p)
            assertEquals(entry.id, p!!.id)
            assertEquals(entry.version, p.version)
            assertEquals("programmes/${p.id}.json", entry.file)
            assertTrue(p.topic != null)
            assertTrue(p.reminder != null)
        }
    }

    @Test
    fun idsMatchTheSpec() {
        assertEquals(
            setOf(
                "wake-early", "no-shorts-in-bed", "gaming-in-slot", "read-daily",
                "get-fit", "water-and-sleep", "type-faster", "call-family",
            ),
            index.map { it.id }.toSet(),
        )
        val nightly = programmes.filter { it.nightly }.map { it.id }.toSet()
        assertEquals(setOf("no-shorts-in-bed", "water-and-sleep"), nightly)
    }

    @Test
    fun noReligiousWords() {
        val banned = listOf("dua", "qur", "ayah", "salah", "mosque", "دعاء", "قرآن", "آية")
        programmes.forEach { p ->
            allText(p).forEach { t ->
                banned.forEach { w ->
                    assertTrue("'$w' in ${p.id}: $t", !t.contains(w, ignoreCase = true))
                }
            }
        }
    }

    @Test
    fun everyDayIsDifferent() {
        programmes.forEach { p ->
            assertEquals(p.id, p.days, p.dayList.map { it.task.en }.toSet().size)
            assertEquals(p.id, p.days, p.dayList.map { it.task.ar }.toSet().size)
        }
    }

    @Test
    fun arabicIsArabic() {
        val arabic = Regex("[\\u0600-\\u06FF]")
        programmes.forEach { p ->
            p.dayList.forEach { d ->
                listOf(d.task, d.why, d.tip).forEach {
                    assertTrue("${p.id}: ${it.ar}", arabic.containsMatchIn(it.ar))
                }
            }
        }
    }

    private fun allText(p: Programme): List<String> {
        val out = mutableListOf<String>()
        listOf(p.title, p.why, p.badgeName).forEach { out += listOf(it.en, it.ar) }
        p.levels.values.forEach { out += listOf(it.target.en, it.target.ar) }
        p.dayList.forEach { d ->
            listOf(d.task, d.why, d.tip).forEach { out += listOf(it.en, it.ar) }
            d.levels.values.forEach { dt ->
                listOf(dt.task, dt.why, dt.tip).forEach { t -> t?.let { out += listOf(it.en, it.ar) } }
            }
        }
        return out
    }
}
