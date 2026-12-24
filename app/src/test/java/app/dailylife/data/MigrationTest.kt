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

    @Test
    fun migrate2To3KeepsDataAndAddsTables() {
        helper.createDatabase("migration-test-3", 2).apply {
            execSQL("INSERT INTO programme_runs VALUES ('r1', 'p', 'EASY', 20000, NULL, 'ACTIVE', NULL, 0, '{}', 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate("migration-test-3", 3, true, MIGRATION_2_3)

        db.query("SELECT id FROM programme_runs").use { it.moveToFirst(); assertEquals("r1", it.getString(0)) }
        db.execSQL("INSERT INTO learn_lessons VALUES ('p1', 'l1', 20000, 3, 20000)")
        db.execSQL("INSERT INTO learn_reviews VALUES ('q1', 'p1', 'l1', 20001, 1)")
        db.execSQL("INSERT INTO learn_days VALUES (20000)")
        db.execSQL("INSERT INTO learn_paths_done VALUES ('p1', 20000)")
        for (table in listOf("learn_lessons", "learn_reviews", "learn_days", "learn_paths_done")) {
            db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); assertEquals(table, 1, it.getInt(0)) }
        }
    }

    @Test
    fun migrate3To4KeepsDataAndAddsTheMealTables() {
        helper.createDatabase("migration-test-4", 3).apply {
            execSQL("INSERT INTO prayer_marks (date, slot, onTime) VALUES ('2026-12-01', 'FAJR', 1)")
            execSQL("INSERT INTO learn_days VALUES (20000)")
            close()
        }

        val db = helper.runMigrationsAndValidate("migration-test-4", 4, true, MIGRATION_3_4)

        for (table in listOf("prayer_marks", "learn_days")) {
            db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); assertEquals(table, 1, it.getInt(0)) }
        }
        db.execSQL("INSERT INTO meal_plans VALUES (1, 'p', 20000, '{}')")
        db.execSQL("INSERT INTO meal_days VALUES (20000, 'p', '{}', 1)")
    }

    @Test
    fun migrate4To5KeepsDataAndAddsTheRunTables() {
        helper.createDatabase("migration-test-5", 4).apply {
            execSQL("INSERT INTO prayer_marks (date, slot, onTime) VALUES ('2026-12-01', 'FAJR', 1)")
            execSQL("INSERT INTO meal_days VALUES (20000, 'p', '{}', 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate("migration-test-5", 5, true, MIGRATION_4_5)

        for (table in listOf("prayer_marks", "meal_days")) {
            db.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); assertEquals(table, 1, it.getInt(0)) }
        }
        db.execSQL("INSERT INTO runs VALUES ('r', 1, 20000, 'k', 'EASY', 1, 60, 70, NULL, NULL, '', 1)")
        db.execSQL("INSERT INTO run_state VALUES ('choices', '{}')")
    }
}
