package app.dailylife.learn

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.programme.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LearnStarterSetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun asset(path: String) =
        context.assets.open("content/$path").bufferedReader().use { it.readText() }

    /** Path id to its lesson id prefix. Each content task adds its own row, in table order. */
    private val expected = listOf(
        "money-basics" to "money",
        "body-and-health" to "body",
        "how-things-work" to "how",
        "study-smarter" to "study",
        "history-and-world" to "history",
        "life-skills" to "life",
    )

    private val index get() = LearnJson.parseIndex(asset("learn/index.json"))!!

    private val paths: List<LearnPath>
        get() = index.map { LearnJson.parsePath(asset(it.file))!! }

    private fun allText(p: LearnPath): List<Text> = buildList {
        add(p.title)
        add(p.description)
        p.lessons.forEach { l ->
            add(l.title)
            add(l.summary)
            l.cards.forEach { c ->
                c.title?.let { add(it) }
                addAll(c.paragraphs)
                c.numbers.forEach { n -> add(n.label); add(n.value) }
                c.tip?.let { add(it) }
            }
            l.quiz.forEach { q ->
                add(q.question)
                addAll(q.options)
                add(q.why)
            }
        }
    }

    @Test
    fun indexListsExpectedPaths() {
        assertEquals(expected.map { it.first }, index.map { it.id })
    }

    @Test
    fun everyBundledPathParses() {
        index.forEach { entry ->
            val p = LearnJson.parsePath(asset(entry.file))
            assertNotNull("${entry.file} is invalid", p)
            assertEquals(entry.id, p!!.id)
            assertEquals(entry.version, p.version)
            assertEquals("learn/paths/${p.id}.json", entry.file)
        }
    }

    @Test
    fun lessonIdsFollowPattern() {
        paths.forEach { p ->
            val prefix = expected.first { it.first == p.id }.second
            assertEquals(
                (1..10).map { "$prefix-%02d".format(it) },
                p.lessons.map { it.id },
            )
        }
    }

    @Test
    fun questionIdsFollowPattern() {
        paths.forEach { p ->
            p.lessons.forEach { l ->
                assertEquals(listOf("${l.id}-q1", "${l.id}-q2", "${l.id}-q3"), l.quiz.map { it.id })
            }
        }
    }

    @Test
    fun minutesThreeToFive() {
        paths.forEach { p -> p.lessons.forEach { assertTrue("${it.id} minutes", it.minutes in 3..5) } }
    }

    @Test
    fun threeToFiveCards() {
        paths.forEach { p -> p.lessons.forEach { assertTrue("${it.id} cards", it.cards.size in 3..5) } }
    }

    @Test
    fun noReligiousWords() {
        val en = Regex(
            "\\b(god|allah|prayer|pray|quran|bible|church|mosque|islam|christian|religion|faith|ramadan|halal|haram)\\b",
            RegexOption.IGNORE_CASE,
        )
        val ar = listOf("الله", "صلاة", "القرآن", "مسجد", "الإسلام", "دين", "رمضان", "حلال", "حرام")
        paths.forEach { p ->
            allText(p).forEach { t ->
                assertFalse("EN religious word in: ${t.en}", en.containsMatchIn(t.en))
                ar.forEach { w -> assertFalse("AR word $w in: ${t.ar}", t.ar.contains(w)) }
            }
        }
    }
}
