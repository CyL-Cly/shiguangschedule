package com.xingheyuzhuan.shiguangschedule.data.repository

import com.xingheyuzhuan.shiguangschedule.data.db.main.Course
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TimeSlotReplacementTest {
    private val oldSlots = listOf(
        slot(1, "08:00", "08:45"),
        slot(2, "08:50", "09:35"),
        slot(3, "09:50", "10:35")
    )

    @Test
    fun deletingReferencedMiddleSlot_isRejected() {
        val renumbered = listOf(oldSlots[0], oldSlots[2].copy(number = 2))
        assertEquals(
            listOf("中间节次课", "后续节次课"),
            findCoursesAffectedByTimeSlotReplacement(
                listOf(course("c1", "中间节次课", 2), course("c2", "后续节次课", 3)),
                oldSlots,
                renumbered
            )
        )
    }

    @Test
    fun deletingReferencedLastOrAllSlots_isRejected() {
        val course = course("c1", "末尾节次课", 3)
        assertEquals(listOf("末尾节次课"), findCoursesAffectedByTimeSlotReplacement(listOf(course), oldSlots, oldSlots.take(2)))
        assertEquals(listOf("末尾节次课"), findCoursesAffectedByTimeSlotReplacement(listOf(course), oldSlots, emptyList()))
    }

    @Test
    fun deletingUnreferencedLastSlot_isAllowed() {
        assertTrue(findCoursesAffectedByTimeSlotReplacement(listOf(course("c1", "第一节课", 1)), oldSlots, oldSlots.take(2)).isEmpty())
    }

    @Test
    fun editingTimesWithoutDeletingSlots_keepsExistingBehavior() {
        val edited = oldSlots.mapIndexed { index, slot ->
            if (index == 0) slot.copy(startTime = "07:50", endTime = "08:35") else slot
        }
        assertTrue(findCoursesAffectedByTimeSlotReplacement(listOf(course("c1", "第一节课", 1)), oldSlots, edited).isEmpty())
    }

    private fun slot(number: Int, start: String, end: String) = TimeSlot(number, start, end, "table")

    private fun course(id: String, name: String, section: Int) = Course(
        id = id,
        courseTableId = "table",
        name = name,
        teacher = "",
        position = "",
        day = 1,
        startSection = section,
        endSection = section,
        isCustomTime = false,
        customStartTime = null,
        customEndTime = null,
        colorInt = 0
    )
}
