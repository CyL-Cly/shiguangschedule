package com.xingheyuzhuan.shiguangschedule.data.repository

import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTableConfig
import com.xingheyuzhuan.shiguangschedule.data.model.CourseImportExport.CourseConfigJsonModel
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import kotlin.test.Test
import kotlin.test.assertEquals

class SemesterInfoMergeTest {
    @Test
    fun gdouSync_updatesOnlySemesterFields() {
        val current = CourseTableConfig(
            courseTableId = "table",
            showWeekends = true,
            semesterStartDate = "2026-01-01",
            semesterTotalWeeks = 20,
            defaultClassDuration = 50,
            defaultBreakDuration = 15,
            firstDayOfWeek = DayOfWeek.SUNDAY.isoDayNumber
        )
        val updated = current.withSemesterInfo(
            CourseConfigJsonModel(
                semesterStartDate = "2026-09-07",
                semesterTotalWeeks = 22,
                defaultClassDuration = 45,
                defaultBreakDuration = 10,
                firstDayOfWeek = DayOfWeek.MONDAY.isoDayNumber
            ),
            hasAuthoritativeSemesterInfo = true
        )
        assertEquals("2026-09-07", updated.semesterStartDate)
        assertEquals(22, updated.semesterTotalWeeks)
        assertEquals(true, updated.showWeekends)
        assertEquals(50, updated.defaultClassDuration)
        assertEquals(15, updated.defaultBreakDuration)
        assertEquals(DayOfWeek.SUNDAY.isoDayNumber, updated.firstDayOfWeek)
        val withoutSemesterInfo = updated.withSemesterInfo(
            CourseConfigJsonModel(semesterStartDate = null, semesterTotalWeeks = 16),
            hasAuthoritativeSemesterInfo = false
        )
        assertEquals("2026-09-07", withoutSemesterInfo.semesterStartDate)
        assertEquals(22, withoutSemesterInfo.semesterTotalWeeks)
        assertEquals(
            24,
            withoutSemesterInfo.withSemesterInfo(
                CourseConfigJsonModel(semesterStartDate = null, semesterTotalWeeks = 24),
                hasAuthoritativeSemesterInfo = false
            ).semesterTotalWeeks
        )
    }
}
