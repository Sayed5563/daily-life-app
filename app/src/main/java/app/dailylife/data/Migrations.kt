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
