package app.dailylife.learn

import app.dailylife.core.learn.Lesson
import app.dailylife.core.learn.LearnCard
import app.dailylife.core.learn.LearnPath
import app.dailylife.core.learn.LearnTopic
import app.dailylife.core.learn.NumberRow
import app.dailylife.core.learn.Question
import app.dailylife.core.programme.Text
import app.dailylife.programme.CONTENT_SCHEMA
import app.dailylife.programme.IndexEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Parses and validates Learn library content. Anything invalid gives null; nothing here throws. */
object LearnJson {
    const val LESSONS_PER_PATH = 10
    const val QUESTIONS_PER_LESSON = 3
    private val idPattern = Regex("[a-z0-9][a-z0-9-]{0,63}")

    /** An empty `paths` array is valid: the bundled index starts empty. */
    fun parseIndex(json: String): List<IndexEntry>? = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
        if (root.int("schema") != CONTENT_SCHEMA) return null
        val list = root["paths"] as? JsonArray ?: return null
        list.map { el ->
            val o = el as? JsonObject ?: return null
            IndexEntry(
                id = o.string("id")?.takeIf { it.isNotBlank() } ?: return null,
                version = o.int("version") ?: return null,
                file = o.string("file")?.takeIf { it.isNotBlank() } ?: return null,
            )
        }
    }.getOrNull()

    fun parsePath(json: String): LearnPath? = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
        val lessonArray = root["lessons"] as? JsonArray ?: return null
        if (lessonArray.size != LESSONS_PER_PATH) return null
        val lessons = lessonArray.map { parseLesson(it) ?: return null }
        if (lessons.map { it.id }.toSet().size != lessons.size) return null
        val questionIds = lessons.flatMap { l -> l.quiz.map { it.id } }
        if (questionIds.toSet().size != questionIds.size) return null
        LearnPath(
            id = root.id("id") ?: return null,
            version = root.int("version") ?: return null,
            topic = LearnTopic.values().firstOrNull { it.name.lowercase() == root.string("topic") },
            area = root.string("area")?.takeIf { it.isNotBlank() },
            icon = root.string("icon")?.takeIf { it.isNotBlank() },
            title = text(root["title"]) ?: return null,
            description = text(root["description"]) ?: return null,
            lessons = lessons,
        )
    }.getOrNull()

    /** Newest version per id wins (the earlier source wins a tie); order follows first appearance. */
    fun merge(vararg sources: List<LearnPath>): List<LearnPath> {
        val best = LinkedHashMap<String, LearnPath>()
        sources.forEach { list ->
            list.forEach { p ->
                val current = best[p.id]
                if (current == null || p.version > current.version) best[p.id] = p
            }
        }
        return best.values.toList()
    }

    private fun parseLesson(el: JsonElement): Lesson? {
        val o = el as? JsonObject ?: return null
        val cards = o["cards"] as? JsonArray ?: return null
        if (cards.size !in 2..6) return null
        val quiz = o["quiz"] as? JsonArray ?: return null
        if (quiz.size != QUESTIONS_PER_LESSON) return null
        return Lesson(
            id = o.id("id") ?: return null,
            minutes = o.int("minutes")?.takeIf { it in 1..10 } ?: return null,
            title = text(o["title"]) ?: return null,
            summary = text(o["summary"]) ?: return null,
            cards = cards.map { parseCard(it) ?: return null },
            quiz = quiz.map { parseQuestion(it) ?: return null },
        )
    }

    private fun parseCard(el: JsonElement): LearnCard? {
        val o = el as? JsonObject ?: return null
        val paragraphs = o["paragraphs"] as? JsonArray ?: return null
        if (paragraphs.isEmpty()) return null
        val numbers = when (val n = o["numbers"]) {
            null, JsonNull -> emptyList()
            is JsonArray -> n.map { row ->
                val r = row as? JsonObject ?: return null
                NumberRow(text(r["label"]) ?: return null, text(r["value"]) ?: return null)
            }
            else -> return null
        }
        val title = if (o["title"].isAbsent()) null else text(o["title"]) ?: return null
        val tip = if (o["tip"].isAbsent()) null else text(o["tip"]) ?: return null
        return LearnCard(
            title = title,
            paragraphs = paragraphs.map { text(it) ?: return null },
            numbers = numbers,
            tip = tip,
        )
    }

    private fun parseQuestion(el: JsonElement): Question? {
        val o = el as? JsonObject ?: return null
        val options = o["options"] as? JsonArray ?: return null
        if (options.size !in 2..4) return null
        val correct = o.int("correct")?.takeIf { it in options.indices } ?: return null
        return Question(
            id = o.id("id") ?: return null,
            question = text(o["question"]) ?: return null,
            options = options.map { text(it) ?: return null },
            correct = correct,
            why = text(o["why"]) ?: return null,
        )
    }

    private fun JsonElement?.isAbsent() = this == null || this == JsonNull

    private fun text(el: JsonElement?): Text? {
        val o = el as? JsonObject ?: return null
        val en = o.string("en")?.takeIf { it.isNotBlank() } ?: return null
        val ar = o.string("ar")?.takeIf { it.isNotBlank() } ?: return null
        return Text(en, ar)
    }

    private fun JsonObject.id(key: String): String? = string(key)?.takeIf { idPattern.matches(it) }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
}
