package com.gokhan.goflows.ui.screen

import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionDateTest {
    private fun millis(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(y, m, d, h, min)
        }.timeInMillis

    @Test
    fun pickDayKeepsTimeOfDay() {
        val original = millis(2026, Calendar.DECEMBER, 16, 14, 35)
        val picked = pickDay(original, 2026, Calendar.DECEMBER, 3)
        assertEquals(millis(2026, Calendar.DECEMBER, 3, 14, 35), picked)
    }

    @Test
    fun sameDayIgnoresTime() {
        assertTrue(isSameDay(millis(2026, 0, 5, 0, 1), millis(2026, 0, 5, 23, 59)))
        assertFalse(isSameDay(millis(2026, 0, 5, 12, 0), millis(2025, 0, 5, 12, 0)))
    }
}
