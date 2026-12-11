package com.example.glarmto.data.util

import com.example.glarmto.data.local.entity.WorkoutEntity

/** The real time of a set, as opposed to the day it is filed under. */
object SetTime {
    private const val NOON_MS = 12L * 60 * 60 * 1000

    /**
     * The time to store for a set filed under [dayStartMillis] (local midnight) and saved at [nowMillis]:
     * the current time when that day is today, otherwise noon of that day (a set added to yesterday was
     * done at some unknown time yesterday, and noon is the middle of it).
     */
    fun loggedAtFor(dayStartMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long =
        if (CalendarDayUtils.normalizeToLocalDayStart(nowMillis) == dayStartMillis) nowMillis
        else dayStartMillis + NOON_MS
}

/** When this set was done: [WorkoutEntity.loggedAtMillis], or its day when that is unknown (0). */
fun WorkoutEntity.performedAtMillis(): Long = if (loggedAtMillis > 0) loggedAtMillis else dateInMillis
