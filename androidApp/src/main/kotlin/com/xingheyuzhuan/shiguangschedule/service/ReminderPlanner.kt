package com.xingheyuzhuan.shiguangschedule.service

import com.xingheyuzhuan.shiguangschedule.data.db.widget.WidgetCourse
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal data class PlannedCourseReminder(
    val slotIndex: Int,
    val course: WidgetCourse,
    val remindTime: LocalDateTime
)

internal fun planCourseReminders(
    courses: List<WidgetCourse>,
    now: LocalDateTime,
    remindBeforeMinutes: Int,
    slotCount: Int
): List<PlannedCourseReminder> = courses.asSequence()
    .filter { !it.isSkipped }
    .map { course ->
        val start = LocalDateTime.of(LocalDate.parse(course.date), LocalTime.parse(course.startTime))
        PlannedCourseReminder(0, course, start.minusMinutes(remindBeforeMinutes.toLong()))
    }
    .filter { it.remindTime.isAfter(now) }
    .sortedWith(compareBy({ it.remindTime }, { it.course.id }))
    .take(slotCount)
    .mapIndexed { index, reminder -> reminder.copy(slotIndex = index) }
    .toList()
