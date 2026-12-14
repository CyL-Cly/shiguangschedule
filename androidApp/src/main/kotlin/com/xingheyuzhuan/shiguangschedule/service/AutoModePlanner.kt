package com.xingheyuzhuan.shiguangschedule.service

import com.xingheyuzhuan.shiguangschedule.data.db.widget.WidgetCourse
import com.xingheyuzhuan.shiguangschedule.data.model.AutoControlMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal data class AutoModeSchedule(
    val shouldBeActive: Boolean,
    val nextStart: LocalDateTime?,
    val nextEnd: LocalDateTime?
)

internal data class AutoModeTransition(
    val modeToRestore: AutoControlMode?,
    val modeToEnable: AutoControlMode?
)

internal fun planAutoModeTransition(
    activeMode: AutoControlMode?,
    desiredMode: AutoControlMode?
): AutoModeTransition = if (activeMode == desiredMode) {
    AutoModeTransition(null, null)
} else {
    AutoModeTransition(activeMode, desiredMode)
}

internal fun planAutoMode(courses: List<WidgetCourse>, now: LocalDateTime): AutoModeSchedule {
    val intervals = courses.asSequence()
        .filter { !it.isSkipped }
        .map { course ->
            val date = LocalDate.parse(course.date)
            date.atTime(LocalTime.parse(course.startTime)) to date.atTime(LocalTime.parse(course.endTime))
        }
        .filter { (start, end) -> end.isAfter(start) }
        .toList()

    return AutoModeSchedule(
        shouldBeActive = intervals.any { (start, end) -> !now.isBefore(start) && now.isBefore(end) },
        nextStart = intervals.map { it.first }.filter { it.isAfter(now) }.minOrNull(),
        nextEnd = intervals.map { it.second }.filter { it.isAfter(now) }.minOrNull()
    )
}
