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

/** One finished session: name, sets and duration; tap to see its stats, notes and sets. */
@Composable
fun SessionCard(
    session: com.example.glarmto.data.local.entity.WorkoutSessionEntity,
    sessionWorkouts: List<com.example.glarmto.data.local.entity.WorkoutEntity>,
    canDelete: Boolean,
    onDelete: (Int) -> Unit
) {

    var expanded by remember { mutableStateOf(false) }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        session.sessionName.ifBlank { stringResource(R.string.f_session, session.sessionId) },
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    val mm = session.durationSeconds / 60
                    val ss = session.durationSeconds % 60
                    Text(
                        stringResource(R.string.f_sets_duration_min_sec, sessionWorkouts.size, mm, ss),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 14.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (session.exhaustionLevel > 0) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            session.exhaustionLevel.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = stringResource(R.string.expand)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (session.notes.isNotBlank()) {
                        Text(
                            stringResource(R.string.notes),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            session.notes,
                            fontSize = 14.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                        Divider(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = 0.1f
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                stringResource(R.string.exhaustion),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Row {
                                (1..5).forEach { i ->
                                    Icon(
                                        Icons.Filled.Star,
                                        null,
                                        modifier = Modifier.size(12.dp),
                                        tint = if (i <= session.exhaustionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                        Column {
                            Text(
                                stringResource(R.string.satisfaction),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Row {
                                (1..5).forEach { i ->
                                    Icon(
                                        Icons.Filled.Star,
                                        null,
                                        modifier = Modifier.size(12.dp),
                                        tint = if (i <= session.satisfactionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }

                    Divider(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.1f
                        )
                    )

                    sessionWorkouts.forEach { workout ->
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
                                    workout.rpe?.let { pr -> " · RPE $pr" } ?: ""
                                Text(
                                    stringResource(R.string.f_kg_x_reps_3, workout.weight, workout.reps, rpeTxt),
                                    fontSize = 14.sp
                                )
                            }
                            if (canDelete) {
                                IconButton(onClick = {
                                    onDelete(workout.id)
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
                        if (workout != sessionWorkouts.last()) Divider(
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
