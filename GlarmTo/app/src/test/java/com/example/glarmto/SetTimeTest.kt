package com.example.glarmto

import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.data.util.MuscleGroup
import com.example.glarmto.data.util.RecoveryCalculator
import com.example.glarmto.data.util.SetTime
import com.example.glarmto.data.util.performedAtMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Sets keep the time they were done, and recovery counts from that time instead of midnight. */
class SetTimeTest {

    private val hour = 60L * 60 * 1000

    private fun at(dayOffset: Int, hourOfDay: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, dayOffset)
        set(Calendar.HOUR_OF_DAY, hourOfDay)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayOf(millis: Long) = CalendarDayUtils.normalizeToLocalDayStart(millis)

    @Test
    fun `a set added to today keeps the current time`() {
        val now = at(0, 20)
        assertEquals(now, SetTime.loggedAtFor(dayOf(now), now))
    }

    @Test
    fun `a set added to yesterday is placed at noon yesterday`() {
        val now = at(0, 9)
        val yesterday = dayOf(at(-1, 9))
        assertEquals(yesterday + 12 * hour, SetTime.loggedAtFor(yesterday, now))
    }

    @Test
    fun `performed time falls back to the day when the real time is unknown`() {
        val day = dayOf(at(0, 9))
        val known = WorkoutEntity(exerciseName = "Squat", weight = 1.0, reps = 1, dateInMillis = day, loggedAtMillis = day + 5 * hour)
        val unknown = known.copy(loggedAtMillis = 0)

        assertEquals(day + 5 * hour, known.performedAtMillis())
        assertEquals(day, unknown.performedAtMillis())
    }

    @Test
    fun `recovery counts from when the set was done, not from midnight`() {
        val doneAt = at(0, 20)
        val now = doneAt + hour
        val set = WorkoutEntity(
            exerciseName = "Squat", weight = 100.0, reps = 5, dateInMillis = dayOf(doneAt), loggedAtMillis = doneAt
        )

        val legs = RecoveryCalculator.calculate(List(4) { set }, now).getValue(MuscleGroup.Legs)

        // 4 sets = 60% damage, 1 hour of 48 recovered: about 41%. Counting from midnight it would be ~80%.
        assertEquals(0.4f + 1f / 48f, legs, 0.001f)
    }

    @Test
    fun `old sets without a time still use their day`() {
        val day = dayOf(at(0, 0))
        val set = WorkoutEntity(exerciseName = "Squat", weight = 100.0, reps = 5, dateInMillis = day)

        val legs = RecoveryCalculator.calculate(listOf(set), day + 24 * hour).getValue(MuscleGroup.Legs)

        assertTrue(legs > 0.99f) // 15% damage, 24 of 48 hours recovered
    }
}
