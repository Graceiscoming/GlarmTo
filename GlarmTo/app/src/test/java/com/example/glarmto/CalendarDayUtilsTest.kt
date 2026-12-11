package com.example.glarmto

import com.example.glarmto.data.util.CalendarDayUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CalendarDayUtilsTest {

    @Test
    fun `edit window starts 7 calendar days back and ends tonight across a DST change`() {
        val original = TimeZone.getDefault()
        try {
            // 2025-11-02 is a 25-hour day in New York (clocks go back), inside the window.
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val today = Calendar.getInstance().apply { clear(); set(2025, Calendar.NOVEMBER, 5) }.timeInMillis
            val expectedStart = Calendar.getInstance().apply { clear(); set(2025, Calendar.OCTOBER, 29) }.timeInMillis
            val expectedEnd = Calendar.getInstance().apply { clear(); set(2025, Calendar.NOVEMBER, 6) }.timeInMillis - 1

            val (rangeStart, rangeEnd) = CalendarDayUtils.editableLocalRange(today)

            assertEquals(expectedStart, rangeStart)
            assertEquals(expectedEnd, rangeEnd)
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test
    fun `normalizeToLocalDayStart is idempotent`() {
        val raw = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 15, 30, 45)
        }.timeInMillis
        val once = CalendarDayUtils.normalizeToLocalDayStart(raw)
        val twice = CalendarDayUtils.normalizeToLocalDayStart(once)
        assertEquals(once, twice)
        val c = Calendar.getInstance().apply { timeInMillis = once }
        assertEquals(0, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, c.get(Calendar.MINUTE))
    }

    private fun daysFrom(day: Long, n: Int) =
        Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, n) }.timeInMillis

    @Test
    fun `today and the 7 days before are editable, not day 8 back or tomorrow`() {
        val today = CalendarDayUtils.localTodayStartMillis()
        assertTrue(CalendarDayUtils.isEditableDay(today, today))
        assertTrue("late tonight", CalendarDayUtils.isEditableDay(daysFrom(today, 1) - 1, today))
        assertTrue(CalendarDayUtils.isEditableDay(daysFrom(today, -1) + 5 * 60 * 60 * 1000L, today))
        assertTrue(CalendarDayUtils.isEditableDay(daysFrom(today, -7), today))
        assertFalse(CalendarDayUtils.isEditableDay(daysFrom(today, -8), today))
        assertFalse(CalendarDayUtils.isEditableDay(daysFrom(today, 1), today))
    }

    @Test
    fun `date pickers allow past days but not future ones`() {
        val today = CalendarDayUtils.localTodayStartMillis()
        assertTrue(CalendarDayUtils.isNotFutureDay(today, today))
        assertTrue(CalendarDayUtils.isNotFutureDay(daysFrom(today, -400), today))
        assertFalse(CalendarDayUtils.isNotFutureDay(daysFrom(today, 1), today))
    }

    @Test
    fun `localDayStartFromMaterialPickerUtc maps UTC calendar day to local start`() {
        // 2024-06-15 00:00:00 UTC
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2024, Calendar.JUNE, 15, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val utcMillis = utcCal.timeInMillis
        val localStart = CalendarDayUtils.localDayStartFromMaterialPickerUtc(utcMillis)
        val local = Calendar.getInstance().apply { timeInMillis = localStart }
        assertEquals(2024, local.get(Calendar.YEAR))
        assertEquals(Calendar.JUNE, local.get(Calendar.MONTH))
        assertEquals(15, local.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, local.get(Calendar.HOUR_OF_DAY))
    }
}
