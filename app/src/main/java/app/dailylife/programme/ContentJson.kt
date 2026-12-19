package app.dailylife.programme

import app.dailylife.core.programme.DayText
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.LevelDef
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeDay
import app.dailylife.core.programme.Text
import app.dailylife.core.programme.Topic
import java.time.LocalTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

const val CONTENT_SCHEMA = 1

data class IndexEntry(val id: String, val version: Int, val file: String)

/** Parses and validates library content. Anything invalid gives null; nothing here throws. */
object ContentJson {
    private val allowedDays = setOf(7, 14, 30)

    fun parseIndex(json: String): List<IndexEntry>? = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
        if (root.int("schema") != CONTENT_SCHEMA) return null
        val list = root["programmes"] as? JsonArray ?: return null
        list.map { el ->
            val o = el as? JsonObject ?: return null
            IndexEntry(
                id = o.string("id")?.takeIf { it.isNotBlank() } ?: return null,
                version = o.int("version") ?: return null,
                file = o.string("file")?.takeIf { it.isNotBlank() } ?: return null,
            )
        }
    }.getOrNull()

    fun parseProgramme(json: String): Programme? = runCatching {
        val root = Json.parseToJsonElement(json) as? JsonObject ?: return null
        val id = root.string("id")?.takeIf { it.isNotBlank() } ?: return null
        val version = root.int("version") ?: return null
        val days = root.int("days")?.takeIf { it in allowedDays } ?: return null
        val reminder = when (val r = root["reminder"]) {
            null, JsonNull -> null
            else -> parseTime((r as? JsonPrimitive)?.contentOrNull ?: return null) ?: return null
        }
        val levelsObj = root["levels"] as? JsonObject ?: return null
        val levels = Level.values().associateWith { level ->
            val o = levelsObj[level.name.lowercase()] as? JsonObject ?: return null
            LevelDef(text(o["target"]) ?: return null)
        }
        val dayArray = root["dayList"] as? JsonArray ?: return null
        if (dayArray.isEmpty() || dayArray.size != days) return null
        val dayList = dayArray.map { parseDay(it) ?: return null }
        Programme(
            id = id,
            version = version,
            topic = Topic.values().firstOrNull { it.name.lowercase() == root.string("topic") },
            area = root.string("area")?.takeIf { it.isNotBlank() },
            icon = root.string("icon")?.takeIf { it.isNotBlank() },
            days = days,
            nightly = (root["nightly"] as? JsonPrimitive)?.contentOrNull == "true",
            reminder = reminder,
            title = text(root["title"]) ?: return null,
            why = text(root["why"]) ?: return null,
            badgeName = text(root["badgeName"]) ?: return null,
            levels = levels,
            dayList = dayList,
        )
    }.getOrNull()

    /** The inverse of [parseProgramme]: a run stores this as its snapshot. */
    fun encodeProgramme(p: Programme): String = buildJsonObject {
        put("schema", CONTENT_SCHEMA)
        put("id", p.id)
        put("version", p.version)
        p.topic?.let { put("topic", it.name.lowercase()) }
        p.area?.let { put("area", it) }
        p.icon?.let { put("icon", it) }
        put("days", p.days)
        put("nightly", p.nightly)
        p.reminder?.let { put("reminder", it.toString()) }
        put("title", encodeText(p.title))
        put("why", encodeText(p.why))
        put("badgeName", encodeText(p.badgeName))
        put(
            "levels",
            buildJsonObject {
                p.levels.forEach { (level, def) ->
                    put(level.name.lowercase(), buildJsonObject { put("target", encodeText(def.target)) })
                }
            },
        )
        put(
            "dayList",
            buildJsonArray {
                p.dayList.forEach { d ->
                    add(
                        buildJsonObject {
                            put("task", encodeText(d.task))
                            put("why", encodeText(d.why))
                            put("tip", encodeText(d.tip))
                            if (d.levels.isNotEmpty()) {
                                put(
                                    "levels",
                                    buildJsonObject {
                                        d.levels.forEach { (level, t) ->
                                            put(
                                                level.name.lowercase(),
                                                buildJsonObject {
                                                    t.task?.let { put("task", encodeText(it)) }
                                                    t.why?.let { put("why", encodeText(it)) }
                                                    t.tip?.let { put("tip", encodeText(it)) }
                                                },
                                            )
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
            },
        )
    }.toString()

    private fun encodeText(t: Text): JsonObject = buildJsonObject {
        put("en", t.en)
        put("ar", t.ar)
    }

    /** Newest version per id wins (the earlier source wins a tie); order is topic, then English title. */
    fun merge(vararg sources: List<Programme>): List<Programme> {
        val best = LinkedHashMap<String, Programme>()
        sources.forEach { list ->
            list.forEach { p ->
                val current = best[p.id]
                if (current == null || p.version > current.version) best[p.id] = p
            }
        }
        return best.values.sortedWith(
            compareBy<Programme> { it.topic?.ordinal ?: Int.MAX_VALUE }.thenBy { it.title.en.lowercase() },
        )
    }

    private fun parseDay(el: JsonElement): ProgrammeDay? {
        val o = el as? JsonObject ?: return null
        val overrides = when (val lv = o["levels"]) {
            null, JsonNull -> emptyMap()
            is JsonObject -> Level.values().mapNotNull { level ->
                val d = lv[level.name.lowercase()] ?: return@mapNotNull null
                val dobj = d as? JsonObject ?: return null
                val task = optionalText(dobj, "task") ?: return null
                val why = optionalText(dobj, "why") ?: return null
                val tip = optionalText(dobj, "tip") ?: return null
                level to DayText(task.value, why.value, tip.value)
            }.toMap()
            else -> return null
        }
        return ProgrammeDay(
            task = text(o["task"]) ?: return null,
            why = text(o["why"]) ?: return null,
            tip = text(o["tip"]) ?: return null,
            levels = overrides,
        )
    }

    /** Wraps an optional text so "absent" (valid) can be told apart from "invalid" (null). */
    private class Maybe(val value: Text?)

    private fun optionalText(o: JsonObject, key: String): Maybe? {
        val el = o[key]
        if (el == null || el == JsonNull) return Maybe(null)
        return Maybe(text(el) ?: return null)
    }

    private fun text(el: JsonElement?): Text? {
        val o = el as? JsonObject ?: return null
        val en = o.string("en")?.takeIf { it.isNotBlank() } ?: return null
        val ar = o.string("ar")?.takeIf { it.isNotBlank() } ?: return null
        return Text(en, ar)
    }

    private fun parseTime(s: String): LocalTime? =
        if (Regex("\\d{2}:\\d{2}").matches(s)) runCatching { LocalTime.parse(s) }.getOrNull() else null

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
}
