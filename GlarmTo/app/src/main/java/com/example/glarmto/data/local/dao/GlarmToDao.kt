package com.example.glarmto.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GlarmToDao {

    // User Queries
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertUser(user: UserEntity): Long

    @androidx.room.Update
    fun updateUser(user: UserEntity): Int

    /** Changes only the password column, so it can't overwrite XP or profile changes made at the same time. */
    @Query("UPDATE user_log SET password = :password WHERE username = :username")
    fun updatePassword(username: String, password: String): Int

    // Deleting an account: every row the user owns, then the user row itself.
    @Query("DELETE FROM workout_log WHERE username = :username")
    fun deleteAllWorkoutsForUser(username: String): Int

    @Query("DELETE FROM workout_sessions WHERE username = :username")
    fun deleteAllSessionsForUser(username: String): Int

    @Query("DELETE FROM nutrition_log WHERE username = :username")
    fun deleteAllNutritionForUser(username: String): Int

    @Query("DELETE FROM water_log WHERE username = :username")
    fun deleteAllWaterForUser(username: String): Int

    @Query("DELETE FROM routine_log WHERE username = :username")
    fun deleteAllRoutinesForUser(username: String): Int

    @Query("DELETE FROM user_log WHERE username = :username")
    fun deleteUser(username: String): Int

    /**
     * Saves the first-time profile from onboarding. Changes only these columns, so the password,
     * createdAt, XP and other settings already on the row are kept.
     */
    @Query(
        "UPDATE user_log SET age = :age, isMale = :isMale, weight = :weight, height = :height, " +
            "dailyGoal = :dailyGoal, goal = :goal, workoutDays = :workoutDays, profileSetup = 1 " +
            "WHERE username = :username"
    )
    fun saveOnboardingProfile(
        username: String,
        age: Int,
        isMale: Boolean,
        weight: Double,
        height: Double,
        dailyGoal: Int,
        goal: String,
        workoutDays: Int
    ): Int

    /** Saves the Profile tab form. Changes only these columns, so XP and the password are kept. */
    @Query(
        "UPDATE user_log SET age = :age, weight = :weight, height = :height, isMale = :isMale, " +
            "dailyGoal = :dailyGoal, defaultRestSeconds = :restSeconds, workoutDays = :workoutDays, goal = :goal, " +
            "macroProteinPct = :macroProteinPct, macroCarbPct = :macroCarbPct, macroFatPct = :macroFatPct, " +
            "dailyWaterGoalMl = :dailyWaterGoalMl WHERE username = :username"
    )
    fun updateProfileSettings(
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
    ): Int

    /** Changes only the daily calorie goal. */
    @Query("UPDATE user_log SET dailyGoal = :dailyGoal WHERE username = :username")
    fun updateDailyGoal(username: String, dailyGoal: Int): Int

    /** Changes only the XP columns, so a profile edit saved at the same time is not undone. */
    @Query(
        "UPDATE user_log SET xp = :xp, level = :level, dailyXPEarned = :dailyXPEarned, lastXPDate = :lastXPDate " +
            "WHERE username = :username"
    )
    fun updateXp(username: String, xp: Long, level: Int, dailyXPEarned: Long, lastXPDate: Long): Int

    @Query("SELECT * FROM user_log WHERE username = :username LIMIT 1")
    fun getUser(username: String): Flow<UserEntity?>

    /** The account whose name matches ignoring upper/lower case (A–Z), e.g. "grace" finds "Grace". */
    @Query("SELECT * FROM user_log WHERE username = :username COLLATE NOCASE LIMIT 1")
    fun findUserIgnoreCase(username: String): UserEntity?

    // Workout Queries
    @Query("SELECT * FROM workout_log WHERE dateInMillis >= :startOfDay AND dateInMillis <= :endOfDay AND username = :username ORDER BY id ASC")
    fun getWorkoutsForDate(startOfDay: Long, endOfDay: Long, username: String): Flow<List<WorkoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkout(workout: WorkoutEntity): Long

    @Query("DELETE FROM workout_log WHERE id = :id")
    fun deleteWorkout(id: Int): Int

    @Query("SELECT xpAwarded FROM workout_log WHERE id = :id")
    fun getWorkoutXp(id: Int): Int?

    @Query("UPDATE workout_log SET xpAwarded = :xp WHERE id = :id")
    fun setWorkoutXp(id: Int, xp: Int): Int

    /** Records the XP a set earned and the day ([dayStart]) it was earned. */
    @Query("UPDATE workout_log SET xpAwarded = :xp, xpAwardedOn = :dayStart WHERE id = :id")
    fun setWorkoutXpEarned(id: Int, xp: Int, dayStart: Long): Int

    @Query("SELECT xpAwardedOn FROM workout_log WHERE id = :id")
    fun getWorkoutXpDay(id: Int): Long?

    @Query("SELECT * FROM workout_log WHERE username = :username AND exerciseName = :name ORDER BY id DESC LIMIT 1")
    fun getLatestWorkoutByName(username: String, name: String): WorkoutEntity?

    // Workout Session Queries
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWorkoutSession(session: WorkoutSessionEntity): Long

    @androidx.room.Update
    fun updateWorkoutSession(session: WorkoutSessionEntity): Int

    @Query("SELECT * FROM workout_sessions WHERE dateInMillis >= :startOfDay AND dateInMillis <= :endOfDay AND username = :username ORDER BY startTimeInMillis DESC")
    fun getWorkoutSessionsForDate(startOfDay: Long, endOfDay: Long, username: String): Flow<List<WorkoutSessionEntity>>

    /** Sessions that were started but never finished (newest first), e.g. because the app was closed. */
    @Query("SELECT * FROM workout_sessions WHERE username = :username AND endTimeInMillis IS NULL ORDER BY startTimeInMillis DESC")
    fun getUnfinishedSessions(username: String): List<WorkoutSessionEntity>

    /** Time of the last set in a session, or null when it has none with a known time. */
    @Query("SELECT MAX(loggedAtMillis) FROM workout_log WHERE sessionId = :sessionId AND loggedAtMillis > 0")
    fun getLastSetTimeInSession(sessionId: Int): Long?

    @Query("SELECT * FROM workout_log WHERE sessionId = :sessionId AND username = :username ORDER BY id ASC")
    fun getWorkoutsForSession(sessionId: Int, username: String): Flow<List<WorkoutEntity>>

    // Nutrition Queries
    @Query("SELECT * FROM nutrition_log WHERE dateInMillis >= :startOfDay AND dateInMillis <= :endOfDay AND username = :username ORDER BY id ASC")
    fun getNutritionForDate(startOfDay: Long, endOfDay: Long, username: String): Flow<List<NutritionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertNutrition(nutrition: NutritionEntity): Long

    @Query("DELETE FROM nutrition_log WHERE id = :id")
    fun deleteNutrition(id: Int): Int

    @Query("SELECT xpAwarded FROM nutrition_log WHERE id = :id")
    fun getNutritionXp(id: Int): Int?

    @Query("UPDATE nutrition_log SET xpAwarded = :xp WHERE id = :id")
    fun setNutritionXp(id: Int, xp: Int): Int

    /** Records the XP a meal earned and the day ([dayStart]) it was earned. */
    @Query("UPDATE nutrition_log SET xpAwarded = :xp, xpAwardedOn = :dayStart WHERE id = :id")
    fun setNutritionXpEarned(id: Int, xp: Int, dayStart: Long): Int

    @Query("SELECT xpAwardedOn FROM nutrition_log WHERE id = :id")
    fun getNutritionXpDay(id: Int): Long?

    // Routine Queries
    @Query("SELECT * FROM routine_log WHERE username = :username ORDER BY id ASC")
    fun getRoutines(username: String): Flow<List<RoutineEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRoutine(routine: RoutineEntity): Long

    @Query("DELETE FROM routine_log WHERE id = :id")
    fun deleteRoutine(id: Int): Int

    // Water
    @Query("SELECT * FROM water_log WHERE dateInMillis >= :startOfDay AND dateInMillis <= :endOfDay AND username = :username ORDER BY id ASC")
    fun getWaterForDate(startOfDay: Long, endOfDay: Long, username: String): Flow<List<WaterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertWater(water: WaterEntity): Long

    @Query("DELETE FROM water_log WHERE id = :id")
    fun deleteWater(id: Int): Int

    // One-shot reads (export / stats). Blocking List queries — call only from Dispatchers.IO
    // (Room+KSP can emit invalid Java for suspend DAO methods alongside other overloads.)
    @Query("SELECT * FROM workout_log WHERE username = :username ORDER BY dateInMillis ASC, id ASC")
    fun getAllWorkoutsForUser(username: String): List<WorkoutEntity>

    @Query("SELECT * FROM nutrition_log WHERE username = :username ORDER BY dateInMillis ASC, id ASC")
    fun getAllNutritionForUser(username: String): List<NutritionEntity>

    @Query("SELECT * FROM water_log WHERE username = :username ORDER BY dateInMillis ASC, id ASC")
    fun getAllWaterForUser(username: String): List<WaterEntity>

    @Query("SELECT * FROM workout_sessions WHERE username = :username ORDER BY startTimeInMillis ASC, sessionId ASC")
    fun getAllSessionsForUser(username: String): List<WorkoutSessionEntity>

    @Query("SELECT * FROM routine_log WHERE username = :username ORDER BY id ASC")
    fun getAllRoutinesForUser(username: String): List<RoutineEntity>

    @Query(
        "SELECT * FROM workout_log WHERE username = :username AND dateInMillis >= :start AND dateInMillis <= :end ORDER BY id ASC"
    )
    fun getWorkoutsBetween(username: String, start: Long, end: Long): List<WorkoutEntity>

    @Query(
        "SELECT * FROM nutrition_log WHERE username = :username AND dateInMillis >= :start AND dateInMillis <= :end ORDER BY id ASC"
    )
    fun getNutritionBetween(username: String, start: Long, end: Long): List<NutritionEntity>
}
