package com.example.glarmto.testsupport

import com.example.glarmto.data.local.dao.GlarmToDao
import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.preferences.SessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * In-memory DAO for JVM unit tests (no Room).
 */
open class RecordingFakeGlarmToDao : GlarmToDao {

    val mockUserFlow = MutableStateFlow<UserEntity?>(null)
    var lastUpdatedUser: UserEntity? = null
    val insertedUsers = mutableListOf<UserEntity>()
    val insertedWorkouts = mutableListOf<WorkoutEntity>()
    val insertedNutrition = mutableListOf<NutritionEntity>()
    val insertedSessions = mutableListOf<WorkoutSessionEntity>()
    val updatedSessions = mutableListOf<WorkoutSessionEntity>()
    val insertedRoutines = mutableListOf<RoutineEntity>()
    val insertedWater = mutableListOf<WaterEntity>()
    val passwordUpdates = mutableListOf<Pair<String, String>>()
    var nextSessionId: Long = 1L

    override fun getUser(username: String): Flow<UserEntity?> = mockUserFlow

    override fun findUserIgnoreCase(username: String): UserEntity? =
        (listOfNotNull(mockUserFlow.value) + insertedUsers).firstOrNull { it.username.equals(username, ignoreCase = true) }

    override fun insertUser(user: UserEntity): Long {
        insertedUsers.add(user)
        mockUserFlow.value = user
        return 1L
    }

    override fun updateUser(user: UserEntity): Int {
        lastUpdatedUser = user
        mockUserFlow.value = user
        return 1
    }

    override fun saveOnboardingProfile(
        username: String,
        age: Int,
        isMale: Boolean,
        weight: Double,
        height: Double,
        dailyGoal: Int,
        goal: String,
        workoutDays: Int
    ): Int {
        val current = mockUserFlow.value
        if (current == null || current.username != username) return 0
        // Same columns as the real query; everything else on the row is kept.
        mockUserFlow.value = current.copy(
            age = age, isMale = isMale, weight = weight, height = height,
            dailyGoal = dailyGoal, goal = goal, workoutDays = workoutDays, profileSetup = true
        )
        return 1
    }

    override fun updateProfileSettings(
        username: String,
        age: Int,
        weight: Double,
        height: Double,
        isMale: Boolean,
        dailyGoal: Int,
        restSeconds: Int,
        workoutDays: Int,
        goal: String,
        macroProteinPct: Int,
        macroCarbPct: Int,
        macroFatPct: Int,
        dailyWaterGoalMl: Int
    ): Int = updateRow(username) {
        it.copy(
            age = age, weight = weight, height = height, isMale = isMale, dailyGoal = dailyGoal,
            defaultRestSeconds = restSeconds, workoutDays = workoutDays, goal = goal,
            macroProteinPct = macroProteinPct, macroCarbPct = macroCarbPct, macroFatPct = macroFatPct,
            dailyWaterGoalMl = dailyWaterGoalMl
        )
    }

    override fun updateDailyGoal(username: String, dailyGoal: Int): Int =
        updateRow(username) { it.copy(dailyGoal = dailyGoal) }

    override fun updateXp(username: String, xp: Long, level: Int, dailyXPEarned: Long, lastXPDate: Long): Int =
        updateRow(username) { it.copy(xp = xp, level = level, dailyXPEarned = dailyXPEarned, lastXPDate = lastXPDate) }

    /** Column-level updates: change the stored row in place, like the real SQL `UPDATE ... WHERE username`. */
    private fun updateRow(username: String, change: (UserEntity) -> UserEntity): Int {
        val current = mockUserFlow.value
        if (current == null || current.username != username) return 0
        mockUserFlow.value = change(current)
        return 1
    }

    override fun deleteAllWorkoutsForUser(username: String): Int = removeFor(insertedWorkouts) { it.username == username }
    override fun deleteAllSessionsForUser(username: String): Int = removeFor(insertedSessions) { it.username == username }
    override fun deleteAllNutritionForUser(username: String): Int = removeFor(insertedNutrition) { it.username == username }
    override fun deleteAllWaterForUser(username: String): Int = removeFor(insertedWater) { it.username == username }
    override fun deleteAllRoutinesForUser(username: String): Int = removeFor(insertedRoutines) { it.username == username }
    override fun deleteUser(username: String): Int {
        val removed = removeFor(insertedUsers) { it.username == username }
        if (mockUserFlow.value?.username == username) { mockUserFlow.value = null; return removed + 1 }
        return removed
    }

    private fun <T> removeFor(list: MutableList<T>, match: (T) -> Boolean): Int {
        val before = list.size
        list.removeAll(match)
        return before - list.size
    }

    override fun updatePassword(username: String, password: String): Int {
        passwordUpdates.add(username to password)
        val current = mockUserFlow.value
        if (current != null && current.username == username) {
            mockUserFlow.value = current.copy(password = password) // only the password changes
        }
        return 1
    }

    override fun getWorkoutsForDate(startOfDay: Long, endOfDay: Long, username: String) =
        flowOf(insertedWorkouts.filter { it.username == username && it.dateInMillis in startOfDay..endOfDay })

    override fun insertWorkout(workout: WorkoutEntity): Long {
        val id = insertedWorkouts.size + 1
        insertedWorkouts.add(workout.copy(id = id))
        return id.toLong()
    }

    override fun deleteWorkout(id: Int): Int {
        val before = insertedWorkouts.size
        insertedWorkouts.removeAll { it.id == id }
        return if (insertedWorkouts.size < before) 1 else 0
    }

    override fun getLatestWorkoutByName(username: String, name: String): WorkoutEntity? =
        insertedWorkouts
            .filter { it.username == username && it.exerciseName == name }
            .maxByOrNull { it.id }

    override fun insertWorkoutSession(session: WorkoutSessionEntity): Long {
        insertedSessions.add(session)
        return nextSessionId++
    }

    override fun updateWorkoutSession(session: WorkoutSessionEntity): Int {
        updatedSessions.add(session)
        return 1
    }

    override fun getWorkoutSessionsForDate(startOfDay: Long, endOfDay: Long, username: String) =
        flowOf(
            insertedSessions.filter {
                it.username == username && it.dateInMillis in startOfDay..endOfDay
            }
        )

    /** What [getUnfinishedSessions] returns; tests fill it in. */
    val unfinishedSessions = mutableListOf<WorkoutSessionEntity>()

    override fun getUnfinishedSessions(username: String): List<WorkoutSessionEntity> =
        unfinishedSessions.filter { it.username == username && it.endTimeInMillis == null }
            .sortedByDescending { it.startTimeInMillis }

    override fun getLastSetTimeInSession(sessionId: Int): Long? =
        insertedWorkouts.filter { it.sessionId == sessionId && it.loggedAtMillis > 0 }.maxOfOrNull { it.loggedAtMillis }

    override fun getWorkoutsForSession(sessionId: Int, username: String) =
        flowOf(insertedWorkouts.filter { it.sessionId == sessionId && it.username == username })

    override fun getNutritionForDate(startOfDay: Long, endOfDay: Long, username: String) =
        flowOf(insertedNutrition.filter { it.username == username && it.dateInMillis in startOfDay..endOfDay })

    override fun insertNutrition(nutrition: NutritionEntity): Long {
        val id = insertedNutrition.size + 1
        insertedNutrition.add(nutrition.copy(id = id))
        return id.toLong()
    }

    override fun deleteNutrition(id: Int): Int {
        val before = insertedNutrition.size
        insertedNutrition.removeAll { it.id == id }
        return if (insertedNutrition.size < before) 1 else 0
    }

    override fun getAllSessionsForUser(username: String): List<WorkoutSessionEntity> =
        insertedSessions.filter { it.username == username }

    override fun getAllRoutinesForUser(username: String): List<RoutineEntity> =
        insertedRoutines.filter { it.username == username }

    override fun getRoutines(username: String) =
        flowOf(insertedRoutines.filter { it.username == username })

    override fun insertRoutine(routine: RoutineEntity): Long {
        val id = insertedRoutines.size + 1
        insertedRoutines.add(routine.copy(id = id))
        return id.toLong()
    }

    override fun deleteRoutine(id: Int): Int {
        val before = insertedRoutines.size
        insertedRoutines.removeAll { it.id == id }
        return if (insertedRoutines.size < before) 1 else 0
    }

    override fun getWaterForDate(startOfDay: Long, endOfDay: Long, username: String) =
        flowOf(insertedWater.filter { it.username == username && it.dateInMillis in startOfDay..endOfDay })

    override fun insertWater(water: WaterEntity): Long {
        val id = insertedWater.size + 1
        insertedWater.add(water.copy(id = id))
        return id.toLong()
    }

    override fun deleteWater(id: Int): Int {
        val before = insertedWater.size
        insertedWater.removeAll { it.id == id }
        return if (insertedWater.size < before) 1 else 0
    }

    override fun getWorkoutXp(id: Int): Int? = insertedWorkouts.find { it.id == id }?.xpAwarded

    override fun setWorkoutXp(id: Int, xp: Int): Int {
        val i = insertedWorkouts.indexOfFirst { it.id == id }
        if (i < 0) return 0
        insertedWorkouts[i] = insertedWorkouts[i].copy(xpAwarded = xp)
        return 1
    }

    override fun setWorkoutXpEarned(id: Int, xp: Int, dayStart: Long): Int {
        val i = insertedWorkouts.indexOfFirst { it.id == id }
        if (i < 0) return 0
        insertedWorkouts[i] = insertedWorkouts[i].copy(xpAwarded = xp, xpAwardedOn = dayStart)
        return 1
    }

    override fun getWorkoutXpDay(id: Int): Long? = insertedWorkouts.find { it.id == id }?.xpAwardedOn

    override fun setNutritionXpEarned(id: Int, xp: Int, dayStart: Long): Int {
        val i = insertedNutrition.indexOfFirst { it.id == id }
        if (i < 0) return 0
        insertedNutrition[i] = insertedNutrition[i].copy(xpAwarded = xp, xpAwardedOn = dayStart)
        return 1
    }

    override fun getNutritionXpDay(id: Int): Long? = insertedNutrition.find { it.id == id }?.xpAwardedOn

    override fun getNutritionXp(id: Int): Int? = insertedNutrition.find { it.id == id }?.xpAwarded

    override fun setNutritionXp(id: Int, xp: Int): Int {
        val i = insertedNutrition.indexOfFirst { it.id == id }
        if (i < 0) return 0
        insertedNutrition[i] = insertedNutrition[i].copy(xpAwarded = xp)
        return 1
    }

    override fun getAllWorkoutsForUser(username: String): List<WorkoutEntity> =
        insertedWorkouts.filter { it.username == username }

    override fun getAllNutritionForUser(username: String): List<NutritionEntity> =
        insertedNutrition.filter { it.username == username }

    override fun getAllWaterForUser(username: String): List<WaterEntity> =
        insertedWater.filter { it.username == username }

    override fun getWorkoutsBetween(username: String, start: Long, end: Long): List<WorkoutEntity> =
        insertedWorkouts.filter { it.username == username && it.dateInMillis in start..end }

    override fun getNutritionBetween(username: String, start: Long, end: Long): List<NutritionEntity> =
        insertedNutrition.filter { it.username == username && it.dateInMillis in start..end }
}

/** Fixed logged-in user for XP / day-range tests. */
class StaticFakeSessionManager : SessionManager(null) {
    override fun loginUser(username: String) {}
    override fun logoutUser() {}
    override fun getCurrentUser(): String? = "testuser"
    override fun isProfileSetup(): Boolean = true
    override fun setProfileSetup(setup: Boolean) {}
}

/** Mutable session for login / isolation tests. */
class MutableFakeSessionManager : SessionManager(null) {
    private var username: String? = null
    private val profileSetupByUser = mutableMapOf<String, Boolean>()

    override fun loginUser(username: String) {
        this.username = username
    }

    override fun getCurrentUser(): String? = username

    override fun setProfileSetup(setup: Boolean) {
        val u = username ?: return
        profileSetupByUser[u] = setup
    }

    override fun isProfileSetup(): Boolean {
        val u = username ?: return false
        return profileSetupByUser[u] ?: false
    }

    override fun logoutUser() {
        username = null
    }
}
