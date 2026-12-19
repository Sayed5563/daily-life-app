package app.dailylife.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun migrationKeepsExistingDataAndAddsProgrammeTables() {
        helper.createDatabase("migration-test", 1).apply {
            execSQL("INSERT INTO prayer_marks (date, slot, onTime) VALUES ('2026-12-01', 'FAJR', 1)")
            execSQL("INSERT INTO skills (id, name, stepsJson) VALUES ('s1', 'Guitar', '[]')")
            execSQL(
                "INSERT INTO challenges (date, ideaId, skillStepId, text, done, note) " +
                    "VALUES ('2026-12-01', NULL, NULL, 'Walk', 1, 'nice')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate("migration-test", 2, true, MIGRATION_1_2)

        db.query("SELECT date, slot, onTime FROM prayer_marks").use {
            assertEquals(1, it.count)
            it.moveToFirst()
            assertEquals("FAJR", it.getString(1))
            assertEquals(1, it.getInt(2))
        }
        db.query("SELECT name FROM skills").use { it.moveToFirst(); assertEquals("Guitar", it.getString(0)) }
        db.query("SELECT text, note FROM challenges").use {
            it.moveToFirst()
            assertEquals("Walk", it.getString(0))
            assertEquals("nice", it.getString(1))
        }

        db.execSQL(
            "INSERT INTO programme_runs VALUES ('r1', 'p', 'EASY', 20000, NULL, 'ACTIVE', NULL, 0, '{}', 1)",
        )
        db.execSQL("INSERT INTO programme_days VALUES ('r1', 1, 20000, 0, NULL, NULL)")
        db.query("SELECT COUNT(*) FROM programme_days").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }
}
