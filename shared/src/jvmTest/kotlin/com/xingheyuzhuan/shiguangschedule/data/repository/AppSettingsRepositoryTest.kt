package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTable
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabase
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabaseConstructor
import com.xingheyuzhuan.shiguangschedule.data.model.AppSettingsModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsRepositoryTest {
    @Test
    fun lateDefaultTableInsertion_reemitsFallbackIdInSameCollection() = runBlocking {
        val directory = FileSystem.SYSTEM_TEMPORARY_DIRECTORY /
            "app-settings-test-${Random.nextLong().toString().replace('-', '0')}"
        FileSystem.SYSTEM.createDirectories(directory)
        val database = Room.databaseBuilder<MainAppDatabase>(
            name = (directory / "main.db").toString(),
            factory = { MainAppDatabaseConstructor.initialize() }
        ).setDriver(BundledSQLiteDriver()).build()
        try {
            val preferences = PreferenceDataStoreFactory.createWithPath(
                produceFile = { directory / "settings.preferences_pb" }
            )
            val repository = AppSettingsRepository(preferences, database.courseTableDao(), database.courseTableConfigDao())
            val emissions = mutableListOf<String>()
            val collection = launch {
                repository.getAppSettings().take(2).toList().forEach {
                    emissions += it.currentCourseTableId
                }
            }
            withTimeout(5_000) {
                while (emissions.isEmpty()) delay(10)
            }
            assertEquals("", emissions.single())

            database.courseTableDao().insert(CourseTable("default", "默认课表", 1))
            withTimeout(5_000) { collection.join() }
            assertEquals(listOf("", "default"), emissions)

            repository.insertOrUpdateAppSettings(AppSettingsModel(currentCourseTableId = "saved"))
            database.courseTableDao().insert(CourseTable("earlier", "更早课表", 0))
            assertEquals("saved", repository.getAppSettingsOnce().currentCourseTableId)
        } finally {
            database.close()
            runCatching { FileSystem.SYSTEM.deleteRecursively(directory) }
        }
    }
}
