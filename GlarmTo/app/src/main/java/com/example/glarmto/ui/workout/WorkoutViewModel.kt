package com.example.glarmto.ui.workout

import com.example.glarmto.data.util.AppTexts
import com.example.glarmto.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.AiGeneratorContext
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.data.util.ExerciseHistoryStats
import com.example.glarmto.data.util.ExerciseLibrary
import com.example.glarmto.data.util.RecoveryCalculator
import com.example.glarmto.data.util.SetTime
import com.example.glarmto.data.util.performedAtMillis
import com.example.glarmto.data.util.TodayTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

class WorkoutViewModel(
    private val repository: GlarmToRepository,
    private val texts: AppTexts,
    /** Wall clock, replaceable in tests. */
    private val clock: () -> Long = System::currentTimeMillis,
    // Kept last so existing callers can still pass it as a trailing lambda.
    todayProvider: () -> Long = CalendarDayUtils::localTodayStartMillis
) : ViewModel() {

    // "Today" must follow the calendar, not the moment this ViewModel was created.
    private val dayTracker = TodayTracker(todayProvider)

    private var stopwatchJob: Job? = null

    private val _isWorkingOut = MutableStateFlow(false)
    val isWorkingOut: StateFlow<Boolean> = _isWorkingOut.asStateFlow()

    private val _workoutStartTime = MutableStateFlow(0L)
    val workoutStartTime: StateFlow<Long> = _workoutStartTime.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    private val _currentSessionId = MutableStateFlow<Int?>(null)
    val currentSessionId: StateFlow<Int?> = _currentSessionId.asStateFlow()

    /** Day the running session is filed under; stays put if the user browses other dates meanwhile. */
    private var sessionDateMillis = 0L

    private val _selectedDate = MutableStateFlow(dayTracker.today.value)
    val selectedDate: StateFlow<Long> = _selectedDate.asStateFlow()

    private val _smartSuggestion = MutableStateFlow<String?>(null)
    val smartSuggestion: StateFlow<String?> = _smartSuggestion.asStateFlow()

    fun fetchSmartSuggestion(exerciseName: String) {
        if (exerciseName.isBlank()) {
            _smartSuggestion.value = null
            return
        }
        viewModelScope.launch {
            val lastWorkout = repository.getSmartSuggestion(exerciseName.trim())
            if (lastWorkout == null) {
                _smartSuggestion.value = null
            } else {
                val weight = lastWorkout.weight
                val rpe = lastWorkout.rpe ?: 0
                val reps = lastWorkout.reps
                if (rpe in 1..7) {
                    _smartSuggestion.value = texts.get(R.string.f_sugg_try_heavier, weight + 2.5, weight, rpe)
                } else if (rpe in 8..9) {
                    _smartSuggestion.value = texts.get(R.string.f_sugg_more_reps, weight, reps + 1, rpe)
                } else if (rpe == 10) {
                    _smartSuggestion.value = texts.get(R.string.f_sugg_stay_or_drop, weight, (weight - 2.5).coerceAtLeast(0.0))
                } else {
                    _smartSuggestion.value = texts.get(R.string.f_sugg_beat_last, weight, reps)
                }
            }
        }
    }

    @kotlinx.coroutines.ExperimentalCoroutinesApi
    val workouts: StateFlow<List<WorkoutEntity>> = combine(_selectedDate, _currentSessionId) { date, sessionId -> 
            Pair(date, sessionId) 
        }
        .flatMapLatest { (date, sessionId) ->
            if (sessionId != null) {
                repository.getWorkoutsForSession(sessionId)
            } else {
                val cal = Calendar.getInstance().apply { timeInMillis = date }
                val (start, end) = repository.getDayRange(cal)
                repository.getWorkoutsForRange(start, end)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @kotlinx.coroutines.ExperimentalCoroutinesApi
    val sessionsForDate: StateFlow<List<WorkoutSessionEntity>> = _selectedDate
        .flatMapLatest { date ->
            repository.getWorkoutSessionsForDay(date)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customRoutines: StateFlow<List<RoutineEntity>> = repository.getRoutines()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val defaultRestTime: StateFlow<Int> = repository.getUserFlow()
        .map { it?.defaultRestSeconds ?: 60 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 60)

    val userFlow: StateFlow<UserEntity?> = repository.getUserFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @kotlinx.coroutines.ExperimentalCoroutinesApi
    val todayNutrition: StateFlow<List<NutritionEntity>> = dayTracker.today.flatMapLatest { repository.getNutritionForDay(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Call when the screen is shown again. If the day rolled over and the user was looking at "today",
     * the selected date moves to the new day; a day they picked themselves is kept.
     */
    fun refreshToday() {
        dayTracker.refreshAndFollow(_selectedDate)
    }

    /** From [androidx.compose.material3.DatePicker] (UTC day start). */
    fun setSelectedDateFromMaterialPicker(utcPickerMillis: Long) {
        _selectedDate.value = CalendarDayUtils.localDayStartFromMaterialPickerUtc(utcPickerMillis)
    }

    /** From "today" button or any local wall-clock instant. */
    fun setSelectedDateFromLocalInstant(wallMillis: Long) {
        _selectedDate.value = CalendarDayUtils.normalizeToLocalDayStart(wallMillis)
    }

    // ---- Rest timer ----
    // Lives here rather than in the screen so it keeps running when the user switches tabs or opens
    // the form tracker. It counts down to a wall-clock end time, so a paused coroutine can't make it drift.

    private val _restTimeSeconds = MutableStateFlow(0)
    /** Seconds left (0 when no rest is running). */
    val restTimeSeconds: StateFlow<Int> = _restTimeSeconds.asStateFlow()

    private val _isTimerRunning = MutableStateFlow(false)
    val isTimerRunning: StateFlow<Boolean> = _isTimerRunning.asStateFlow()

    private val _initialRestTime = MutableStateFlow(60)
    /** Length of the current rest, for the progress bar. */
    val initialRestTime: StateFlow<Int> = _initialRestTime.asStateFlow()

    private var restEndsAtMillis = 0L
    private var restTimerJob: Job? = null

    /** Starts (or restarts) a rest of [seconds]. */
    fun startRestTimer(seconds: Int) {
        if (seconds <= 0) {
            stopRestTimer()
            return
        }
        runRestTimer(endsAt = clock() + seconds * 1000L, totalSeconds = seconds)
    }

    /** Counts down to [endsAt]; also saved, so a rest survives the app being killed. */
    private fun runRestTimer(endsAt: Long, totalSeconds: Int) {
        _initialRestTime.value = totalSeconds
        restEndsAtMillis = endsAt
        repository.saveRestTimer(endsAt, totalSeconds)
        _restTimeSeconds.value = secondsLeft()
        _isTimerRunning.value = true
        restTimerJob?.cancel()
        restTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(250)
                val left = secondsLeft()
                _restTimeSeconds.value = left
                if (left <= 0) {
                    _isTimerRunning.value = false
                    repository.clearRestTimer()
                    break
                }
            }
        }
    }

    fun stopRestTimer() {
        restTimerJob?.cancel()
        restTimerJob = null
        _isTimerRunning.value = false
        _restTimeSeconds.value = 0
        repository.clearRestTimer()
    }

    /** Adds [seconds] to the running rest (and to its total length, for the progress bar). */
    fun addRestTime(seconds: Int) {
        if (!_isTimerRunning.value) return
        restEndsAtMillis += seconds * 1000L
        _initialRestTime.value += seconds
        repository.saveRestTimer(restEndsAtMillis, _initialRestTime.value)
        _restTimeSeconds.value = secondsLeft()
    }

    /** Takes [seconds] off the running rest, leaving at least one second. */
    fun cutRestTime(seconds: Int) {
        if (!_isTimerRunning.value) return
        restEndsAtMillis = maxOf(restEndsAtMillis - seconds * 1000L, clock() + 1000L)
        repository.saveRestTimer(restEndsAtMillis, _initialRestTime.value)
        _restTimeSeconds.value = secondsLeft()
    }

    private fun secondsLeft(): Int = ((restEndsAtMillis - clock() + 999) / 1000).toInt().coerceAtLeast(0)

    private fun startStopwatchTickerIfNeeded() {
        stopwatchJob?.cancel()
        stopwatchJob = viewModelScope.launch {
            while (isActive && _isWorkingOut.value && _workoutStartTime.value > 0) {
                _elapsedSeconds.value = (clock() - _workoutStartTime.value) / 1000
                delay(1000)
            }
        }
    }

    private val sessionRestore: Job = viewModelScope.launch { restoreUnfinishedSession() }

    init {
        // A rest that was still running when the app was closed or killed carries on where it should be.
        repository.getRestTimer()?.let { (endsAt, total) ->
            if (endsAt > clock()) runRestTimer(endsAt, total) else repository.clearRestTimer()
        }
    }

    /**
     * Picks up a session that was still running when the app was closed or killed (the session row
     * stays without an end time). Older leftovers are closed by the repository.
     */
    private suspend fun restoreUnfinishedSession() {
        val open = repository.resumeOrCloseUnfinishedSessions(
            now = clock(),
            defaultName = { defaultSessionName(it.dateInMillis) }
        ) ?: return
        if (_isWorkingOut.value) return // the user already started a new one
        sessionDateMillis = open.dateInMillis
        _selectedDate.value = open.dateInMillis
        _currentSessionId.value = open.sessionId
        _workoutStartTime.value = open.startTimeInMillis
        _elapsedSeconds.value = (clock() - open.startTimeInMillis) / 1000
        _isWorkingOut.value = true
        startStopwatchTickerIfNeeded()
    }

    private fun defaultSessionName(dayMillis: Long): String {
        val sdf = java.text.SimpleDateFormat("dd MMM", java.util.Locale.getDefault())
        return texts.get(R.string.f_default_session_name, sdf.format(java.util.Date(dayMillis)))
    }

    fun startWorkout() {
        viewModelScope.launch {
            sessionRestore.join() // never run alongside a session being restored
            if (_isWorkingOut.value) return@launch
            val now = clock()
            val session = WorkoutSessionEntity(
                startTimeInMillis = now,
                dateInMillis = _selectedDate.value
            )
            val id = repository.insertWorkoutSession(session).toInt()
            sessionDateMillis = _selectedDate.value
            _currentSessionId.value = id
            _workoutStartTime.value = now
            _elapsedSeconds.value = 0L
            _isWorkingOut.value = true
            startStopwatchTickerIfNeeded()
        }
    }

    fun endWorkout(
        name: String = "",
        notes: String = "",
        exhaustion: Int = 0,
        satisfaction: Int = 0
    ) {
        viewModelScope.launch {
            val sId = _currentSessionId.value ?: return@launch
            val now = clock()
            val duration = (now - _workoutStartTime.value) / 1000

            val finalName = if (name.isBlank()) defaultSessionName(sessionDateMillis) else name

            val session = WorkoutSessionEntity(
                sessionId = sId,
                startTimeInMillis = _workoutStartTime.value,
                endTimeInMillis = now,
                durationSeconds = duration,
                dateInMillis = sessionDateMillis,
                sessionName = finalName,
                notes = notes,
                exhaustionLevel = exhaustion,
                satisfactionLevel = satisfaction
            )
            repository.updateWorkoutSession(session)

            stopwatchJob?.cancel()
            stopwatchJob = null
            _isWorkingOut.value = false
            _currentSessionId.value = null
            _workoutStartTime.value = 0L
            _elapsedSeconds.value = 0L
            stopRestTimer()
        }
    }

    override fun onCleared() {
        stopwatchJob?.cancel()
        restTimerJob?.cancel()
        super.onCleared()
    }

    fun addWorkout(exerciseName: String, weight: Double, reps: Int, rpe: Int? = null) {
        viewModelScope.launch {
            val workout = WorkoutEntity(
                exerciseName = exerciseName,
                weight = weight,
                reps = reps,
                dateInMillis = _selectedDate.value,
                sessionId = _currentSessionId.value,
                rpe = rpe?.coerceIn(1, 10),
                loggedAtMillis = SetTime.loggedAtFor(_selectedDate.value)
            )
            repository.insertWorkout(workout)
        }
    }

    fun copyWorkoutsFromYesterday() {
        viewModelScope.launch {
            repository.copyWorkoutsFromPreviousDay(_selectedDate.value, _currentSessionId.value)
        }
    }

    fun deleteWorkout(id: Int) {
        viewModelScope.launch {
            repository.deleteWorkout(id)
        }
    }

    /**
     * Recent history for the AI Workout Generator: muscle recovery, weekly muscle balance,
     * per-exercise progression/trend, and the user's actual pace (seconds/set, sets/exercise).
     */
    suspend fun getAiGeneratorContext(): AiGeneratorContext {
        val now = System.currentTimeMillis()
        val historyWindowStart = now - 90L * 24 * 60 * 60 * 1000 // 90 days covers recovery, weekly balance, and PR lookups
        val history = repository.getWorkoutsBetweenRange(historyWindowStart, now)

        val recoveryWindowStart = now - 72L * 60 * 60 * 1000
        val muscleRecovery = RecoveryCalculator.calculate(
            history.filter { it.performedAtMillis() >= recoveryWindowStart }, now
        )

        val weekWindowStart = now - 7L * 24 * 60 * 60 * 1000
        val weeklyMuscleSets = history
            .filter { it.performedAtMillis() >= weekWindowStart }
            .mapNotNull { ExerciseLibrary.classify(it.exerciseName) }
            .groupingBy { it }
            .eachCount()

        val exerciseHistory = history
            .groupBy { it.exerciseName }
            .mapValues { (_, sets) ->
                val sorted = sets.sortedWith(compareBy({ it.performedAtMillis() }, { it.id }))
                val last = sorted.last()
                ExerciseHistoryStats(
                    lastWeight = last.weight,
                    lastReps = last.reps,
                    maxWeight = sets.maxOf { it.weight },
                    lastPerformedMillis = last.performedAtMillis(),
                    recentSets = sorted.takeLast(6).map { it.weight to it.reps }
                )
            }

        // Learn actual pace from completed sessions in the same window, so time budgeting isn't
        // a one-size-fits-all guess.
        // firstOrNull: the repository returns an empty flow when nobody is logged in.
        val sessions = repository.getWorkoutSessionsForRange(historyWindowStart, now).firstOrNull() ?: emptyList()
        val setsPerSession = history.filter { it.sessionId != null }.groupBy { it.sessionId }
        val completedSessions = sessions.filter { it.durationSeconds > 0 }
        val totalSeconds = completedSessions.sumOf { it.durationSeconds }
        val totalSets = completedSessions.sumOf { setsPerSession[it.sessionId]?.size ?: 0 }
        val avgSecondsPerSet = if (totalSets > 0) totalSeconds.toDouble() / totalSets else null

        val perSessionSetsPerExercise = setsPerSession.values.mapNotNull { sets ->
            val distinctExercises = sets.map { it.exerciseName }.distinct().size
            if (distinctExercises == 0) null else sets.size.toDouble() / distinctExercises
        }
        val avgSetsPerExercise = if (perSessionSetsPerExercise.isNotEmpty()) perSessionSetsPerExercise.average() else null

        return AiGeneratorContext(
            muscleRecovery = muscleRecovery,
            exerciseHistory = exerciseHistory,
            weeklyMuscleSets = weeklyMuscleSets,
            avgSecondsPerSet = avgSecondsPerSet,
            avgSetsPerExercise = avgSetsPerExercise
        )
    }
}

class WorkoutViewModelFactory(
    private val repository: GlarmToRepository,
    private val texts: AppTexts
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WorkoutViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return WorkoutViewModel(repository, texts) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
