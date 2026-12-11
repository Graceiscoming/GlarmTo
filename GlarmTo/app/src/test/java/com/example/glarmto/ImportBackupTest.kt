package com.example.glarmto

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.GlarmToExport
import com.example.glarmto.data.util.GlarmToImport
import com.example.glarmto.data.util.MiniJson
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportBackupTest {

    private val user = UserEntity(username = "old", age = 31, weight = 72.5, height = 175.0, xp = 900, goal = "Bulk", macroProteinPct = 35)
    private val session = WorkoutSessionEntity(sessionId = 7, startTimeInMillis = 1_000, endTimeInMillis = 5_000, dateInMillis = 0, username = "old", sessionName = "Legs, \"heavy\"")
    private val set = WorkoutEntity(id = 3, exerciseName = "Squat", weight = 100.0, reps = 5, dateInMillis = 0, username = "old", sessionId = 7, rpe = 8, loggedAtMillis = 2_000)
    private val meal = NutritionEntity(id = 4, foodName = "ข้าวมันไก่; egg", calories = 600, dateInMillis = 0, username = "old", protein = 30, carbs = 70, fat = 20)

    private fun exportText() = GlarmToExport.toJson(
        "old", user, listOf(set), listOf(meal), listOf(WaterEntity(1, "old", 0, 250)), listOf(session),
        listOf(RoutineEntity(id = 2, username = "old", routineName = "Push", exercises = "Bench|Dips"))
    )

    @Test
    fun `mini json reads nested values, escapes and numbers`() {
        val v = MiniJson.parse("""{"a": [1, 2.5, -3e2, true, null], "s": "x\"y\\A\n"}""") as Map<*, *>
        assertEquals(listOf(1L, 2.5, -300.0, true, null), v["a"])
        assertEquals("x\"y\\A\n", v["s"])
    }

    @Test
    fun `an export reads back into the same rows`() {
        val b = GlarmToImport.parse(exportText())
        assertEquals("Squat", b.workouts.single().exerciseName)
        assertEquals(2_000, b.workouts.single().loggedAtMillis)
        assertEquals("ข้าวมันไก่; egg", b.nutrition.single().foodName)
        assertEquals(30, b.nutrition.single().protein)
        assertEquals("Legs, \"heavy\"", b.sessions.single().sessionName)
        assertEquals("Bench|Dips", b.routines.single().exercises)
        assertEquals(900L, b.profile!!.xp)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a file that is not an export is refused`() {
        GlarmToImport.parse("""{"hello": 1}""")
    }

    @Test
    fun `import adds rows to the current user, links sets to new sessions, and a second import adds nothing`() = runBlocking {
        val dao = RecordingFakeGlarmToDao()
        dao.mockUserFlow.value = UserEntity(username = "testuser", xp = 100)
        dao.nextSessionId = 40
        val repo = GlarmToRepository(dao, StaticFakeSessionManager())

        val first = repo.importUserData(exportText())
        assertEquals(GlarmToRepository.ImportSummary(1, 1, 1, 1, 1), first)

        val imported = dao.insertedWorkouts.single()
        assertEquals("testuser", imported.username)
        assertEquals("set points at the new session id", 40, imported.sessionId)
        assertEquals("imported sets earn no XP", 0, imported.xpAwarded)
        assertEquals("XP raised to the file's", 900L, dao.mockUserFlow.value!!.xp)
        assertEquals(31, dao.mockUserFlow.value!!.age)

        val second = repo.importUserData(exportText())
        assertEquals(GlarmToRepository.ImportSummary(0, 0, 0, 0, 0), second)
        assertTrue(dao.insertedWorkouts.size == 1 && dao.insertedNutrition.size == 1)
    }
}
