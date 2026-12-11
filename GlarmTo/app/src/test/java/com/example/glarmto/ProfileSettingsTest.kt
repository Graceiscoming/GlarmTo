package com.example.glarmto

import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.HealthCalculator
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Saving the Profile tab or the calorie goal must change only those columns: it used to write the
 * whole user row from a cached copy, which could undo XP earned in between, and every profile save
 * recalculated the calorie goal over one the user had typed in.
 */
class ProfileSettingsTest {

    private lateinit var dao: RecordingFakeGlarmToDao
    private lateinit var repo: GlarmToRepository

    private val stored = UserEntity(
        username = "testuser", password = "hash", age = 30, weight = 80.0, height = 180.0, isMale = true,
        workoutDays = 4, goal = "Maintain", dailyGoal = 2100, xp = 500, level = 5, dailyXPEarned = 40, lastXPDate = 99
    )

    @Before
    fun setup() {
        dao = RecordingFakeGlarmToDao()
        dao.mockUserFlow.value = stored
        repo = GlarmToRepository(dao, StaticFakeSessionManager())
    }

    private suspend fun save(
        age: Int = stored.age, weight: Double = stored.weight, height: Double = stored.height,
        isMale: Boolean = stored.isMale, workoutDays: Int = stored.workoutDays, goal: String = stored.goal,
        rest: Int = 120, water: Int = 2500
    ) = repo.saveProfileSettings(age, weight, height, isMale, rest, workoutDays, goal, 35, 40, 25, water)

    @Test
    fun `profile save keeps XP and password`() = runBlocking {
        assertTrue(save(weight = 78.0))

        val u = dao.mockUserFlow.value!!
        assertEquals(500L, u.xp)
        assertEquals(5, u.level)
        assertEquals(40L, u.dailyXPEarned)
        assertEquals(99L, u.lastXPDate)
        assertEquals("hash", u.password)
        assertNull(dao.lastUpdatedUser) // never rewrites the whole row
    }

    @Test
    fun `profile save writes every form field`() = runBlocking {
        save(weight = 78.0, rest = 90, water = 3000)

        val u = dao.mockUserFlow.value!!
        assertEquals(78.0, u.weight, 0.0)
        assertEquals(90, u.defaultRestSeconds)
        assertEquals(35, u.macroProteinPct)
        assertEquals(40, u.macroCarbPct)
        assertEquals(25, u.macroFatPct)
        assertEquals(3000, u.dailyWaterGoalMl)
    }

    @Test
    fun `hand-set calorie goal survives a save that does not touch TDEE inputs`() = runBlocking {
        repo.updateDailyGoal(1750)

        save(rest = 45, water = 3500)

        assertEquals(1750, dao.mockUserFlow.value!!.dailyGoal)
    }

    @Test
    fun `changing a TDEE input recalculates the calorie goal`() = runBlocking {
        repo.updateDailyGoal(1750)

        save(goal = "Cut")

        val expected = HealthCalculator.calculateTdee(30, 80.0, 180.0, true, 4, "Cut")
        assertEquals(expected, dao.mockUserFlow.value!!.dailyGoal)
    }

    @Test
    fun `goal edit changes only the goal`() = runBlocking {
        assertTrue(repo.updateDailyGoal(1800))

        assertEquals(stored.copy(dailyGoal = 1800), dao.mockUserFlow.value)
    }

    @Test
    fun `form values out of range are clamped`() = runBlocking {
        repo.saveProfileSettings(30, 80.0, 180.0, true, 60, 4, "Maintain", 150, -5, 30, 50)

        val u = dao.mockUserFlow.value!!
        assertEquals(100, u.macroProteinPct)
        assertEquals(0, u.macroCarbPct)
        assertEquals(500, u.dailyWaterGoalMl)
    }

    /** XP earned while the profile form is saved must not be lost, and the profile change must stick. */
    @Test
    fun `XP award and profile save at the same time both stick`() = runBlocking {
        // The profile save reads the row, then an XP award lands before its write.
        val racingDao = object : RecordingFakeGlarmToDao() {
            var injected = false
            override fun getUser(username: String): Flow<UserEntity?> = flow {
                val snapshot = mockUserFlow.value
                if (!injected) {
                    injected = true
                    mockUserFlow.value = snapshot!!.copy(xp = snapshot.xp + 10)
                }
                emit(snapshot)
            }
        }
        racingDao.mockUserFlow.value = stored
        GlarmToRepository(racingDao, StaticFakeSessionManager())
            .saveProfileSettings(30, 75.0, 180.0, true, 60, 4, "Maintain", 30, 40, 30, 2000)

        val u = racingDao.mockUserFlow.value!!
        assertEquals(510L, u.xp)
        assertEquals(75.0, u.weight, 0.0)
    }
}
