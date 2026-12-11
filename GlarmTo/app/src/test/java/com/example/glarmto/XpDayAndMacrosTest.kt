package com.example.glarmto

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * M1: deleting a row only gives back today's XP quota when that row earned its XP today.
 * M5: meals keep their protein / carbs / fat.
 */
class XpDayAndMacrosTest {

    private val today = CalendarDayUtils.localTodayStartMillis()
    private val yesterday = today - 24L * 60 * 60 * 1000

    private lateinit var dao: RecordingFakeGlarmToDao
    private lateinit var repo: GlarmToRepository

    @Before
    fun setup() {
        dao = RecordingFakeGlarmToDao()
        dao.mockUserFlow.value = UserEntity(username = "testuser", xp = 1000, dailyXPEarned = 300, lastXPDate = today)
        repo = GlarmToRepository(dao, StaticFakeSessionManager())
    }

    private fun set(xp: Int, earnedOn: Long) = WorkoutEntity(
        id = dao.insertedWorkouts.size + 1, exerciseName = "Squat", weight = 100.0, reps = 5,
        dateInMillis = earnedOn, username = "testuser", xpAwarded = xp, xpAwardedOn = earnedOn
    ).also { dao.insertedWorkouts += it }

    @Test
    fun `deleting a set that earned XP yesterday frees no quota today`() = runBlocking {
        val old = set(10, yesterday)

        repo.deleteWorkout(old.id)

        val u = dao.mockUserFlow.value!!
        assertEquals(990L, u.xp)
        assertEquals("today's cap stays used up", 300L, u.dailyXPEarned)
        assertEquals("no more XP today", 0, repo.awardXP(10))
    }

    @Test
    fun `deleting a set that earned XP today gives the quota back`() = runBlocking {
        val fresh = set(10, today)

        repo.deleteWorkout(fresh.id)

        assertEquals(290L, dao.mockUserFlow.value!!.dailyXPEarned)
    }

    @Test
    fun `rows from before the XP day was stored free no quota`() = runBlocking {
        val legacy = set(10, 0)

        repo.deleteWorkout(legacy.id)

        assertEquals(990L, dao.mockUserFlow.value!!.xp)
        assertEquals(300L, dao.mockUserFlow.value!!.dailyXPEarned)
    }

    @Test
    fun `new sets and meals record the day they earned XP`() = runBlocking {
        dao.mockUserFlow.value = UserEntity(username = "testuser")

        repo.insertWorkout(WorkoutEntity(exerciseName = "Row", weight = 50.0, reps = 10, dateInMillis = today))
        repo.insertNutrition(NutritionEntity(foodName = "Rice", calories = 300, dateInMillis = today + 2 * 24L * 60 * 60 * 1000))

        assertEquals(today, dao.insertedWorkouts.single().xpAwardedOn)
        assertEquals("a meal logged ahead still earned its XP today", today, dao.insertedNutrition.single().xpAwardedOn)
    }

    @Test
    fun `deleting a meal logged ahead today still gives back today's quota`() = runBlocking {
        dao.mockUserFlow.value = UserEntity(username = "testuser")
        repo.insertNutrition(NutritionEntity(foodName = "Rice", calories = 300, dateInMillis = today + 2 * 24L * 60 * 60 * 1000))

        repo.deleteNutrition(dao.insertedNutrition.single().id)

        assertEquals(0L, dao.mockUserFlow.value!!.dailyXPEarned)
    }

    @Test
    fun `meal macros are saved and copied with the meal`() = runBlocking {
        repo.insertNutrition(
            NutritionEntity(foodName = "Chicken rice", calories = 600, dateInMillis = yesterday, protein = 35, carbs = 70, fat = 18)
        )

        repo.copyNutritionFromPreviousDay(today)

        val copy = dao.insertedNutrition.last()
        assertEquals(today, copy.dateInMillis)
        assertEquals(35, copy.protein)
        assertEquals(70, copy.carbs)
        assertEquals(18, copy.fat)
        assertEquals("copies earn no XP", 0, copy.xpAwarded)
    }
}
