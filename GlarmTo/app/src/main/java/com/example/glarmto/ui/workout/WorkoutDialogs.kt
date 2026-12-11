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

/**
 * The "Finish" dialog: name, notes, exhaustion and satisfaction for the session, plus the estimated
 * calories burned. Its fields start fresh each time it opens.
 */
@Composable
fun FinishWorkoutDialog(
    elapsedSeconds: Long,
    user: com.example.glarmto.data.local.entity.UserEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, notes: String, exhaustion: Int, satisfaction: Int) -> Unit
) {
    var finishSessionName by remember { mutableStateOf("") }
    var finishNotes by remember { mutableStateOf("") }
    var exhaustionLevel by remember { mutableStateOf(3) }
    var satisfactionLevel by remember { mutableStateOf(3) }

    val estimatedCalories = remember(elapsedSeconds, user) {
        user?.let { u ->
            CalorieBurnModel.estimateCaloriesBurned(
                isMale = u.isMale,
                age = u.age,
                heightCm = u.height,
                weightKg = u.weight,
                durationMinutes = elapsedSeconds / 60.0
            )
        } ?: 0
    }
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(stringResource(R.string.workout_summary), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (estimatedCalories > 0) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Text(
                            stringResource(R.string.f_ai_estimated_calories_burned_kcal, estimatedCalories),
                            modifier = Modifier.padding(12.dp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
                OutlinedTextField(
                    value = finishSessionName,
                    onValueChange = { finishSessionName = it },
                    label = { Text(stringResource(R.string.session_name_e_g_heavy_leg_day)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = finishNotes,
                    onValueChange = { finishNotes = it },
                    label = { Text(stringResource(R.string.notes_how_did_it_go)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                Text(stringResource(R.string.exhaustion_level), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { level ->
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (level <= exhaustionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(32.dp)
                                .clickable { exhaustionLevel = level }
                        )
                    }
                }

                Text(stringResource(R.string.satisfaction_level), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { level ->
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = if (level <= satisfactionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(32.dp)
                                .clickable { satisfactionLevel = level }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(finishSessionName, finishNotes, exhaustionLevel, satisfactionLevel)
            }) {
                Text(stringResource(R.string.save_finish))
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Lists the user's routines; picking one starts logging its exercises in order. */
@Composable
fun RoutinePickerDialog(
    routines: List<com.example.glarmto.data.local.entity.RoutineEntity>,
    onPick: (exercises: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(stringResource(R.string.select_a_routine)) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                items(routines) { routine ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                onPick(routine.exercises.split("|"))
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = routine.routineName,
                            modifier = Modifier.padding(16.dp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss() }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/** Two seconds of confetti after a workout is saved. */
@Composable
fun ConfettiBurst(onDone: () -> Unit) {
    val party = Party(
        speed = 0f,
        maxSpeed = 30f,
        damping = 0.9f,
        spread = 360,
        colors = listOf(0xfce18a, 0xff726d, 0xf4306d, 0xb48def),
        emitter = Emitter(duration = 100, TimeUnit.MILLISECONDS).max(100),
        position = nl.dionsegijn.konfetti.core.Position.Relative(0.5, 0.3)
    )
    KonfettiView(
        modifier = Modifier.fillMaxSize(),
        parties = listOf(party),
    )
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2000)
        onDone()
    }
}
