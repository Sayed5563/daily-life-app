package app.dailylife.learn

import app.dailylife.core.learn.LearnTopic
import app.dailylife.programme.IndexEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LearnJsonTest {
    private val sample: JsonObject = Json.parseToJsonElement(
        javaClass.classLoader!!.getResource("learn/sample-path.json")!!.readText(),
    ) as JsonObject

    private fun JsonObject.with(key: String, value: JsonElement) = JsonObject(this + (key to value))
    private fun JsonObject.lessons() = (this["lessons"] as JsonArray).map { it as JsonObject }
    private fun JsonObject.withLessons(l: List<JsonObject>) = with("lessons", JsonArray(l))
    private fun JsonObject.withLesson0(f: (JsonObject) -> JsonObject): JsonObject {
        val l = lessons()
        return withLessons(listOf(f(l[0])) + l.drop(1))
    }
    private fun parse(o: JsonObject) = LearnJson.parsePath(o.toString())

    @Test fun parsesSample() {
        val p = LearnJson.parsePath(sample.toString())!!
        assertEquals(10, p.lessons.size)
        assertEquals(true, p.lessons.all { it.quiz.size == 3 })
        assertEquals("cyan", p.area)
        assertEquals("coin", p.icon)
        assertEquals(LearnTopic.MONEY, p.topic)
        assertEquals("Sample path", p.title.en)
        assertEquals(null, p.lessons[0].cards[1].title)
        assertEquals(1, p.lessons[0].cards[0].numbers.size)
        assertEquals("A tip.", p.lessons[0].cards[0].tip?.en)
    }

    @Test fun unknownTopicIsNullButValid() {
        val p = parse(sample.with("topic", JsonPrimitive("astronomy")))
        assertNotNull(p)
        assertNull(p!!.topic)
    }

    @Test fun rejectsMissingArabic() {
        val bad = sample.with("title", JsonObject(mapOf("en" to JsonPrimitive("Only English"))))
        assertNull(parse(bad))
    }

    @Test fun rejectsBlankText() {
        val bad = sample.with("description", JsonObject(mapOf("en" to JsonPrimitive(" "), "ar" to JsonPrimitive("x"))))
        assertNull(parse(bad))
    }

    @Test fun rejectsNineLessons() = assertNull(parse(sample.withLessons(sample.lessons().drop(1))))

    @Test fun rejectsOneCard() {
        val bad = sample.withLesson0 { it.with("cards", JsonArray((it["cards"] as JsonArray).take(1))) }
        assertNull(parse(bad))
    }

    @Test fun rejectsSevenCards() {
        val cards = (it0Cards())
        val bad = sample.withLesson0 { it.with("cards", JsonArray(List(7) { cards[0] })) }
        assertNull(parse(bad))
    }

    private fun it0Cards() = sample.lessons()[0]["cards"] as JsonArray

    @Test fun rejectsCardWithoutParagraphs() {
        val card = (it0Cards()[1] as JsonObject).with("paragraphs", JsonArray(emptyList()))
        val bad = sample.withLesson0 { it.with("cards", JsonArray(listOf(it0Cards()[0], card))) }
        assertNull(parse(bad))
    }

    @Test fun rejectsTwoQuestions() {
        val bad = sample.withLesson0 { it.with("quiz", JsonArray((it["quiz"] as JsonArray).take(2))) }
        assertNull(parse(bad))
    }

    @Test fun rejectsCorrectOutOfRange() {
        val q = ((sample.lessons()[0]["quiz"] as JsonArray)[0] as JsonObject).with("correct", JsonPrimitive(3))
        val quiz = listOf(q) + (sample.lessons()[0]["quiz"] as JsonArray).drop(1)
        assertNull(parse(sample.withLesson0 { it.with("quiz", JsonArray(quiz)) }))
    }

    @Test fun rejectsOneOption() {
        val q = ((sample.lessons()[0]["quiz"] as JsonArray)[0] as JsonObject)
            .with("options", JsonArray(listOf((((sample.lessons()[0]["quiz"] as JsonArray)[0] as JsonObject)["options"] as JsonArray)[0])))
        val quiz = listOf(q) + (sample.lessons()[0]["quiz"] as JsonArray).drop(1)
        assertNull(parse(sample.withLesson0 { it.with("quiz", JsonArray(quiz)) }))
    }

    @Test fun rejectsMinutesOutOfRange() {
        assertNull(parse(sample.withLesson0 { it.with("minutes", JsonPrimitive(0)) }))
        assertNull(parse(sample.withLesson0 { it.with("minutes", JsonPrimitive(11)) }))
    }

    @Test fun rejectsDuplicateLessonId() {
        val l = sample.lessons()
        val dup = l[1].with("id", l[0]["id"]!!)
        assertNull(parse(sample.withLessons(listOf(l[0], dup) + l.drop(2))))
    }

    @Test fun rejectsDuplicateQuestionId() {
        val l = sample.lessons()
        val q0 = ((l[0]["quiz"] as JsonArray)[0] as JsonObject)["id"]!!
        val quiz1 = (l[1]["quiz"] as JsonArray).toMutableList()
        quiz1[0] = (quiz1[0] as JsonObject).with("id", q0)
        val dup = l[1].with("quiz", JsonArray(quiz1))
        assertNull(parse(sample.withLessons(listOf(l[0], dup) + l.drop(2))))
    }

    @Test fun rejectsBadId() {
        for (id in listOf("Bad Id", "", "-start", "a".repeat(65))) {
            assertNull(id, parse(sample.with("id", JsonPrimitive(id))))
        }
    }

    @Test fun garbageReturnsNull() {
        for (s in listOf("{", "[]", "")) {
            assertNull(LearnJson.parsePath(s))
            assertNull(LearnJson.parseIndex(s))
        }
    }

    @Test fun indexNeedsSchema1() {
        assertEquals(listOf(IndexEntry("a", 2, "paths/a.json")), LearnJson.parseIndex("""{"schema":1,"paths":[{"id":"a","version":2,"file":"paths/a.json"}]}"""))
        assertEquals(emptyList<IndexEntry>(), LearnJson.parseIndex("""{"schema":1,"paths":[]}"""))
        assertNull(LearnJson.parseIndex("""{"schema":2,"paths":[]}"""))
        assertNull(LearnJson.parseIndex("""{"schema":1,"programmes":[]}"""))
    }

    @Test fun mergeHighestVersionWins() {
        val base = LearnJson.parsePath(sample.toString())!!
        val v2 = base.copy(version = 2)
        val other = base.copy(id = "other")
        val merged = LearnJson.merge(listOf(base, other), listOf(v2))
        assertEquals(2, merged.size)
        assertEquals(2, merged.first { it.id == "sample-path" }.version)
        val tie = LearnJson.merge(listOf(base), listOf(base.copy(title = base.title.copy(en = "Later"))))
        assertEquals("Sample path", tie.single().title.en)
    }
}
