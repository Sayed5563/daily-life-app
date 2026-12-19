package app.dailylife.programme

import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Topic
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentJsonTest {

    private fun text(en: String = "x", ar: String = "س") = """{"en":"$en","ar":"$ar"}"""

    private fun day(n: Int) =
        """{"task":${text("Task $n", "مهمة $n")},"why":${text("Why $n", "لماذا $n")},"tip":${text("Tip $n", "نصيحة $n")}}"""

    private fun programme(
        id: String = "p1",
        version: Int = 1,
        topic: String = "sleep",
        days: Int = 7,
        dayCount: Int = days,
        title: String = text("Title", "عنوان"),
        levels: String = """"easy":{"target":${text()}},"medium":{"target":${text()}},"hard":{"target":${text()}}""",
        extra: String = """"reminder":"22:30",""",
    ): String = """{"id":"$id","version":$version,"topic":"$topic","area":"focus","icon":"sun","days":$days,
        "nightly":true,$extra"title":$title,"why":${text()},"badgeName":${text()},
        "levels":{$levels},"dayList":[${(1..dayCount).joinToString(",") { day(it) }}]}"""

    @Test
    fun parsesValidProgramme() {
        val p = ContentJson.parseProgramme(programme())!!
        assertEquals("p1", p.id)
        assertEquals(Topic.SLEEP, p.topic)
        assertEquals(7, p.days)
        assertTrue(p.nightly)
        assertEquals(LocalTime.of(22, 30), p.reminder)
        assertEquals("Title", p.title.en)
        assertEquals("عنوان", p.title.ar)
        assertEquals(3, p.levels.size)
        assertEquals(7, p.dayList.size)
        assertEquals("Task 3", p.dayList[2].task.en)
    }

    @Test
    fun parsesLevelOverrides() {
        val json = programme().replaceFirst(
            """"tip":${text("Tip 1", "نصيحة 1")}}""",
            """"tip":${text("Tip 1", "نصيحة 1")},"levels":{"hard":{"task":${text("Hard 1", "صعب 1")}}}}""",
        )
        val d = ContentJson.parseProgramme(json)!!.dayList[0]
        assertEquals("Hard 1", d.levels.getValue(Level.HARD).task!!.en)
        assertNull(d.levels.getValue(Level.HARD).why)
    }

    @Test
    fun reminderIsOptional() {
        assertNull(ContentJson.parseProgramme(programme(extra = ""))!!.reminder)
    }

    @Test
    fun rejectsMissingArabic() {
        assertNull(ContentJson.parseProgramme(programme(title = """{"en":"Title"}""")))
        assertNull(ContentJson.parseProgramme(programme(title = text("Title", "  "))))
    }

    @Test
    fun rejectsMissingArabicInADay() {
        val json = programme().replace(text("Tip 4", "نصيحة 4"), """{"en":"Tip 4","ar":""}""")
        assertNull(ContentJson.parseProgramme(json))
    }

    @Test
    fun rejectsWrongDayCount() {
        assertNull(ContentJson.parseProgramme(programme(days = 7, dayCount = 6)))
        assertNull(ContentJson.parseProgramme(programme(days = 14, dayCount = 7)))
    }

    @Test
    fun rejectsEmptyDayList() {
        assertNull(ContentJson.parseProgramme(programme(days = 7, dayCount = 0)))
    }

    @Test
    fun rejectsBadDays() {
        assertNull(ContentJson.parseProgramme(programme(days = 10)))
        assertNull(ContentJson.parseProgramme(programme(days = 0, dayCount = 0)))
        assertNull(ContentJson.parseProgramme(programme(days = -7, dayCount = 0)))
    }

    @Test
    fun acceptsAllThreeLengths() {
        listOf(7, 14, 30).forEach { assertNotNull(ContentJson.parseProgramme(programme(days = it))) }
    }

    @Test
    fun rejectsMissingLevel() {
        val levels = """"easy":{"target":${text()}},"hard":{"target":${text()}}"""
        assertNull(ContentJson.parseProgramme(programme(levels = levels)))
    }

    @Test
    fun rejectsBlankId() {
        assertNull(ContentJson.parseProgramme(programme(id = " ")))
    }

    @Test
    fun rejectsBadReminder() {
        assertNull(ContentJson.parseProgramme(programme(extra = """"reminder":"25:99",""")))
    }

    @Test
    fun badJsonIsNull() {
        assertNull(ContentJson.parseProgramme("not json"))
        assertNull(ContentJson.parseProgramme("[]"))
        assertNull(ContentJson.parseIndex("{"))
    }

    @Test
    fun unknownTopicKept() {
        val p = ContentJson.parseProgramme(programme(topic = "cooking"))!!
        assertNull(p.topic)
        assertEquals("p1", p.id)
    }

    @Test
    fun parsesIndex() {
        val index = ContentJson.parseIndex(
            """{"schema":1,"programmes":[{"id":"a","version":2,"file":"programmes/a.json"}]}""",
        )!!
        assertEquals(listOf(IndexEntry("a", 2, "programmes/a.json")), index)
    }

    @Test
    fun unknownSchemaIndexIsNull() {
        assertNull(ContentJson.parseIndex("""{"schema":2,"programmes":[]}"""))
        assertNull(ContentJson.parseIndex("""{"programmes":[]}"""))
    }

    @Test
    fun indexWithBadEntryIsNull() {
        assertNull(ContentJson.parseIndex("""{"schema":1,"programmes":[{"id":"a","version":2}]}"""))
    }

    @Test
    fun mergeNewestVersionWins() {
        val old = ContentJson.parseProgramme(programme(id = "a", version = 1, title = text("Old", "قديم")))!!
        val new = ContentJson.parseProgramme(programme(id = "a", version = 2, title = text("New", "جديد")))!!
        val other = ContentJson.parseProgramme(programme(id = "b", version = 1))!!
        val merged = ContentJson.merge(listOf(old, other), listOf(new))
        assertEquals(2, merged.size)
        assertEquals("New", merged.first { it.id == "a" }.title.en)
        assertEquals("New", ContentJson.merge(listOf(new), listOf(old)).first().title.en)
    }

    @Test
    fun mergeKeepsFirstOnEqualVersionAndOrdersByTopicThenTitle() {
        fun p(id: String, topic: String, title: String) =
            ContentJson.parseProgramme(programme(id = id, topic = topic, title = text(title, "ع")))!!
        val merged = ContentJson.merge(
            listOf(p("z", "body", "Zeta"), p("a", "body", "Alpha"), p("s", "sleep", "Beta"), p("u", "cooking", "Aaa")),
        )
        assertEquals(listOf("s", "a", "z", "u"), merged.map { it.id })
    }

    @Test
    fun encodeRoundTrips() {
        val json = programme().replaceFirst(
            """"tip":${text("Tip 1", "نصيحة 1")}}""",
            """"tip":${text("Tip 1", "نصيحة 1")},"levels":{"hard":{"task":${text("Hard 1", "صعب 1")}}}}""",
        )
        val p = ContentJson.parseProgramme(json)!!
        assertEquals(p, ContentJson.parseProgramme(ContentJson.encodeProgramme(p)))
        val bare = ContentJson.parseProgramme(programme(extra = "", topic = "cooking"))!!
        assertEquals(bare, ContentJson.parseProgramme(ContentJson.encodeProgramme(bare)))
    }
}
