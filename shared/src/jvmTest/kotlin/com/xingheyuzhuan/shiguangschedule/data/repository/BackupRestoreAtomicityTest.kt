package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.xingheyuzhuan.shiguangschedule.data.db.main.Course
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTable
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTableConfig
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseWeek
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabase
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabaseConstructor
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import com.xingheyuzhuan.shiguangschedule.data.model.AppSettingsModel
import com.xingheyuzhuan.shiguangschedule.data.model.CourseImportExport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalSerializationApi::class)
class BackupRestoreAtomicityTest {
    @Test
    fun duplicateCourseId_leavesAllOldDataAndCurrentIdUntouched() = runBlocking {
        val fixture = createFixture()
        try {
            val bytes = envelope(
                pack("new-1", "duplicate"),
                pack("new-2", "duplicate")
            )
            assertTrue(fixture.backupRepository.restoreAllCourseTablesCbor(bytes).isFailure)
            fixture.assertOldDataIntact()
        } finally {
            fixture.close()
        }
    }

    @Test
    fun invalidSecondTable_rollsBackFirstTableAndOldTableDeletion() = runBlocking {
        val fixture = createFixture()
        try {
            val invalidSlots = listOf(CourseImportExport.TimeSlotJsonModel(1, "09:00", "08:00"))
            val bytes = envelope(
                pack("new-1", "new-course-1"),
                pack("new-2", "new-course-2", invalidSlots)
            )
            assertTrue(fixture.backupRepository.restoreAllCourseTablesCbor(bytes).isFailure)
            fixture.assertOldDataIntact()
        } finally {
            fixture.close()
        }
    }

    private fun envelope(vararg tables: CourseImportExport.SingleTablePack): ByteArray =
        CourseImportExport.cbor.encodeToByteArray(
            CourseImportExport.TotalAppBackupEnvelope.serializer(),
            CourseImportExport.TotalAppBackupEnvelope(0, 1, tables.first().tableId, tables.toList())
        )

    private fun pack(
        tableId: String,
        courseId: String,
        slots: List<CourseImportExport.TimeSlotJsonModel> = listOf(
            CourseImportExport.TimeSlotJsonModel(1, "08:00", "08:45")
        )
    ) = CourseImportExport.SingleTablePack(
        tableId = tableId,
        tableName = tableId,
        createdAt = 2,
        tableData = CourseImportExport.CourseTableExportModel(
            courses = listOf(
                CourseImportExport.ExportCourseJsonModel(
                    id = courseId,
                    name = courseId,
                    teacher = "",
                    position = "",
                    day = 1,
                    startSection = 1,
                    endSection = 1,
                    color = 0,
                    weeks = listOf(1),
                    isCustomTime = false,
                    customStartTime = null,
                    customEndTime = null,
                    remark = null
                )
            ),
            timeSlots = slots,
            config = CourseImportExport.CourseConfigJsonModel("2026-09-07", 20, 45, 10, 1)
        )
    )

    private suspend fun createFixture(): Fixture {
        val directory = FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
            "backup-restore-test-${Random.nextLong().toString().replace('-', '0')}"
        FileSystem.SYSTEM.createDirectories(directory)
        val database = Room.databaseBuilder<MainAppDatabase>(
            name = (directory / "main.db").toString(),
            factory = { MainAppDatabaseConstructor.initialize() }
        ).setDriver(BundledSQLiteDriver()).build()

        database.courseTableDao().insert(CourseTable("old", "旧课表", 1))
        database.courseTableConfigDao().insertOrUpdate(
            CourseTableConfig("old", true, "2026-01-05", 25, 50, 15, 7)
        )
        database.timeSlotDao().insertAll(listOf(TimeSlot(1, "07:00", "07:45", "old", "旧节次")))
        database.courseDao().insertAll(listOf(oldCourse))
        database.courseWeekDao().insertAll(listOf(CourseWeek("old-course", 3), CourseWeek("old-course", 5)))

        val preferences = PreferenceDataStoreFactory.createWithPath(
            produceFile = { directory / "settings.preferences_pb" }
        )
        val styleStore = DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = ScheduleStyleSerializer,
                producePath = { directory / "style.pb" }
            )
        )
        val appSettings = AppSettingsRepository(preferences, database.courseTableDao(), database.courseTableConfigDao())
        appSettings.insertOrUpdateAppSettings(AppSettingsModel(currentCourseTableId = "old"))
        val style = StyleSettingsRepository(styleStore)
        val timeSlots = TimeSlotRepository(database.timeSlotDao(), database.courseDao())
        val tables = CourseTableRepository(
            database.courseTableDao(), database.courseDao(), database.courseWeekDao(), timeSlots, appSettings
        )
        val conversion = CourseConversionRepository(
            database.courseDao(), database.courseWeekDao(), database.timeSlotDao(), appSettings, style
        )
        val backup = BackupRepository(1, "test", database, database.courseTableDao(), tables, conversion, appSettings, style)
        return Fixture(database, directory, appSettings, backup)
    }

    private class Fixture(
        val database: MainAppDatabase,
        private val directory: Path,
        private val appSettings: AppSettingsRepository,
        val backupRepository: BackupRepository
    ) {
        suspend fun assertOldDataIntact() {
            assertEquals(listOf("old"), database.courseTableDao().getAllCourseTables().first().map { it.id })
            assertEquals(listOf(oldCourse), database.courseDao().getCoursesByTableId("old").first())
            assertEquals(listOf(3, 5), database.courseWeekDao().getWeeksByCourseId("old-course").first().map { it.weekNumber })
            assertEquals(listOf(TimeSlot(1, "07:00", "07:45", "old", "旧节次")), database.timeSlotDao().getTimeSlotsByCourseTableId("old").first())
            assertEquals(CourseTableConfig("old", true, "2026-01-05", 25, 50, 15, 7), database.courseTableConfigDao().getConfigOnce("old"))
            assertEquals("old", appSettings.getAppSettingsOnce().currentCourseTableId)
        }

        fun close() {
            database.close()
            runCatching { FileSystem.SYSTEM.deleteRecursively(directory) }
        }
    }

    companion object {
        private val oldCourse = Course(
            id = "old-course",
            courseTableId = "old",
            name = "旧课程",
            teacher = "旧教师",
            position = "旧地点",
            day = 2,
            startSection = 1,
            endSection = 1,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 3,
            remark = "保留"
        )
    }
}
