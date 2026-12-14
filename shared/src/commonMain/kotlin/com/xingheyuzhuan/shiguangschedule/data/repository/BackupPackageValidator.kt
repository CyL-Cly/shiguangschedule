package com.xingheyuzhuan.shiguangschedule.data.repository

import com.xingheyuzhuan.shiguangschedule.data.model.CourseImportExport
import kotlinx.serialization.ExperimentalSerializationApi

@OptIn(ExperimentalSerializationApi::class)
internal fun validateBackupPackage(backupPackage: AppBackupPackage) {
    val moduleKeys = backupPackage.meta.modules.map { it.key }
    require(moduleKeys.isNotEmpty()) { "备份不包含模块" }
    require(moduleKeys.size == moduleKeys.toSet().size) { "备份包含重复模块" }

    backupPackage.meta.modules.forEach { info ->
        val data = requireNotNull(backupPackage.payloadMap[info.key]) { "备份缺少模块：${info.key}" }
        require(data.isNotEmpty()) { "备份模块为空：${info.key}" }
        when (info.key) {
            BackupModule.COURSE.key -> {
                val envelope = CourseImportExport.cbor.decodeFromByteArray(
                    CourseImportExport.TotalAppBackupEnvelope.serializer(), data
                )
                require(envelope.appVersionCode <= CourseImportExport.COURSE_SCHEMA_VERSION) {
                    "课程备份版本过新"
                }
            }
            BackupModule.STYLE.key -> {
                val envelope = CourseImportExport.cbor.decodeFromByteArray(
                    StyleBackupEnvelope.serializer(), data
                )
                require(envelope.appVersionCode <= StyleSettingsRepository.STYLE_SCHEMA_VERSION) {
                    "样式备份版本过新"
                }
            }
        }
    }
}
