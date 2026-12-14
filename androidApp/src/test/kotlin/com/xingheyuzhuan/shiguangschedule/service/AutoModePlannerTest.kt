package com.xingheyuzhuan.shiguangschedule.service

import com.xingheyuzhuan.shiguangschedule.data.db.widget.WidgetCourse
import com.xingheyuzhuan.shiguangschedule.data.model.AutoControlMode
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoModePlannerTest {
    @Test
    fun overlappingCourses_keepModeActiveUntilLatestRelevantEnd() {
        val courses = listOf(
            course("a", "08:00", "12:00"),
            course("b", "10:00", "11:00")
        )
        assertTrue(planAutoMode(courses, at("10:30")).shouldBeActive)
        val atFirstEnd = planAutoMode(courses, at("11:00"))
        assertTrue(atFirstEnd.shouldBeActive)
        assertEquals(at("12:00"), atFirstEnd.nextEnd)
        assertFalse(planAutoMode(courses, at("12:00")).shouldBeActive)
    }

    @Test
    fun adjacentCourses_doNotCreateGapAtSharedBoundary() {
        val courses = listOf(course("a", "08:00", "09:00"), course("b", "09:00", "10:00"))
        val schedule = planAutoMode(courses, at("09:00"))
        assertTrue(schedule.shouldBeActive)
        assertEquals(at("10:00"), schedule.nextEnd)
        assertNull(schedule.nextStart)
    }

    @Test
    fun skippedCourse_doesNotAffectSchedule() {
        val skipped = course("a", "08:00", "09:00").copy(isSkipped = true)
        assertFalse(planAutoMode(listOf(skipped), at("08:30")).shouldBeActive)
    }

    @Test
    fun modeSwitch_restoresActualOldModeBeforeEnablingNewMode() {
        assertEquals(
            AutoModeTransition(AutoControlMode.DND, AutoControlMode.SILENT),
            planAutoModeTransition(AutoControlMode.DND, AutoControlMode.SILENT)
        )
        assertEquals(
            AutoModeTransition(AutoControlMode.SILENT, null),
            planAutoModeTransition(AutoControlMode.SILENT, null)
        )
        assertEquals(
            AutoModeTransition(null, null),
            planAutoModeTransition(AutoControlMode.DND, AutoControlMode.DND)
        )
    }

    private fun at(time: String) = LocalDateTime.parse("2026-09-07T$time:00")

    private fun course(id: String, start: String, end: String) = WidgetCourse(
        id = id,
        name = id,
        teacher = "",
        position = "",
        startTime = start,
        endTime = end,
        isSkipped = false,
        date = "2026-09-07",
        colorInt = 0
    )
}
