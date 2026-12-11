package com.example.glarmto.data.util

import java.util.Calendar
import java.util.TimeZone

/**
 * Helpers so Material3 [androidx.compose.material3.DatePicker] (UTC midnight per selection)
 * matches local calendar days used by Room queries and [GlarmToRepository.getDayRange].
 */
object CalendarDayUtils {

    /** Start of "today" in the device default timezone. */
    fun localTodayStartMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** Floor any instant to start of that local calendar day. */
    fun normalizeToLocalDayStart(wallMillis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = wallMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Converts Material3 date picker millis (start of selected day in UTC) to
     * start of that same calendar date in the default timezone.
     */
    fun localDayStartFromMaterialPickerUtc(utcPickerMillis: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcPickerMillis
        }
        val y = utc.get(Calendar.YEAR)
        val m = utc.get(Calendar.MONTH)
        val d = utc.get(Calendar.DAY_OF_MONTH)
        return Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, d)
        }.timeInMillis
    }

    /** How many days back from today entries can still be added, changed or deleted. */
    const val EDITABLE_DAYS_BACK = 7

    /**
     * The one edit window used by every screen (Workout, Nutrition, History): from the start of the day
     * [EDITABLE_DAYS_BACK] days ago to the last millisecond of today. Nothing can be logged for a future day.
     */
    fun editableLocalRange(todayStart: Long = localTodayStartMillis()): Pair<Long, Long> {
        // Step by calendar days, not 24h blocks, so a daylight-saving change day doesn't shift the ends by an hour.
        val start = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -EDITABLE_DAYS_BACK)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, 1)
            add(Calendar.MILLISECOND, -1)
        }.timeInMillis
        return Pair(start, end)
    }

    /** True when the local day containing [millis] is inside [editableLocalRange]. */
    fun isEditableDay(millis: Long, todayStart: Long = localTodayStartMillis()): Boolean {
        val (start, end) = editableLocalRange(todayStart)
        return normalizeToLocalDayStart(millis) in start..end
    }

    /** True for today and earlier days, so date pickers can hide future days. */
    fun isNotFutureDay(millis: Long, todayStart: Long = localTodayStartMillis()): Boolean =
        normalizeToLocalDayStart(millis) <= todayStart
}
