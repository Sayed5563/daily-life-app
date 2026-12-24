package app.dailylife.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TemplateBlockEntity::class, OverrideBlockEntity::class, OverrideDayEntity::class, DoneBlockEntity::class,
        PrayerMarkEntity::class, LimitRecordEntity::class, ReadingEntity::class,
        ChallengeEntity::class, PracticeEntity::class, LockOffEntity::class,
        BookEntity::class, SkillEntity::class,
        ProgrammeRunEntity::class, ProgrammeDayEntity::class,
        LearnLessonEntity::class, LearnReviewEntity::class, LearnDayEntity::class, LearnPathDoneEntity::class,
        MealPlanEntity::class, MealDayEntity::class,
        RunEntity::class, RunStateEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun logDao(): LogDao
    abstract fun libraryDao(): LibraryDao
    abstract fun programmeDao(): ProgrammeDao
    abstract fun learnDao(): LearnDao
    abstract fun mealDao(): MealDao
    abstract fun runDao(): RunDao
}
