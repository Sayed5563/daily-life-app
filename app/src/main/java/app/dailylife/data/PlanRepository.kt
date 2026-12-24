package app.dailylife.data

import androidx.room.withTransaction
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Templates
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class PlanRepository(private val db: AppDatabase) {
    private val dao = db.planDao()

    fun templateBlocks(): Flow<Map<DayTemplate, List<Block>>> = dao.templateBlocks().map { rows ->
        val byTemplate = rows.groupBy { it.template }
        DayTemplate.entries.associateWith { t -> byTemplate[t.name].orEmpty().map { blockFromJson(it.blockJson) } }
    }

    fun overrides(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, List<Block>>> =
        combine(dao.overrideDays(from.toString(), to.toString()), dao.overrides(from.toString(), to.toString())) { days, rows ->
            val byDate = rows.groupBy { it.date }
            days.associate { d -> LocalDate.parse(d) to byDate[d].orEmpty().map { blockFromJson(it.blockJson) } }
        }

    suspend fun saveTemplate(t: DayTemplate, blocks: List<Block>) {
        dao.replaceTemplate(t.name, blocks.mapIndexed { i, b -> TemplateBlockEntity(t.name, i, b.toJson()) })
    }

    suspend fun saveOverride(date: LocalDate, blocks: List<Block>) {
        dao.replaceOverride(date.toString(), blocks.mapIndexed { i, b -> OverrideBlockEntity(date.toString(), i, b.toJson()) })
    }

    fun doneBlockIds(date: LocalDate): Flow<Set<String>> = dao.doneBlockIds(date.toString()).map { it.toSet() }

    suspend fun setBlockDone(date: LocalDate, blockId: String, done: Boolean) {
        if (done) dao.insertDone(DoneBlockEntity(date.toString(), blockId))
        else dao.deleteDone(date.toString(), blockId)
    }

    /** Inserts the built-in blocks for all four templates, once: does nothing if any template rows exist. */
    suspend fun seedIfEmpty() {
        db.withTransaction {
            if (dao.templateBlockCount() == 0) {
                DayTemplate.entries.forEach { saveTemplate(it, Templates.blocks(it)) }
            }
        }
    }

    /** True while no template was ever changed by the user. */
    suspend fun isBuiltIn(): Boolean = templateBlocks().first().all { (t, blocks) -> blocks == Templates.blocks(t) }
}
