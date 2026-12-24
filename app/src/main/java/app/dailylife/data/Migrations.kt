package app.dailylife.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v1 to v2: programme runs and their days. Only adds tables, so no existing data is touched. */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `programme_runs` (`id` TEXT NOT NULL, `programmeId` TEXT NOT NULL, " +
                "`level` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `reminderMinutes` INTEGER, " +
                "`state` TEXT NOT NULL, `stoppedDay` INTEGER, `finishSeen` INTEGER NOT NULL, " +
                "`snapshotJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `programme_days` (`runId` TEXT NOT NULL, `day` INTEGER NOT NULL, " +
                "`date` INTEGER NOT NULL, `done` INTEGER NOT NULL, `note` TEXT, `photo` TEXT, " +
                "PRIMARY KEY(`runId`, `day`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_programme_days_runId` ON `programme_days` (`runId`)")
    }
}

/** v2 to v3: Learn progress, reviews, streak days and path badges. Only adds tables. */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `learn_lessons` (`pathId` TEXT NOT NULL, `lessonId` TEXT NOT NULL, " +
                "`firstDoneDate` INTEGER NOT NULL, `bestScore` INTEGER NOT NULL, `lastDoneDate` INTEGER NOT NULL, " +
                "PRIMARY KEY(`pathId`, `lessonId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `learn_reviews` (`questionId` TEXT NOT NULL, `pathId` TEXT NOT NULL, " +
                "`lessonId` TEXT NOT NULL, `dueDate` INTEGER NOT NULL, `step` INTEGER NOT NULL, PRIMARY KEY(`questionId`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS `learn_days` (`date` INTEGER NOT NULL, PRIMARY KEY(`date`))")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `learn_paths_done` (`pathId` TEXT NOT NULL, `date` INTEGER NOT NULL, PRIMARY KEY(`pathId`))",
        )
    }
}

/** v3 to v4: the user's meal plans and meal days. Only adds tables. */
val MIGRATION_3_4: Migration = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `meal_plans` (`addedAt` INTEGER NOT NULL, `id` TEXT NOT NULL, " +
                "`fromDate` INTEGER NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`addedAt`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `meal_days` (`date` INTEGER NOT NULL, `planId` TEXT NOT NULL, " +
                "`json` TEXT NOT NULL, `changedAt` INTEGER NOT NULL, PRIMARY KEY(`date`))",
        )
    }
}

/** v4 to v5: runs, and where the user is in the running plan. Only adds tables. */
val MIGRATION_4_5: Migration = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `runs` (`id` TEXT NOT NULL, `at` INTEGER NOT NULL, `day` INTEGER NOT NULL, `session` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, `week` INTEGER NOT NULL, `runSeconds` INTEGER NOT NULL, `totalSeconds` INTEGER NOT NULL, `km` REAL, " +
                "`effort` INTEGER, `note` TEXT NOT NULL, `complete` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS `run_state` (`name` TEXT NOT NULL, `json` TEXT NOT NULL, PRIMARY KEY(`name`))")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
