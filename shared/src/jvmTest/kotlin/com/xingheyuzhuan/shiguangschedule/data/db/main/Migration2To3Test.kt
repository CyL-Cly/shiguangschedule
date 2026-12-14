package com.xingheyuzhuan.shiguangschedule.data.db.main

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class Migration2To3Test {
    @Test
    fun migrationWithForeignKeys_preservesCourseWeeks() = runBlocking {
        verifyMigration(foreignKeysEnabled = true)
    }

    @Test
    fun migrationWithoutForeignKeys_preservesCourseWeeksWithoutDuplicateInsert() = runBlocking {
        verifyMigration(foreignKeysEnabled = false)
    }

    private suspend fun verifyMigration(foreignKeysEnabled: Boolean) {
        val connection = BundledSQLiteDriver().open(":memory:")
        try {
            connection.execSQL("PRAGMA foreign_keys = ${if (foreignKeysEnabled) "ON" else "OFF"}")
            connection.execSQL("CREATE TABLE course_tables (id TEXT NOT NULL PRIMARY KEY)")
            connection.execSQL(
                """
                CREATE TABLE courses (
                    id TEXT NOT NULL PRIMARY KEY,
                    courseTableId TEXT NOT NULL,
                    name TEXT NOT NULL,
                    teacher TEXT NOT NULL,
                    position TEXT NOT NULL,
                    day INTEGER NOT NULL,
                    startSection INTEGER NOT NULL,
                    endSection INTEGER NOT NULL,
                    colorInt INTEGER NOT NULL,
                    FOREIGN KEY(courseTableId) REFERENCES course_tables(id) ON DELETE CASCADE
                )
                """
            )
            connection.execSQL(
                """
                CREATE TABLE course_weeks (
                    courseId TEXT NOT NULL,
                    weekNumber INTEGER NOT NULL,
                    PRIMARY KEY(courseId, weekNumber),
                    FOREIGN KEY(courseId) REFERENCES courses(id) ON DELETE CASCADE
                )
                """
            )
            connection.execSQL("INSERT INTO course_tables VALUES ('table')")
            connection.execSQL("INSERT INTO courses VALUES ('course', 'table', '课程', '', '', 1, 1, 2, 0)")
            connection.execSQL("INSERT INTO course_weeks VALUES ('course', 1), ('course', 2)")

            MIGRATION_2_3.migrate(connection)

            assertEquals(1L, connection.scalar("SELECT COUNT(*) FROM courses"))
            assertEquals(2L, connection.scalar("SELECT COUNT(*) FROM course_weeks"))
            assertEquals(0L, connection.scalar("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'course_weeks_migration_backup'"))
        } finally {
            connection.close()
        }
    }

    private fun SQLiteConnection.scalar(sql: String): Long =
        prepare(sql).use { statement ->
            statement.step()
            statement.getLong(0)
        }
}
