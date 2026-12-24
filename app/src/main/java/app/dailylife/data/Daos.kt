package app.dailylife.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM template_blocks ORDER BY template, position")
    fun templateBlocks(): Flow<List<TemplateBlockEntity>>

    @Query("SELECT COUNT(*) FROM template_blocks")
    suspend fun templateBlockCount(): Int

    @Query("DELETE FROM template_blocks WHERE template = :template")
    suspend fun clearTemplate(template: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateBlocks(rows: List<TemplateBlockEntity>)

    @Transaction
    suspend fun replaceTemplate(template: String, rows: List<TemplateBlockEntity>) {
        clearTemplate(template)
        insertTemplateBlocks(rows)
    }

    @Query("SELECT * FROM override_blocks WHERE date BETWEEN :from AND :to ORDER BY date, position")
    fun overrides(from: String, to: String): Flow<List<OverrideBlockEntity>>

    @Query("DELETE FROM override_blocks WHERE date = :date")
    suspend fun clearOverride(date: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOverrideBlocks(rows: List<OverrideBlockEntity>)

    @Query("SELECT date FROM override_days WHERE date BETWEEN :from AND :to ORDER BY date")
    fun overrideDays(from: String, to: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOverrideDay(row: OverrideDayEntity)

    @Transaction
    suspend fun replaceOverride(date: String, rows: List<OverrideBlockEntity>) {
        clearOverride(date)
        insertOverrideDay(OverrideDayEntity(date))
        insertOverrideBlocks(rows)
    }

    @Query("SELECT blockId FROM done_blocks WHERE date = :date")
    fun doneBlockIds(date: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDone(row: DoneBlockEntity)

    @Query("DELETE FROM done_blocks WHERE date = :date AND blockId = :blockId")
    suspend fun deleteDone(date: String, blockId: String)
}

@Dao
interface LogDao {
    @Query("SELECT * FROM prayer_marks WHERE date BETWEEN :from AND :to ORDER BY date, slot")
    fun prayers(from: String, to: String): Flow<List<PrayerMarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrayer(row: PrayerMarkEntity)

    @Query("DELETE FROM prayer_marks WHERE date = :date AND slot = :slot")
    suspend fun deletePrayer(date: String, slot: String)

    @Query("SELECT * FROM limit_records WHERE date BETWEEN :from AND :to ORDER BY date, id")
    fun limits(from: String, to: String): Flow<List<LimitRecordEntity>>

    @Insert
    suspend fun insertLimit(row: LimitRecordEntity)

    @Query("SELECT * FROM reading_entries WHERE date BETWEEN :from AND :to ORDER BY date, id")
    fun reading(from: String, to: String): Flow<List<ReadingEntity>>

    @Insert
    suspend fun insertReading(row: ReadingEntity)

    @Query("SELECT * FROM challenges WHERE date BETWEEN :from AND :to ORDER BY date")
    fun challenges(from: String, to: String): Flow<List<ChallengeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChallenge(row: ChallengeEntity)

    @Query("SELECT * FROM practice_entries WHERE date BETWEEN :from AND :to ORDER BY date, id")
    fun practice(from: String, to: String): Flow<List<PracticeEntity>>

    @Insert
    suspend fun insertPractice(row: PracticeEntity)

    @Query("SELECT * FROM lock_off_events WHERE atMillis >= :fromMillis AND atMillis < :toMillis ORDER BY atMillis")
    fun lockOff(fromMillis: Long, toMillis: Long): Flow<List<LockOffEntity>>

    @Insert
    suspend fun insertLockOff(row: LockOffEntity)
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM books WHERE isCurrent = 1 LIMIT 1")
    fun currentBook(): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun book(id: String): BookEntity?

    @Query("SELECT COUNT(*) FROM books WHERE isCurrent = 1")
    suspend fun currentCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(row: BookEntity)

    @Query("UPDATE books SET isCurrent = (id = :id)")
    suspend fun markCurrent(id: String)

    @Transaction
    suspend fun makeCurrent(id: String) {
        if (book(id) != null) markCurrent(id)
    }

    @Transaction
    suspend fun upsertBook(row: BookEntity) {
        val existing = book(row.id)
        insertBook(row.copy(isCurrent = existing?.isCurrent ?: (currentCount() == 0)))
    }

    @Query("SELECT * FROM skills ORDER BY rowid")
    fun skills(): Flow<List<SkillEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSkill(row: SkillEntity)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkill(id: String)

    /** Where a skill sits in the list (its row position), so a deleted one can be put back in the same place. */
    @Query("SELECT rowid FROM skills WHERE id = :id")
    suspend fun slotOf(id: String): Long?

    @Query("SELECT COUNT(*) FROM skills WHERE rowid = :slot")
    suspend fun slotTaken(slot: Long): Int

    @Query("SELECT COUNT(*) FROM skills WHERE id = :id")
    suspend fun skillCount(id: String): Int

    @Query("INSERT INTO skills(rowid, id, name, stepsJson) VALUES (:slot, :id, :name, :stepsJson)")
    suspend fun insertSkillAt(slot: Long, id: String, name: String, stepsJson: String)

    /** Puts a deleted skill back at [slot]; if that place was taken meanwhile it goes last. Never overwrites another skill. */
    @Transaction
    suspend fun restoreSkill(row: SkillEntity, slot: Long?) {
        if (skillCount(row.id) > 0) return
        if (slot != null && slotTaken(slot) == 0) insertSkillAt(slot, row.id, row.name, row.stepsJson) else insertSkill(row)
    }
}

@Dao
interface ProgrammeDao {
    @Query("SELECT * FROM programme_runs ORDER BY createdAt DESC, id DESC")
    fun runs(): Flow<List<ProgrammeRunEntity>>

    @Query("SELECT * FROM programme_days ORDER BY runId, day")
    fun days(): Flow<List<ProgrammeDayEntity>>

    @Query("SELECT * FROM programme_runs WHERE state = 'ACTIVE'")
    suspend fun activeRuns(): List<ProgrammeRunEntity>

    @Query("SELECT * FROM programme_runs WHERE id = :id")
    suspend fun run(id: String): ProgrammeRunEntity?

    @Query("SELECT * FROM programme_days WHERE runId = :runId AND day = :day")
    suspend fun day(runId: String, day: Int): ProgrammeDayEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRun(run: ProgrammeRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: ProgrammeDayEntity)

    @Query("UPDATE programme_runs SET state = :state, stoppedDay = :stoppedDay WHERE id = :id")
    suspend fun setState(id: String, state: String, stoppedDay: Int?)

    @Query("UPDATE programme_runs SET finishSeen = 1 WHERE id = :id")
    suspend fun markFinishSeen(id: String)

    @Query("UPDATE programme_runs SET reminderMinutes = :minutes WHERE id = :id")
    suspend fun setReminder(id: String, minutes: Int?)
}

@Dao
interface LearnDao {
    @Query("SELECT * FROM learn_lessons")
    fun lessons(): Flow<List<LearnLessonEntity>>

    @Query("SELECT * FROM learn_reviews ORDER BY dueDate, questionId")
    fun reviews(): Flow<List<LearnReviewEntity>>

    @Query("SELECT date FROM learn_days")
    fun days(): Flow<List<Long>>

    @Query("SELECT * FROM learn_paths_done")
    fun pathsDone(): Flow<List<LearnPathDoneEntity>>

    @Query("SELECT * FROM learn_lessons WHERE pathId = :pathId AND lessonId = :lessonId")
    suspend fun lesson(pathId: String, lessonId: String): LearnLessonEntity?

    @Query("SELECT lessonId FROM learn_lessons WHERE pathId = :pathId")
    suspend fun doneLessonIds(pathId: String): List<String>

    @Upsert
    suspend fun upsertLesson(row: LearnLessonEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReviews(rows: List<LearnReviewEntity>)

    @Upsert
    suspend fun upsertReview(row: LearnReviewEntity)

    @Query("DELETE FROM learn_reviews WHERE questionId = :questionId")
    suspend fun deleteReview(questionId: String)

    @Query("SELECT questionId FROM learn_reviews")
    suspend fun reviewQuestionIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDay(row: LearnDayEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPathDone(row: LearnPathDoneEntity)
}

@Dao
interface MealDao {
    @Query("SELECT * FROM meal_plans ORDER BY addedAt")
    fun plans(): Flow<List<MealPlanEntity>>

    @Query("SELECT * FROM meal_days ORDER BY date")
    fun days(): Flow<List<MealDayEntity>>

    @Insert
    suspend fun insertPlan(row: MealPlanEntity)

    @Upsert
    suspend fun upsertDays(rows: List<MealDayEntity>)
}

@Dao
interface RunDao {
    @Query("SELECT * FROM runs ORDER BY at DESC, id")
    fun runs(): Flow<List<RunEntity>>

    @Query("SELECT * FROM run_state")
    fun state(): Flow<List<RunStateEntity>>

    /** A run that is here already stays as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<RunEntity>)

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun delete(id: String)

    @Upsert
    suspend fun put(row: RunStateEntity)
}
