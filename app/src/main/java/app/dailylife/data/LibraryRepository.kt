package app.dailylife.data

import app.dailylife.core.grow.Skill
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Book(val id: String, val title: String, val totalPages: Int?, val currentPage: Int)

class LibraryRepository(db: AppDatabase) {
    private val dao = db.libraryDao()

    val currentBook: Flow<Book?> = dao.currentBook().map { e -> e?.let { Book(it.id, it.title, it.totalPages, it.currentPage) } }

    /** Saves the book; the first book ever saved becomes current, later ones keep their existing flag. */
    suspend fun saveBook(b: Book) =
        dao.upsertBook(BookEntity(b.id, b.title, b.totalPages, b.currentPage, isCurrent = false))

    /** Makes exactly this book current (unknown ids are ignored). */
    suspend fun setCurrent(id: String) = dao.makeCurrent(id)

    val skills: Flow<List<Skill>> = dao.skills().map { rows -> rows.map { Skill(it.id, it.name, stepsFromJson(it.stepsJson)) } }

    suspend fun saveSkill(s: Skill) = dao.insertSkill(SkillEntity(s.id, s.name, stepsToJson(s.steps)))

    suspend fun deleteSkill(id: String) = dao.deleteSkill(id)

    /** The skill's place in the list, kept before a delete so [restoreSkill] can put it back exactly. */
    suspend fun slotOf(id: String): Long? = dao.slotOf(id)

    suspend fun restoreSkill(s: Skill, slot: Long?) = dao.restoreSkill(SkillEntity(s.id, s.name, stepsToJson(s.steps)), slot)
}
