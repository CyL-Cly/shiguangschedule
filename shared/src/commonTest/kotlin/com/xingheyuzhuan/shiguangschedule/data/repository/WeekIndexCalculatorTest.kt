package com.xingheyuzhuan.shiguangschedule.data.repository

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeekIndexCalculatorTest {
    private val semesterStart = "2026-09-07" // 周一

    @Test
    fun mondayAndSundayFirstDay_matchMainScheduleAlignment() {
        val followingSunday = LocalDate(2026, 9, 13)
        assertEquals(1, calculateWeekIndexAtDate(followingSunday, semesterStart, DayOfWeek.MONDAY.isoDayNumber))
        assertEquals(2, calculateWeekIndexAtDate(followingSunday, semesterStart, DayOfWeek.SUNDAY.isoDayNumber))
    }

    @Test
    fun nonAlignedStartAndWeekBoundary_useConfiguredFirstDay() {
        assertEquals(1, calculateWeekIndexAtDate(LocalDate(2026, 9, 12), semesterStart, DayOfWeek.SUNDAY.isoDayNumber))
        assertEquals(2, calculateWeekIndexAtDate(LocalDate(2026, 9, 13), semesterStart, DayOfWeek.SUNDAY.isoDayNumber))
        assertEquals(1, calculateWeekIndexAtDate(LocalDate(2026, 9, 13), semesterStart, DayOfWeek.MONDAY.isoDayNumber))
        assertEquals(2, calculateWeekIndexAtDate(LocalDate(2026, 9, 14), semesterStart, DayOfWeek.MONDAY.isoDayNumber))
    }

    @Test
    fun datesOutsideSemester_canBeRejectedByWeekRange() {
        val before = calculateWeekIndexAtDate(LocalDate(2026, 8, 30), semesterStart, DayOfWeek.MONDAY.isoDayNumber)
        val after = calculateWeekIndexAtDate(LocalDate(2027, 2, 1), semesterStart, DayOfWeek.MONDAY.isoDayNumber)
        assertTrue(before == null || before !in 1..20)
        assertTrue(after == null || after !in 1..20)
    }

    @Test
    fun invalidConfig_returnsNull() {
        assertNull(calculateWeekIndexAtDate(LocalDate(2026, 9, 7), null, 1))
        assertNull(calculateWeekIndexAtDate(LocalDate(2026, 9, 7), "not-a-date", 1))
        assertNull(calculateWeekIndexAtDate(LocalDate(2026, 9, 7), semesterStart, 8))
    }
}
