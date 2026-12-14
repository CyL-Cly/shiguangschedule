package com.xingheyuzhuan.shiguangschedule.data.repository

import com.xingheyuzhuan.shiguangschedule.data.model.CourseImportExport
import kotlinx.serialization.ExperimentalSerializationApi
import kotlin.test.Test
import kotlin.test.assertFails

@OptIn(ExperimentalSerializationApi::class)
class BackupPackageValidatorTest {
    private val courseBytes = CourseImportExport.cbor.encodeToByteArray(
        CourseImportExport.TotalAppBackupEnvelope.serializer(),
        CourseImportExport.TotalAppBackupEnvelope(
            backupTimestamp = 0,
            appVersionCode = CourseImportExport.COURSE_SCHEMA_VERSION,
            currentCourseTableId = "table",
            allTables = listOf(
                CourseImportExport.SingleTablePack(
                    tableId = "table",
                    tableName = "测试课表",
                    createdAt = 0,
                    tableData = CourseImportExport.CourseTableExportModel(
                        courses = emptyList(),
                        timeSlots = emptyList(),
                        config = CourseImportExport.CourseConfigJsonModel()
                    )
                )
            )
        )
    )
    private val styleBytes = CourseImportExport.cbor.encodeToByteArray(
        StyleBackupEnvelope.serializer(),
        StyleBackupEnvelope(0, StyleSettingsRepository.STYLE_SCHEMA_VERSION, ByteArray(0))
    )
    private val modules = listOf(
        ModuleInfo(BackupModule.COURSE.key, CourseImportExport.COURSE_SCHEMA_VERSION),
        ModuleInfo(BackupModule.STYLE.key, StyleSettingsRepository.STYLE_SCHEMA_VERSION)
    )

    @Test
    fun completePackage_passesValidationBeforeAnyRestore() {
        validateBackupPackage(packageWith(courseBytes, styleBytes))
    }

    @Test
    fun missingCourseModule_isRejected() {
        assertFails { validateBackupPackage(AppBackupPackage(meta(), mapOf(BackupModule.STYLE.key to styleBytes))) }
    }

    @Test
    fun missingStyleModule_isRejected() {
        assertFails { validateBackupPackage(AppBackupPackage(meta(), mapOf(BackupModule.COURSE.key to courseBytes))) }
    }

    @Test
    fun corruptedModule_isRejectedBeforeRestore() {
        assertFails { validateBackupPackage(packageWith(courseBytes, byteArrayOf(1, 2, 3))) }
        assertFails { validateBackupPackage(packageWith(byteArrayOf(1, 2, 3), styleBytes)) }
    }

    private fun packageWith(course: ByteArray, style: ByteArray) = AppBackupPackage(
        meta(), mapOf(BackupModule.COURSE.key to course, BackupModule.STYLE.key to style)
    )

    private fun meta() = BackupMeta(0, 1, "test", modules)
}
