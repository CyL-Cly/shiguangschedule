package com.xingheyuzhuan.shiguangschedule.service

import com.xingheyuzhuan.shiguangschedule.data.db.widget.WidgetCourse
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {
    private val now = LocalDateTime.parse("2026-09-07T08:00:00")

    @Test
    fun pastAndCurrentReminders_doNotConsumeSlots() {
        val courses = listOf(
            course("past", "2026-09-07", "07:00"),
            course("now", "2026-09-07", "08:00"),
            course("future", "2026-09-07", "08:01")
        )
        val planned = planCourseReminders(courses, now, 0, 101)
        assertEquals(listOf("future"), planned.map { it.course.id })
        assertEquals(0, planned.single().slotIndex)
    }

    @Test
    fun rollingWindow_selectsNearestFutureRemindersAndAdmitsNextAfterTrigger() {
        val courses = (0 until 102).map { index ->
            course("c%03d".format(index), "2026-09-07", "09:00").let {
                it.copy(startTime = LocalDateTime.parse("2026-09-07T09:00:00").plusMinutes(index.toLong()).toLocalTime().toString())
            }
        } + course("past", "2026-09-07", "07:00")

        val firstWindow = planCourseReminders(courses, now, 0, 101)
        assertEquals(101, firstWindow.size)
        assertEquals("c000", firstWindow.first().course.id)
        assertEquals("c100", firstWindow.last().course.id)
        assertFalse(firstWindow.any { it.course.id == "c101" || it.course.id == "past" })

        val afterFirstTrigger = planCourseReminders(courses, firstWindow.first().remindTime, 0, 101)
        assertEquals(101, afterFirstTrigger.size)
        assertEquals("c001", afterFirstTrigger.first().course.id)
        assertTrue(afterFirstTrigger.any { it.course.id == "c101" })
    }

    @Test
    fun skippedReminder_isExcluded() {
        val skipped = course("skip", "2026-09-07", "09:00").copy(isSkipped = true)
        assertTrue(planCourseReminders(listOf(skipped), now, 15, 101).isEmpty())
    }

    private fun course(id: String, date: String, start: String) = WidgetCourse(
        id = id,
        name = id,
        teacher = "",
        position = "",
        startTime = start,
        endTime = "23:59",
        isSkipped = false,
        date = date,
        colorInt = 0
    )
}
