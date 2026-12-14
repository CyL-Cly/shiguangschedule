package com.xingheyuzhuan.shiguangschedule.data.repository

import com.xingheyuzhuan.shiguangschedule.data.db.main.Course
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseDao
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlotDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Single

/**
 * 时间段数据仓库。
 */
@Single
class TimeSlotRepository(
    private val timeSlotDao: TimeSlotDao,
    private val courseDao: CourseDao
) {
    /**
     * 获取指定课表的所有时间段，返回一个数据流。
     */
    fun getTimeSlotsByCourseTableId(courseTableId: String): Flow<List<TimeSlot>> {
        return timeSlotDao.getTimeSlotsByCourseTableId(courseTableId)
    }

    /**
     * 插入或更新所有时间段。
     */
    suspend fun insertAll(timeSlots: List<TimeSlot>) {
        timeSlotDao.insertAll(timeSlots)
    }

    /**
     * 完全替换指定课表下的所有时间段数据。
     */
    suspend fun replaceAllForCourseTable(courseTableId: String, timeSlots: List<TimeSlot>) {
        val affectedCourses = findCoursesAffectedByTimeSlotReplacement(
            courses = courseDao.getCoursesByTableId(courseTableId).first(),
            oldSlots = timeSlotDao.getTimeSlotsByCourseTableId(courseTableId).first(),
            newSlots = timeSlots
        )
        if (affectedCourses.isNotEmpty()) throw TimeSlotInUseException(affectedCourses)
        timeSlotDao.replaceAllForCourseTable(courseTableId, timeSlots)
    }
}

class TimeSlotInUseException(val courseNames: List<String>) : IllegalArgumentException()

internal fun findCoursesAffectedByTimeSlotReplacement(
    courses: List<Course>,
    oldSlots: List<TimeSlot>,
    newSlots: List<TimeSlot>
): List<String> {
    val oldByNumber = oldSlots.associateBy { it.number }
    val newByNumber = newSlots.associateBy { it.number }
    val isShrinking = newSlots.size < oldSlots.size

    return courses.filter { course ->
        if (course.isCustomTime) return@filter false
        val start = course.startSection ?: return@filter false
        val end = course.endSection ?: return@filter false
        (start..end).any { section ->
            val newSlot = newByNumber[section]
            if (newSlot == null) return@any true
            if (!isShrinking) return@any false
            val oldSlot = oldByNumber[section] ?: return@any false
            oldSlot.startTime != newSlot.startTime || oldSlot.endTime != newSlot.endTime
        }
    }.map { it.name }.distinct()
}