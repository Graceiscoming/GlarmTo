package com.example.glarmto

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.util.GlarmToExport
import com.example.glarmto.data.util.PasswordHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlarmToExportTest {

    @Test
    fun `toJson contains version username and arrays`() {
        val user = UserEntity(username = "u1", dailyGoal = 2000)
        val w = WorkoutEntity(
            id = 1,
            exerciseName = "Bench",
            weight = 60.0,
            reps = 8,
            dateInMillis = 100L,
            username = "u1",
            sessionId = null,
            rpe = 8
        )
        val json = GlarmToExport.toJson("u1", user, listOf(w), emptyList(), emptyList())
        assertTrue(json.contains("\"exportVersion\": 2"))
        assertTrue(json.contains("\"username\": \"u1\""))
        assertTrue(json.contains("\"exerciseName\": \"Bench\""))
        assertTrue(json.contains("\"rpe\": 8"))
        assertTrue(json.contains("\"workouts\": ["))
    }

    @Test
    fun `toCsv contains header and rows`() {
        val csv = GlarmToExport.toCsv(
            workouts = listOf(
                WorkoutEntity(1, "S", 50.0, 10, 1L, "u", null, 7)
            ),
            nutrition = listOf(NutritionEntity(1, "Rice", 300, 2L, "u")),
            water = listOf(WaterEntity(1, "u", 3L, 250))
        )
        assertTrue(csv.contains("# GlarmTo export"))
        assertTrue(csv.contains("workout,"))
        assertTrue(csv.contains("nutrition,"))
        assertTrue(csv.contains("water,"))
        assertTrue(csv.contains("S;50.0;10"))
    }

    @Test
    fun `toCsv quotes nutrition food names containing commas and quotes`() {
        val csv = GlarmToExport.toCsv(
            workouts = emptyList(),
            nutrition = listOf(NutritionEntity(1, "Rice, \"fried\"", 300, 2L, "u")),
            water = emptyList()
        )
        assertTrue(csv.contains("nutrition,1,u,2,\"Rice, \"\"fried\"\";300;0;0;0\""))
    }

    @Test
    fun `toCsv quotes usernames containing commas in water rows`() {
        val csv = GlarmToExport.toCsv(
            workouts = emptyList(),
            nutrition = emptyList(),
            water = listOf(WaterEntity(1, "a,b", 3L, 250))
        )
        assertTrue(csv.contains("water,1,\"a,b\",3,250"))
    }

    @Test
    fun `toCsv escapes semicolons in names so extras keep their fields`() {
        val csv = GlarmToExport.toCsv(
            workouts = emptyList(),
            nutrition = listOf(NutritionEntity(1, "Rice; egg", 300, 2L, "u", protein = 10, carbs = 60, fat = 5)),
            water = emptyList()
        )
        assertTrue(csv, csv.contains("nutrition,1,u,2,Rice\\; egg;300;10;60;5"))
    }

    @Test
    fun `toJson v2 has profile, xp, sessions, routines and macros`() {
        val user = UserEntity(username = "u1", age = 30, weight = 70.0, xp = 1234, level = 5, goal = "Bulk")
        val json = GlarmToExport.toJson(
            "u1", user, emptyList(),
            listOf(NutritionEntity(1, "Egg", 80, 2L, "u1", protein = 6, carbs = 1, fat = 5)),
            emptyList(),
            sessions = listOf(com.example.glarmto.data.local.entity.WorkoutSessionEntity(sessionId = 3, startTimeInMillis = 10, dateInMillis = 0, username = "u1", sessionName = "Legs")),
            routines = listOf(com.example.glarmto.data.local.entity.RoutineEntity(id = 4, username = "u1", routineName = "Push", exercises = "Bench|Dips"))
        )
        listOf("\"age\": 30", "\"xp\": 1234", "\"level\": 5", "\"goal\": \"Bulk\"", "\"protein\": 6",
            "\"sessionName\": \"Legs\"", "\"endTimeInMillis\": null", "\"exercises\": [\"Bench\", \"Dips\"]"
        ).forEach { assertTrue(it, json.contains(it)) }
    }

    @Test
    fun `toJson never includes the password or its hash`() {
        val user = UserEntity(username = "u1", password = PasswordHasher.hash("topsecret", iterations = 2))

        val json = GlarmToExport.toJson("u1", user, emptyList(), emptyList(), emptyList())

        assertFalse(json.contains("topsecret"))
        assertFalse(json.contains("pbkdf2"))
        assertFalse(json.lowercase().contains("password"))
    }
}
