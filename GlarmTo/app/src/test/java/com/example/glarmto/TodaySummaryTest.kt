package com.example.glarmto

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The numbers the home-screen widget shows. */
class TodaySummaryTest {
    @Test
    fun `today's sets, calories, water and goals are summed for the widget`() = runBlocking {
        val dao = RecordingFakeGlarmToDao()
        dao.mockUserFlow.value = UserEntity(username = "testuser", dailyGoal = 2200, dailyWaterGoalMl = 2500)
        val today = CalendarDayUtils.localTodayStartMillis() + 60_000
        val yesterday = today - 24L * 60 * 60 * 1000
        dao.insertedWorkouts += WorkoutEntity(id = 1, exerciseName = "Squat", weight = 100.0, reps = 5, dateInMillis = today, username = "testuser")
        dao.insertedWorkouts += WorkoutEntity(id = 2, exerciseName = "Squat", weight = 100.0, reps = 5, dateInMillis = yesterday, username = "testuser")
        dao.insertedNutrition += NutritionEntity(id = 1, foodName = "Rice", calories = 500, dateInMillis = today, username = "testuser")
        dao.insertedWater += WaterEntity(1, "testuser", today, 750)

        val s = GlarmToRepository(dao, StaticFakeSessionManager()).getTodaySummary()!!

        assertEquals(1, s.sets)
        assertEquals(500, s.caloriesEaten)
        assertEquals(2200, s.calorieGoal)
        assertEquals(750, s.waterMl)
        assertEquals(2500, s.waterGoalMl)
        assertEquals(2, s.streakDays)
    }
}
