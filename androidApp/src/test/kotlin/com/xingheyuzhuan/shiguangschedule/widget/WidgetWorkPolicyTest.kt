package com.xingheyuzhuan.shiguangschedule.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetWorkPolicyTest {
    @Test
    fun removingOneProvider_keepsUiWorkWhileAnotherTypeRemains() {
        assertFalse(shouldCancelWidgetUiWork(listOf(0, 0, 2, 0, 1)))
        assertFalse(shouldCancelWidgetUiWork(listOf(0, 0, 0, 0, 1)))
    }

    @Test
    fun allProvidersEmpty_allowsUiWorkCancellation() {
        assertTrue(shouldCancelWidgetUiWork(List(5) { 0 }))
    }
}
