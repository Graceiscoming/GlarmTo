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

/** The rest countdown card: time left, a progress bar, and -30s / +30s / Skip. */
@Composable
fun RestTimerCard(
    visible: Boolean,
    restTimeSeconds: Int,
    initialRestTime: Int,
    onCut: () -> Unit,
    onAdd: () -> Unit,
    onSkip: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    // Rest Timer UI
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Timer, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.resting),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Spacer(Modifier.height(8.dp))

                val progress =
                    if (initialRestTime > 0) restTimeSeconds.toFloat() / initialRestTime.toFloat() else 0f
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth().height(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.f_seconds_short, restTimeSeconds),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            onCut()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }) {
                            Text(stringResource(R.string.n_30s))
                        }
                        TextButton(onClick = {
                            onAdd()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }) {
                            Text(stringResource(R.string.n_30s_2))
                        }
                        Button(
                            onClick = {
                                onSkip()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.skip))
                        }
                    }
                }
            }
        }
    }
}

/** Picture-in-picture view of the rest timer: just the time left. */
@Composable
fun PipRestTimer(restTimeSeconds: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xFF1E1E1E)),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Timer, contentDescription = null, tint = androidx.compose.ui.graphics.Color.LightGray)
            Text(
                text = String.format("%d:%02d", restTimeSeconds / 60, restTimeSeconds % 60),
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color.White
            )
        }
    }
}
