package com.example.glarmto.ui.workout

import com.example.glarmto.data.util.OneRepMax
import com.example.glarmto.data.util.SessionGrouping
import androidx.compose.ui.platform.LocalConfiguration
import com.example.glarmto.data.util.ResourceTexts
import com.example.glarmto.R
import com.example.glarmto.ui.util.findActivity
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import android.content.Intent
import android.speech.RecognizerIntent
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glarmto.GlarmToApplication
import com.example.glarmto.ui.util.OnResume
import com.example.glarmto.data.util.CalorieBurnModel
import com.example.glarmto.data.util.ExercisePresets
import com.example.glarmto.data.util.NetworkUtil
import com.example.glarmto.ui.theme.GlarmToTheme
import com.example.glarmto.ui.workout.AiPoseTrackerScreen
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.emitter.Emitter
import java.util.concurrent.TimeUnit
import java.text.SimpleDateFormat
import java.util.Calendar
import com.example.glarmto.data.util.CalendarDayUtils
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen() {
    val context = LocalContext.current
    val speechLanguageTag = LocalConfiguration.current.locales[0].toLanguageTag()
    val application = context.applicationContext as GlarmToApplication
    val viewModel: WorkoutViewModel = viewModel(
        factory = WorkoutViewModelFactory(application.repository, ResourceTexts(application))
    )

    OnResume { viewModel.refreshToday() }

    val workouts by viewModel.workouts.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val smartSuggestion by viewModel.smartSuggestion.collectAsState()
    val customRoutines by viewModel.customRoutines.collectAsState()
    val defaultRestTime by viewModel.defaultRestTime.collectAsState()
    val isWorkingOut by viewModel.isWorkingOut.collectAsState()
    val elapsedSeconds by viewModel.elapsedSeconds.collectAsState()
    val user by viewModel.userFlow.collectAsState()
    val nutrition by viewModel.todayNutrition.collectAsState()
    val sessions by viewModel.sessionsForDate.collectAsState()

    var exerciseName by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    var rpe by remember { mutableStateOf("") }

    LaunchedEffect(exerciseName) {
        viewModel.fetchSmartSuggestion(exerciseName)
    }

    var routineQueue by remember { mutableStateOf(listOf<String>()) }
    var showRoutineDialog by remember { mutableStateOf(false) }
    var showAiGeneratorSheet by remember { mutableStateOf(false) }
    var showAiPoseTracker by remember { mutableStateOf(false) }
    var showNoInternetDialog by remember { mutableStateOf(false) }

    if (showNoInternetDialog) {
        AlertDialog(
            onDismissRequest = { showNoInternetDialog = false },
            title = { Text(stringResource(R.string.no_internet_connection), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.please_connect_to_the_internet_to_use_this)) },
            confirmButton = {
                TextButton(onClick = { showNoInternetDialog = false }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    if (showAiPoseTracker) {
        AiPoseTrackerScreen(onClose = { showAiPoseTracker = false })
        return // Take over the entire screen while tracking
    }

    // Rest timer state lives in the ViewModel so it survives tab switches and the form tracker.
    val restTimeSeconds by viewModel.restTimeSeconds.collectAsState()
    val initialRestTime by viewModel.initialRestTime.collectAsState()
    val isTimerRunning by viewModel.isTimerRunning.collectAsState()

    // Finish Workout Dialog State
    var showFinishDialog by remember { mutableStateOf(false) }

    var isPipMode by remember { mutableStateOf(false) }
    
    DisposableEffect(context, isTimerRunning) {
        val activity = context.findActivity() as? com.example.glarmto.MainActivity
        
        val pipListener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { info ->
            isPipMode = info.isInPictureInPictureMode
        }
        
        val leaveHintCallback = {
            if (isTimerRunning && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val params = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(3, 2))
                    .build()
                activity?.enterPictureInPictureMode(params)
            }
        }
        
        activity?.addOnPictureInPictureModeChangedListener(pipListener)
        activity?.onUserLeaveHintCallback = leaveHintCallback
        
        onDispose {
            activity?.removeOnPictureInPictureModeChangedListener(pipListener)
            if (activity?.onUserLeaveHintCallback == leaveHintCallback) {
                activity.onUserLeaveHintCallback = null
            }
        }
    }

    if (isPipMode) {
        PipRestTimer(restTimeSeconds)
        return
    }

    // Same window as every other screen: today and the 7 days before (CalendarDayUtils.editableLocalRange).
    val isWorkoutDateValid = remember(selectedDate) {
        CalendarDayUtils.isEditableDay(selectedDate)
    }

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedDate,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                CalendarDayUtils.isNotFutureDay(CalendarDayUtils.localDayStartFromMaterialPickerUtc(utcTimeMillis))
        }
    )

    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    var isShowingConfetti by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: ""
            val parsed = parseVoiceCommand(spokenText)
            if (parsed != null) {
                exerciseName = parsed.first
                weight = parsed.second
                reps = parsed.third
                rpe = ""
                // Auto add set!
                viewModel.addWorkout(
                    exerciseName = exerciseName,
                    weight = weight.toDoubleOrNull() ?: 0.0,
                    reps = reps.toIntOrNull() ?: 0,
                    rpe = null
                )
                viewModel.startRestTimer(defaultRestTime)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            } else {
                exerciseName = spokenText // Fallback
            }
        }
    }

    if (showAiGeneratorSheet) {
        AiWorkoutGeneratorSheet(
            onDismissRequest = { showAiGeneratorSheet = false },
            onWorkoutGenerated = { generatedWorkout ->
                showAiGeneratorSheet = false
                val newQueue = mutableListOf<String>()
                generatedWorkout.exercises.forEach { ex ->
                    for (i in 0 until ex.targetSets) {
                        newQueue.add(ex.name)
                    }
                }
                routineQueue = newQueue
                viewModel.startWorkout()
                if (newQueue.isNotEmpty()) {
                    exerciseName = newQueue.first()
                    routineQueue = routineQueue.drop(1)
                }
            },
            fetchContext = { viewModel.getAiGeneratorContext() }
        )
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        viewModel.setSelectedDateFromMaterialPicker(it)
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.cancel)) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!isWorkingOut) {
                        val totalCal = nutrition.sumOf { it.calories }
                        val goalCal = user?.dailyGoal ?: 2500

                        Text(
                            stringResource(R.string.ready_to_crush_it),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    stringResource(R.string.daily_output_summary),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                Text(stringResource(R.string.f_target_calories_kcal, goalCal))
                                Text(stringResource(R.string.f_eaten_kcal, totalCal))
                                Text(
                                    stringResource(R.string.f_remaining_kcal, goalCal - totalCal),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.startWorkout() },
                                modifier = Modifier.weight(1f).height(64.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text(stringResource(R.string.start), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                // The generator runs fully on the device, so no internet check here.
                                onClick = { showAiGeneratorSheet = true },
                                modifier = Modifier.weight(1f).height(64.dp)
                            ) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.ai_workout), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        
                        OutlinedButton(
                            onClick = { showAiPoseTracker = true },
                            modifier = Modifier.fillMaxWidth().height(64.dp)
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ai_form_tracker_camera), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        }
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val mm = elapsedSeconds / 60
                                val ss = elapsedSeconds % 60
                                Text(
                                    String.format("⏱ %02d:%02d", mm, ss),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Button(
                                    onClick = {
                                        showFinishDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(stringResource(R.string.finish))
                                }
                            }
                        }
                    }

                    if (showFinishDialog) {
                        FinishWorkoutDialog(
                            elapsedSeconds = elapsedSeconds,
                            user = user,
                            onDismiss = { showFinishDialog = false },
                            onSave = { name, notes, exhaustion, satisfaction ->
                                viewModel.endWorkout(name = name, notes = notes, exhaustion = exhaustion, satisfaction = satisfaction)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showFinishDialog = false
                                isShowingConfetti = true
                            }
                        )
                    }

                    RestTimerCard(
                        visible = isTimerRunning && restTimeSeconds > 0,
                        restTimeSeconds = restTimeSeconds,
                        initialRestTime = initialRestTime,
                        onCut = { viewModel.cutRestTime(30) },
                        onAdd = { viewModel.addRestTime(30) },
                        onSkip = { viewModel.stopRestTimer() }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dateStr = SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(
                            Date(selectedDate)
                        )
                        Column {
                            Text(
                                stringResource(R.string.f_workout_on, dateStr),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (selectedDate < CalendarDayUtils.localTodayStartMillis() || selectedDate > System.currentTimeMillis()) {
                                TextButton(
                                    onClick = { viewModel.setSelectedDateFromLocalInstant(System.currentTimeMillis()) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(stringResource(R.string.go_to_today), fontSize = 14.sp)
                                }
                            }
                        }
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                Icons.Filled.CalendarMonth,
                                contentDescription = stringResource(R.string.change_date),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Add Data Form (Only show if date is valid)
                    if (isWorkoutDateValid && isWorkingOut) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.log_exercise), fontWeight = FontWeight.SemiBold)
                                IconButton(
                                    onClick = {
                                        if (NetworkUtil.isInternetAvailable(context)) {
                                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                                putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.voice_prompt))
                                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguageTag)
                                            }
                                            try {
                                                speechLauncher.launch(intent)
                                            } catch (e: Exception) {
                                                // Ignore if no speech recognition support
                                            }
                                        } else {
                                            showNoInternetDialog = true
                                        }
                                    },
                                    modifier = Modifier.padding(start = 4.dp).size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.voice_log), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            // The queue is also filled by the AI workout, so show Next even without saved routines.
                            if (customRoutines.isNotEmpty() || routineQueue.isNotEmpty()) {
                                TextButton(onClick = {
                                    if (routineQueue.isNotEmpty()) {
                                        exerciseName = routineQueue.first()
                                        routineQueue = routineQueue.drop(1)
                                    } else {
                                        showRoutineDialog = true
                                    }
                                }) {
                                    Icon(Icons.Filled.ListAlt, contentDescription = stringResource(R.string.load))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (routineQueue.isNotEmpty()) stringResource(R.string.f_next_routine_item, routineQueue.first(), routineQueue.size) else stringResource(R.string.load_routine))
                                }
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                var expanded by remember { mutableStateOf(false) }
                                val filteredExercises = ExercisePresets.allExercises.filter {
                                    it.contains(exerciseName, ignoreCase = true)
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = exerciseName,
                                        onValueChange = {
                                            exerciseName = it
                                            expanded =
                                                it.isNotBlank() && filteredExercises.isNotEmpty()
                                        },
                                        label = { Text(stringResource(R.string.exercise_name_e_g_bench_press)) },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    DropdownMenu(
                                        expanded = expanded,
                                        onDismissRequest = { expanded = false },
                                        modifier = Modifier.fillMaxWidth(0.9f),
                                        properties = androidx.compose.ui.window.PopupProperties(
                                            focusable = false
                                        )
                                    ) {
                                        filteredExercises.take(5).forEach { selection ->
                                            DropdownMenuItem(
                                                text = { Text(selection) },
                                                onClick = {
                                                    exerciseName = selection
                                                    expanded = false
                                                    focusManager.clearFocus()
                                                }
                                            )
                                        }
                                    }
                                }

                                if (!smartSuggestion.isNullOrEmpty()) {
                                    Text(
                                        text = smartSuggestion!!,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = weight,
                                        onValueChange = { weight = it },
                                        label = { Text(stringResource(R.string.weight_kg)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = reps,
                                        onValueChange = { reps = it },
                                        label = { Text(stringResource(R.string.reps)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = rpe,
                                    onValueChange = {
                                        rpe = it.filter { ch -> ch.isDigit() }.take(2)
                                    },
                                    label = { Text(stringResource(R.string.rpe_1_10_optional)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                val wInput = weight.trim().toDoubleOrNull() ?: 0.0
                                val rInput = reps.trim().toDoubleOrNull() ?: 0.0
                                if (wInput > 0 && rInput > 0) {
                                    val oneRm = OneRepMax.epley(wInput, rInput)
                                    Text(
                                        text = stringResource(R.string.f_estimated_1rm_kg, ((oneRm * 10.0).roundToInt() / 10.0)),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.align(Alignment.CenterHorizontally)
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = {
                                            val w = weight.trim().toDoubleOrNull() ?: 0.0
                                            val r = reps.trim().toIntOrNull() ?: 0

                                            if (exerciseName.isNotBlank() && w >= 0 && r > 0) {
                                                val rpeVal =
                                                    rpe.trim().toIntOrNull()?.coerceIn(1, 10)
                                                viewModel.addWorkout(
                                                    exerciseName.trim(),
                                                    w,
                                                    r,
                                                    rpeVal
                                                )
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                                // Start Rest Timer (using user's default)
                                                viewModel.startRestTimer(defaultRestTime)

                                                // Keep exercise name but clear weight/reps for next set
                                                weight = ""
                                                reps = ""
                                                rpe = ""
                                                focusManager.clearFocus()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Text(stringResource(R.string.add_set))
                                    }

                                    // Copy Previous Set
                                    FilledTonalButton(
                                        onClick = {
                                            if (workouts.isNotEmpty()) {
                                                val lastWorkout = workouts.last()
                                                exerciseName = lastWorkout.exerciseName
                                                weight = lastWorkout.weight.toString()
                                                reps = lastWorkout.reps.toString()
                                                rpe = lastWorkout.rpe?.toString() ?: ""
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = stringResource(R.string.copy),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.copy_last))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.copyWorkoutsFromYesterday() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.copy_all_sets_from_yesterday))
                                }
                            }
                        }
                    } else if (!isWorkoutDateValid) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                stringResource(R.string.editing_past_data_is_disabled_you_can_only_2),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                                fontSize = 14.sp
                            )
                        }
                    }

                    Divider()
                }
            }

            if (isWorkingOut) {
                item {
                    Text(stringResource(R.string.current_session_sets), fontWeight = FontWeight.SemiBold)
                }
                items(workouts) { workout ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    workout.exerciseName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                )
                                val w = workout.weight
                                val r = workout.reps
                                val rmText = if (w > 0 && r > 0) {
                                    val calcRm = OneRepMax.epley(w, r)
                                    stringResource(R.string.f_one_rm_suffix, ((calcRm * 10.0).roundToInt() / 10.0).toString())
                                } else ""
                                val rpeTxt = workout.rpe?.let { pr -> " · RPE $pr" } ?: ""
                                Text(
                                    stringResource(R.string.f_kg_x_reps_2, w, r, rmText, rpeTxt),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isWorkoutDateValid) {
                                IconButton(onClick = { viewModel.deleteWorkout(workout.id) }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val workoutsBySession = workouts.groupBy { it.sessionId }

                item {
                    Text(stringResource(R.string.logged_sessions), fontWeight = FontWeight.SemiBold)
                }
                // Show Sessions
                items(sessions) { session ->
                    SessionCard(
                        session = session,
                        sessionWorkouts = workoutsBySession[session.sessionId] ?: emptyList(),
                        canDelete = isWorkoutDateValid,
                        onDelete = { viewModel.deleteWorkout(it) }
                    )
                }

                // Show Uncategorized (any workouts whose sessionId was NOT in the sessions list)
                val unmatchedIds = SessionGrouping.unmatchedSessionIds(workoutsBySession.keys, sessions)
                if (unmatchedIds.isNotEmpty()) {
                    item {
                        var expanded by remember { mutableStateOf(false) }
                        val unmatchedWorkouts =
                            unmatchedIds.flatMap { workoutsBySession[it] ?: emptyList() }

                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            stringResource(R.string.uncategorized_sets),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        )
                                        Text(
                                            stringResource(R.string.f_sets, unmatchedWorkouts.size),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 14.sp
                                        )
                                    }
                                    Icon(
                                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = stringResource(R.string.expand)
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        unmatchedWorkouts.forEach { workout ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(
                                                        workout.exerciseName,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    val rpeTxt =
                                                        workout.rpe?.let { pr -> " · RPE $pr" }
                                                            ?: ""
                                                    Text(
                                                        stringResource(R.string.f_kg_x_reps_3, workout.weight, workout.reps, rpeTxt),
                                                        fontSize = 14.sp
                                                    )
                                                }
                                                if (isWorkoutDateValid) {
                                                    IconButton(onClick = {
                                                        viewModel.deleteWorkout(
                                                            workout.id
                                                        )
                                                    }) {
                                                        Icon(
                                                            Icons.Filled.Delete,
                                                            contentDescription = stringResource(R.string.delete),
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (workout != unmatchedWorkouts.last()) Divider(
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = 0.2f
                                                )
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRoutineDialog && customRoutines.isNotEmpty()) {
            RoutinePickerDialog(
                routines = customRoutines,
                onPick = { exercises ->
                    if (exercises.isNotEmpty()) {
                        exerciseName = exercises.first()
                        routineQueue = exercises.drop(1)
                    }
                    showRoutineDialog = false
                },
                onDismiss = { showRoutineDialog = false }
            )
        }

        if (isShowingConfetti) {
            ConfettiBurst(onDone = { isShowingConfetti = false })
        }
    }
}

