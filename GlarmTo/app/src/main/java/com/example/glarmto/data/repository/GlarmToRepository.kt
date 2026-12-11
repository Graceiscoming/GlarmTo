package com.example.glarmto.data.repository

import com.example.glarmto.data.local.dao.GlarmToDao
import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.util.GlarmToExport
import com.example.glarmto.data.util.LevelMath
import com.example.glarmto.data.util.PasswordHasher
import com.example.glarmto.data.preferences.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.data.util.GlarmToImport
import com.example.glarmto.data.util.HealthCalculator
import com.example.glarmto.data.util.SetTime
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar

data class PeriodTrainingStats(val totalVolume: Double, val totalSets: Int)

/**
 * The Single Source of Truth for the GlarmTo application.
 * 
 * This Repository pattern implementation manages data operations between the 
 * local Room database ([GlarmToDao]) and the application's ViewModels.
 * It encapsulates all complex business logic related to XP calculation, 
 * level progression, streaks, and data export.
 */
class GlarmToRepository(
    private val dao: GlarmToDao,
    private val sessionManager: SessionManager,
    private val passwordIterations: Int = PasswordHasher.DEFAULT_ITERATIONS
) {

    companion object {
        /** Midnight of the day before [dayStart], stepping by calendar day so clock changes can't break it. */
        private fun previousDayStart(dayStart: Long): Long =
            Calendar.getInstance().apply { timeInMillis = dayStart; add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        /** An unfinished session younger than this is picked up again; older ones are closed. */
        const val RESUME_SESSION_WITHIN_MS = 12L * 60 * 60 * 1000
        /** Shortest password a new account may use. Older accounts keep working with what they have. */
        const val MIN_PASSWORD_LENGTH = 6
        const val XP_PER_SET = 10
        const val XP_PER_MEAL = 5
        const val DAILY_XP_CAP = 300L
    }

    // awardXP/revokeXP read the user row, change it, and write it back. Without this, two calls at
    // the same time (e.g. two quick taps) both read the same XP and one of the awards is lost.
    private val xpMutex = Mutex()

    // Helper to get start and end of a specific day in millis
    fun getDayRange(calendar: Calendar): Pair<Long, Long> {
        val cal = calendar.clone() as Calendar
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis

        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val end = cal.timeInMillis
        return Pair(start, end)
    }

    // Helper to get start and end of a specific month in millis
    fun getMonthRange(calendar: Calendar): Pair<Long, Long> {
        val cal = calendar.clone() as Calendar
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis

        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val end = cal.timeInMillis
        return Pair(start, end)
    }

    // Workout Streams
    fun getTodayWorkouts(): Flow<List<WorkoutEntity>> {
        val (start, end) = getDayRange(Calendar.getInstance())
        return getWorkoutsForRange(start, end)
    }

    fun getWorkoutsForDay(dateMillis: Long): Flow<List<WorkoutEntity>> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val (start, end) = getDayRange(cal)
        return getWorkoutsForRange(start, end)
    }

    fun getWorkoutsForRange(start: Long, end: Long): Flow<List<WorkoutEntity>> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getWorkoutsForDate(start, end, username)
    }

    suspend fun getSmartSuggestion(exerciseName: String): WorkoutEntity? = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext null
        dao.getLatestWorkoutByName(username, exerciseName)
    }

    suspend fun getWorkoutsBetweenRange(start: Long, end: Long): List<WorkoutEntity> = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext emptyList()
        dao.getWorkoutsBetween(username, start, end)
    }

    suspend fun insertWorkout(workout: WorkoutEntity, awardXp: Boolean = true) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            val id = dao.insertWorkout(workout.copy(username = username, xpAwarded = 0, xpAwardedOn = 0)).toInt()
            if (awardXp) {
                val day = CalendarDayUtils.localTodayStartMillis()
                val earned = awardXP(XP_PER_SET)
                if (earned > 0) dao.setWorkoutXpEarned(id, earned, day)
            }
        }
    }

    /** Deletes a set and takes back exactly the XP that set earned (none if it earned nothing). */
    suspend fun deleteWorkout(id: Int) {
        withContext(Dispatchers.IO) {
            val earned = dao.getWorkoutXp(id) ?: 0
            val earnedOn = dao.getWorkoutXpDay(id) ?: 0L
            dao.deleteWorkout(id)
            if (earned > 0) revokeXP(earned, earnedOn)
        }
    }

    // Workout Session Streams
    suspend fun insertWorkoutSession(session: com.example.glarmto.data.local.entity.WorkoutSessionEntity): Long {
        val username = sessionManager.getCurrentUser() ?: return 0L
        return withContext(Dispatchers.IO) {
            dao.insertWorkoutSession(session.copy(username = username))
        }
    }

    suspend fun updateWorkoutSession(session: com.example.glarmto.data.local.entity.WorkoutSessionEntity) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            dao.updateWorkoutSession(session.copy(username = username))
        }
    }

    /**
     * Finds a session left unfinished (the app was closed or killed while training) and returns it so
     * the Workout screen can carry on with it. Only the newest one, and only if it started less than
     * [resumeWithinMillis] ago, is returned; every other unfinished session is closed, ending at its last
     * set (or its start when it has none) with the name it would get from the Finish dialog's default.
     */
    suspend fun resumeOrCloseUnfinishedSessions(
        now: Long = System.currentTimeMillis(),
        resumeWithinMillis: Long = RESUME_SESSION_WITHIN_MS,
        defaultName: (WorkoutSessionEntity) -> String = { "" }
    ): WorkoutSessionEntity? {
        val username = sessionManager.getCurrentUser() ?: return null
        return withContext(Dispatchers.IO) {
            val open = dao.getUnfinishedSessions(username)
            val resume = open.firstOrNull()?.takeIf { now - it.startTimeInMillis in 0..resumeWithinMillis }
            for (s in open) {
                if (s === resume) continue
                val end = maxOf(dao.getLastSetTimeInSession(s.sessionId) ?: s.startTimeInMillis, s.startTimeInMillis)
                dao.updateWorkoutSession(
                    s.copy(
                        endTimeInMillis = end,
                        durationSeconds = (end - s.startTimeInMillis) / 1000,
                        sessionName = s.sessionName.ifBlank { defaultName(s) }
                    )
                )
            }
            resume
        }
    }

    fun getWorkoutSessionsForDay(dateMillis: Long): Flow<List<com.example.glarmto.data.local.entity.WorkoutSessionEntity>> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val (start, end) = getDayRange(cal)
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getWorkoutSessionsForDate(start, end, username)
    }

    fun getWorkoutSessionsForRange(start: Long, end: Long): Flow<List<com.example.glarmto.data.local.entity.WorkoutSessionEntity>> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getWorkoutSessionsForDate(start, end, username)
    }

    fun getWorkoutsForSession(sessionId: Int): Flow<List<WorkoutEntity>> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getWorkoutsForSession(sessionId, username)
    }

    // Nutrition Streams
    fun getTodayNutrition(): Flow<List<NutritionEntity>> {
        val (start, end) = getDayRange(Calendar.getInstance())
        return getNutritionForRange(start, end)
    }

    fun getNutritionForDay(dateMillis: Long): Flow<List<NutritionEntity>> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val (start, end) = getDayRange(cal)
        return getNutritionForRange(start, end)
    }

    fun getNutritionForRange(start: Long, end: Long): Flow<List<NutritionEntity>> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getNutritionForDate(start, end, username)
    }

    suspend fun insertNutrition(nutrition: NutritionEntity, awardXp: Boolean = true) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            val id = dao.insertNutrition(nutrition.copy(username = username, xpAwarded = 0, xpAwardedOn = 0)).toInt()
            if (awardXp) {
                val day = CalendarDayUtils.localTodayStartMillis()
                val earned = awardXP(XP_PER_MEAL)
                if (earned > 0) dao.setNutritionXpEarned(id, earned, day)
            }
        }
    }

    fun getWaterForDay(dateMillis: Long): Flow<List<WaterEntity>> {
        val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
        val (start, end) = getDayRange(cal)
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getWaterForDate(start, end, username)
    }

    suspend fun insertWater(amountMl: Int, dateInMillis: Long) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            dao.insertWater(WaterEntity(username = username, dateInMillis = dateInMillis, amountMl = amountMl))
        }
    }

    suspend fun deleteWater(id: Int) {
        withContext(Dispatchers.IO) { dao.deleteWater(id) }
    }

    suspend fun exportUserDataJson(): String = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext ""
        val user = dao.getUser(username).firstOrNull()
        val workouts = dao.getAllWorkoutsForUser(username)
        val nutrition = dao.getAllNutritionForUser(username)
        val water = dao.getAllWaterForUser(username)
        val sessions = dao.getAllSessionsForUser(username)
        val routines = dao.getAllRoutinesForUser(username)
        GlarmToExport.toJson(username, user, workouts, nutrition, water, sessions, routines)
    }

    /** What the home-screen widget shows for today. */
    data class TodaySummary(
        val sets: Int, val caloriesEaten: Int, val calorieGoal: Int,
        val waterMl: Int, val waterGoalMl: Int, val streakDays: Int
    )

    /** Today's totals for the logged-in user, or null when nobody is logged in. */
    suspend fun getTodaySummary(): TodaySummary? = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext null
        val user = dao.getUser(username).firstOrNull() ?: return@withContext null
        val (start, end) = getDayRange(Calendar.getInstance())
        TodaySummary(
            sets = dao.getWorkoutsBetween(username, start, end).size,
            caloriesEaten = dao.getNutritionBetween(username, start, end).sumOf { it.calories },
            calorieGoal = user.dailyGoal,
            waterMl = dao.getWaterForDate(start, end, username).firstOrNull().orEmpty().sumOf { it.amountMl },
            waterGoalMl = user.dailyWaterGoalMl,
            streakDays = getTrainingStreakDays()
        )
    }

    /** How many rows an import added (rows already in the app are skipped, not counted). */
    data class ImportSummary(val workouts: Int, val meals: Int, val water: Int, val sessions: Int, val routines: Int)

    /**
     * Adds the rows of a JSON export ([GlarmToExport.toJson]) to the logged-in user. Rows that are
     * already there (same day and values) are skipped, so importing the same file twice adds nothing.
     * Imported rows earn no XP; the total XP becomes the file's if that is higher. The profile from the
     * file replaces the current one. Throws [IllegalArgumentException] for a file that is not an export.
     */
    suspend fun importUserData(json: String): ImportSummary = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext ImportSummary(0, 0, 0, 0, 0)
        val backup = GlarmToImport.parse(json)

        // Sessions first, so sets can point at their new session ids.
        val existingSessions = dao.getAllSessionsForUser(username)
        val sessionIdMap = HashMap<Int, Int>()
        var sessionsAdded = 0
        backup.sessions.forEach { s ->
            val same = existingSessions.firstOrNull { it.startTimeInMillis == s.startTimeInMillis && it.sessionName == s.sessionName }
            sessionIdMap[s.sessionId] = same?.sessionId ?: run {
                sessionsAdded++
                dao.insertWorkoutSession(s.copy(sessionId = 0, username = username)).toInt()
            }
        }

        val workoutKeys = dao.getAllWorkoutsForUser(username)
            .map { listOf(it.exerciseName, it.weight, it.reps, it.dateInMillis, it.loggedAtMillis) }.toMutableSet()
        var workoutsAdded = 0
        backup.workouts.forEach { w ->
            if (workoutKeys.add(listOf(w.exerciseName, w.weight, w.reps, w.dateInMillis, w.loggedAtMillis))) {
                dao.insertWorkout(w.copy(id = 0, username = username, sessionId = w.sessionId?.let { sessionIdMap[it] }, xpAwarded = 0, xpAwardedOn = 0))
                workoutsAdded++
            }
        }

        val mealKeys = dao.getAllNutritionForUser(username).map { listOf(it.foodName, it.calories, it.dateInMillis) }.toMutableSet()
        var mealsAdded = 0
        backup.nutrition.forEach { n ->
            if (mealKeys.add(listOf(n.foodName, n.calories, n.dateInMillis))) {
                dao.insertNutrition(n.copy(id = 0, username = username, xpAwarded = 0, xpAwardedOn = 0))
                mealsAdded++
            }
        }

        val waterKeys = dao.getAllWaterForUser(username).map { it.dateInMillis to it.amountMl }.toMutableSet()
        var waterAdded = 0
        backup.water.forEach { w ->
            if (waterKeys.add(w.dateInMillis to w.amountMl)) {
                dao.insertWater(w.copy(id = 0, username = username))
                waterAdded++
            }
        }

        val routineNames = dao.getAllRoutinesForUser(username).map { it.routineName to it.exercises }.toMutableSet()
        var routinesAdded = 0
        backup.routines.forEach { r ->
            if (routineNames.add(r.routineName to r.exercises)) {
                dao.insertRoutine(r.copy(id = 0, username = username))
                routinesAdded++
            }
        }

        backup.profile?.let { p ->
            dao.updateProfileSettings(
                username, p.age, p.weight, p.height, p.isMale, p.dailyGoal, p.defaultRestSeconds, p.workoutDays,
                p.goal, p.macroProteinPct, p.macroCarbPct, p.macroFatPct, p.dailyWaterGoalMl
            )
            xpMutex.withLock {
                val user = dao.getUser(username).firstOrNull()
                if (user != null && p.xp > user.xp) {
                    dao.updateXp(username, p.xp, LevelMath.levelForXp(p.xp), user.dailyXPEarned, user.lastXPDate)
                }
            }
        }

        ImportSummary(workoutsAdded, mealsAdded, waterAdded, sessionsAdded, routinesAdded)
    }

    suspend fun exportUserDataCsv(): String = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext ""
        val workouts = dao.getAllWorkoutsForUser(username)
        val nutrition = dao.getAllNutritionForUser(username)
        val water = dao.getAllWaterForUser(username)
        GlarmToExport.toCsv(workouts, nutrition, water)
    }

    suspend fun getPeriodTrainingStats(daysBackInclusive: Int): PeriodTrainingStats = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser()
            ?: return@withContext PeriodTrainingStats(0.0, 0)
        val endCal = Calendar.getInstance()
        val startCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(daysBackInclusive - 1)) }
        val start = getDayRange(startCal).first
        val end = getDayRange(endCal).second
        val list = dao.getWorkoutsBetween(username, start, end)
        PeriodTrainingStats(
            totalVolume = list.sumOf { it.weight * it.reps },
            totalSets = list.size
        )
    }

    suspend fun getTrainingStreakDays(): Int = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext 0
        val todayCal = Calendar.getInstance()
        val todayStart = getDayRange(todayCal).first
        val pastCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -400) }
        val rangeStart = getDayRange(pastCal).first
        val rangeEnd = getDayRange(todayCal).second
        val workouts = dao.getWorkoutsBetween(username, rangeStart, rangeEnd)
        val dayStarts = workouts.map { w ->
            CalendarDayUtils.normalizeToLocalDayStart(w.dateInMillis)
        }.toSet()
        var cursor = todayStart
        if (!dayStarts.contains(cursor)) {
            cursor = previousDayStart(cursor)
            if (!dayStarts.contains(cursor)) return@withContext 0
        }
        var streak = 0
        while (dayStarts.contains(cursor)) {
            streak++
            cursor = previousDayStart(cursor)
        }
        streak
    }

    suspend fun copyWorkoutsFromPreviousDay(targetDayMillis: Long, sessionId: Int?) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            val prevCal = Calendar.getInstance().apply {
                timeInMillis = targetDayMillis
                add(Calendar.DAY_OF_YEAR, -1)
            }
            val (s, e) = getDayRange(prevCal)
            val list = dao.getWorkoutsBetween(username, s, e)
            val loggedAt = SetTime.loggedAtFor(targetDayMillis)
            for (w in list) {
                dao.insertWorkout(
                    w.copy(
                        id = 0,
                        dateInMillis = targetDayMillis,
                        sessionId = sessionId,
                        username = username,
                        xpAwarded = 0, // copying earns no XP, so deleting a copy must not take any back
                        xpAwardedOn = 0,
                        loggedAtMillis = loggedAt
                    )
                )
            }
        }
    }

    suspend fun copyNutritionFromPreviousDay(targetDayMillis: Long) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            val prevCal = Calendar.getInstance().apply {
                timeInMillis = targetDayMillis
                add(Calendar.DAY_OF_YEAR, -1)
            }
            val (s, e) = getDayRange(prevCal)
            val list = dao.getNutritionBetween(username, s, e)
            for (n in list) {
                dao.insertNutrition(
                    n.copy(id = 0, dateInMillis = targetDayMillis, username = username, xpAwarded = 0, xpAwardedOn = 0)
                )
            }
        }
    }

    /** Deletes a meal and takes back exactly the XP it earned (none if it earned nothing). */
    suspend fun deleteNutrition(id: Int) {
        withContext(Dispatchers.IO) {
            val earned = dao.getNutritionXp(id) ?: 0
            val earnedOn = dao.getNutritionXpDay(id) ?: 0L
            dao.deleteNutrition(id)
            if (earned > 0) revokeXP(earned, earnedOn)
        }
    }

    // Routine Streams
    fun getRoutines(): Flow<List<RoutineEntity>> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getRoutines(username)
    }

    suspend fun insertRoutine(routine: RoutineEntity) {
        val username = sessionManager.getCurrentUser() ?: return
        withContext(Dispatchers.IO) {
            dao.insertRoutine(routine.copy(username = username))
        }
    }

    suspend fun deleteRoutine(id: Int) {
        withContext(Dispatchers.IO) {
            dao.deleteRoutine(id)
        }
    }
    
    // User functions
    /**
     * Creates an account. The name is trimmed, and a name that differs from an existing one only by
     * upper/lower case ("grace" vs "Grace") counts as taken. Passwords shorter than [MIN_PASSWORD_LENGTH]
     * are refused (the screen checks this first and says so).
     */
    suspend fun register(username: String, password: String): Boolean {
        val name = username.trim()
        if (name.isEmpty() || password.length < MIN_PASSWORD_LENGTH) return false
        return withContext(Dispatchers.IO) {
            val user = dao.getUser(name).firstOrNull() ?: dao.findUserIgnoreCase(name)
            if (user != null) {
                false // User already exists
            } else {
                val newUser = UserEntity(username = name, password = PasswordHasher.hash(password, passwordIterations))
                // The insert ignores an existing username, which also catches two quick taps on Register.
                if (dao.insertUser(newUser) == -1L) {
                    false
                } else {
                    sessionManager.loginUser(name)
                    sessionManager.setProfileSetup(false)
                    true
                }
            }
        }
    }

    /**
     * Checks the password and logs in. Passwords are stored hashed ([PasswordHasher]). Two older
     * formats are still accepted and upgraded to a hash on the first successful login:
     *  - plaintext passwords saved by earlier versions;
     *  - accounts from before passwords existed (empty stored password): the first non-empty
     *    password used becomes the account's password, instead of any password working forever.
     */
    suspend fun login(username: String, password: String): Boolean {
        val typed = username.trim()
        return withContext(Dispatchers.IO) {
            // Exact name first; otherwise the same name typed in different case logs into that account.
            val user = dao.getUser(typed).firstOrNull()?.takeIf { it.username == typed }
                ?: dao.findUserIgnoreCase(typed)
                ?: return@withContext false
            val username = user.username
            val stored = user.password
            val accepted = when {
                PasswordHasher.isHashed(stored) -> {
                    val match = PasswordHasher.verify(password, stored)
                    if (match && PasswordHasher.needsRehash(stored, passwordIterations)) storeHash(username, password)
                    match
                }
                stored.isEmpty() -> {
                    if (password.isEmpty()) {
                        false
                    } else {
                        storeHash(username, password)
                        true
                    }
                }
                else -> {
                    val match = PasswordHasher.constantTimeEquals(stored, password)
                    if (match) storeHash(username, password)
                    match
                }
            }
            if (accepted) {
                sessionManager.loginUser(username)
                sessionManager.setProfileSetup(user.profileSetup)
            }
            accepted
        }
    }

    enum class AccountResult { OK, WRONG_PASSWORD, TOO_SHORT, NOT_LOGGED_IN }

    /** True when [typed] is the account's password (hashed, or an older plaintext one). */
    private fun passwordMatches(stored: String, typed: String): Boolean = when {
        PasswordHasher.isHashed(stored) -> PasswordHasher.verify(typed, stored)
        stored.isEmpty() -> false
        else -> PasswordHasher.constantTimeEquals(stored, typed)
    }

    /**
     * Changes the logged-in user's password after checking the current one. An account that never had a
     * password (empty, from very old versions) can set one without a current password.
     */
    suspend fun changePassword(currentPassword: String, newPassword: String): AccountResult = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext AccountResult.NOT_LOGGED_IN
        val user = dao.getUser(username).firstOrNull() ?: return@withContext AccountResult.NOT_LOGGED_IN
        if (user.password.isNotEmpty() && !passwordMatches(user.password, currentPassword)) {
            return@withContext AccountResult.WRONG_PASSWORD
        }
        if (newPassword.length < MIN_PASSWORD_LENGTH) return@withContext AccountResult.TOO_SHORT
        storeHash(username, newPassword)
        AccountResult.OK
    }

    /**
     * Deletes the logged-in user and everything they logged (sets, sessions, meals, water, routines),
     * after checking the password, then logs out. Other accounts on the device are not touched.
     */
    suspend fun deleteAccount(password: String): AccountResult = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext AccountResult.NOT_LOGGED_IN
        val user = dao.getUser(username).firstOrNull() ?: return@withContext AccountResult.NOT_LOGGED_IN
        if (user.password.isNotEmpty() && !passwordMatches(user.password, password)) {
            return@withContext AccountResult.WRONG_PASSWORD
        }
        dao.deleteAllWorkoutsForUser(username)
        dao.deleteAllSessionsForUser(username)
        dao.deleteAllNutritionForUser(username)
        dao.deleteAllWaterForUser(username)
        dao.deleteAllRoutinesForUser(username)
        dao.deleteUser(username)
        sessionManager.logoutUser()
        AccountResult.OK
    }

    private fun storeHash(username: String, password: String) {
        dao.updatePassword(username, PasswordHasher.hash(password, passwordIterations))
    }

    fun getUserFlow(): Flow<UserEntity?> {
        val username = sessionManager.getCurrentUser() ?: return emptyFlow()
        return dao.getUser(username)
    }

    suspend fun updateUser(user: UserEntity) {
        withContext(Dispatchers.IO) {
            dao.updateUser(user)
            sessionManager.setProfileSetup(user.profileSetup)
        }
    }
    
    /**
     * Saves the onboarding answers for the logged-in user and marks the profile as set up.
     * Only the profile columns change: the password and everything else on the row stay as they are.
     * Returns false when no user is logged in or the row does not exist.
     */
    suspend fun saveOnboardingProfile(
        age: Int,
        isMale: Boolean,
        weight: Double,
        height: Double,
        dailyGoal: Int,
        goal: String,
        workoutDays: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext false
        val updated = dao.saveOnboardingProfile(username, age, isMale, weight, height, dailyGoal, goal, workoutDays)
        if (updated > 0) sessionManager.setProfileSetup(true)
        updated > 0
    }

    /**
     * Saves the Profile tab form, changing only its own columns (XP and the password are kept).
     * The calorie goal is recalculated only when an input to the TDEE formula changed, so a goal the
     * user typed in on the Nutrition screen survives saving unrelated settings such as rest time.
     * Returns false when no user is logged in or the row does not exist.
     */
    suspend fun saveProfileSettings(
        age: Int,
        weight: Double,
        height: Double,
        isMale: Boolean,
        restSeconds: Int,
        workoutDays: Int,
        goal: String,
        macroProteinPct: Int,
        macroCarbPct: Int,
        macroFatPct: Int,
        dailyWaterGoalMl: Int
    ): Boolean = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext false
        val user = dao.getUser(username).firstOrNull() ?: return@withContext false
        val tdeeInputsChanged = user.age != age || user.weight != weight || user.height != height ||
            user.isMale != isMale || user.workoutDays != workoutDays || user.goal != goal
        val dailyGoal = if (tdeeInputsChanged) {
            HealthCalculator.calculateTdee(age, weight, height, isMale, workoutDays, goal)
        } else {
            user.dailyGoal
        }
        dao.updateProfileSettings(
            username, age, weight, height, isMale, dailyGoal, restSeconds, workoutDays, goal,
            macroProteinPct.coerceIn(0, 100), macroCarbPct.coerceIn(0, 100), macroFatPct.coerceIn(0, 100),
            dailyWaterGoalMl.coerceIn(500, 10000)
        ) > 0
    }

    /** Changes only the daily calorie goal of the logged-in user. */
    suspend fun updateDailyGoal(dailyGoal: Int): Boolean = withContext(Dispatchers.IO) {
        val username = sessionManager.getCurrentUser() ?: return@withContext false
        dao.updateDailyGoal(username, dailyGoal) > 0
    }

    fun logout() {
        sessionManager.clearRestTimer()
        sessionManager.logoutUser()
    }

    /** See [SessionManager.saveRestTimer]. */
    fun saveRestTimer(endsAtMillis: Long, totalSeconds: Int) = sessionManager.saveRestTimer(endsAtMillis, totalSeconds)
    fun clearRestTimer() = sessionManager.clearRestTimer()
    fun getRestTimer(): Pair<Long, Int>? = sessionManager.getRestTimer()
    
    fun getCurrentUser() = sessionManager.getCurrentUser()
    fun isProfileSetup() = sessionManager.isProfileSetup()

    fun getTotalXPThreshold(level: Int): Long = LevelMath.totalXpThreshold(level)

    fun getXPRequiredForNextLevel(currentLevel: Int): Long = LevelMath.xpRequiredForNextLevel(currentLevel)

    /**
     * Adds XP, capped at [DAILY_XP_CAP] per day.
     * @return how much XP was actually added (0 when the daily cap is already reached).
     */
    suspend fun awardXP(amount: Int): Int = xpMutex.withLock {
        val username = sessionManager.getCurrentUser() ?: return@withLock 0
        val user = dao.getUser(username).firstOrNull() ?: return@withLock 0

        val today = CalendarDayUtils.localTodayStartMillis()

        val currentDailyXP = if (user.lastXPDate < today) 0L else user.dailyXPEarned

        val xpToAward = if (currentDailyXP + amount > DAILY_XP_CAP) {
            (DAILY_XP_CAP - currentDailyXP).coerceAtLeast(0).toInt()
        } else {
            amount
        }

        if (xpToAward <= 0) return@withLock 0

        val newTotalXP = user.xp + xpToAward
        val newDailyXP = currentDailyXP + xpToAward

        dao.updateXp(username, newTotalXP, LevelMath.levelForXp(newTotalXP), newDailyXP, today)
        xpToAward
    }

    /**
     * Mirrors [awardXP] when removing a set (10) or meal (5). Total XP never below 0.
     *
     * Today's quota (dailyXPEarned) is given back only for XP that was earned today: [earnedOnDay] is the
     * midnight of the day the removed row earned it. Deleting an older row (or one whose day is unknown, 0)
     * takes the XP back but frees no quota, so it can't be used to earn past the daily cap.
     * Leave [earnedOnDay] null to give back the quota whenever XP was earned today (the old behaviour).
     */
    suspend fun revokeXP(amount: Int, earnedOnDay: Long? = null) = xpMutex.withLock {
        val username = sessionManager.getCurrentUser() ?: return@withLock
        val user = dao.getUser(username).firstOrNull() ?: return@withLock

        val startOfToday = CalendarDayUtils.localTodayStartMillis()

        val newTotalXP = (user.xp - amount.toLong()).coerceAtLeast(0L)

        val earnedToday = earnedOnDay == null || earnedOnDay == startOfToday
        val newDailyXP = if (user.lastXPDate >= startOfToday && earnedToday) {
            (user.dailyXPEarned - amount).coerceAtLeast(0L)
        } else {
            user.dailyXPEarned
        }

        dao.updateXp(username, newTotalXP, LevelMath.levelForXp(newTotalXP), newDailyXP, user.lastXPDate)
    }
}
