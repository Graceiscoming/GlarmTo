package com.example.glarmto.ui.history

import com.example.glarmto.data.util.SessionGrouping
import com.example.glarmto.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import com.example.glarmto.data.util.CalendarDayUtils
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.glarmto.GlarmToApplication
import com.example.glarmto.ui.util.OnResume
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
fun HistoryScreen(isMonthly: Boolean = false, onBack: () -> Unit) {
    val context = LocalContext.current
    val application = context.applicationContext as GlarmToApplication
    val viewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModelFactory(application, application.repository)
    )

    OnResume { viewModel.refreshToday() }

    LaunchedEffect(isMonthly) {
        viewModel.setViewMode(isMonthly)
    }

    val selectedDate by viewModel.selectedDate.collectAsState()
    val workouts by viewModel.workouts.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val nutrition by viewModel.nutrition.collectAsState()

    val workoutsBySession = workouts.groupBy { it.sessionId }

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedDate
    )

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        viewModel.setSelectedDate(it)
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (isMonthly) R.string.monthly_log_history else R.string.daily_log_history)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = stringResource(R.string.select_date))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val formatStr = if (isMonthly) "MMMM yyyy" else "EEEE, dd MMMM yyyy"
            val dateStr = SimpleDateFormat(formatStr, Locale.getDefault()).format(Date(selectedDate))
            Text(dateStr, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

            if (workouts.isEmpty() && nutrition.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_logs_for_this_date), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (workouts.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.workouts), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        
                        // Show Sessions
                        val groupedSessions = if (isMonthly) {
                            sessions.groupBy {
                                val cal = Calendar.getInstance().apply { timeInMillis = it.dateInMillis }
                                cal.apply {
                                    set(Calendar.HOUR_OF_DAY, 0)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            }.toSortedMap(compareByDescending { it })
                        } else {
                            mapOf(selectedDate to sessions)
                        }

                        groupedSessions.forEach { (dateMs, dailySessions) ->
                            if (isMonthly && dailySessions.isNotEmpty()) {
                                item(key = "date_header_sessions_$dateMs") {
                                    val dailyStr = SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date(dateMs))
                                    Text(dailyStr, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                }
                            }
                            items(dailySessions) { session ->
                                val sessionWorkouts = workoutsBySession[session.sessionId] ?: emptyList()
                                var expanded by remember { mutableStateOf(false) }
                                
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp).clickable { expanded = !expanded }, 
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(session.sessionName.ifBlank { stringResource(R.string.f_session, session.sessionId) }, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                                val mm = session.durationSeconds / 60
                                                val ss = session.durationSeconds % 60
                                                Text(stringResource(R.string.f_sets_duration_min_sec, sessionWorkouts.size, mm, ss), color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (session.exhaustionLevel > 0) {
                                                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                                    Text(session.exhaustionLevel.toString(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    Spacer(Modifier.width(4.dp))
                                                }
                                                Icon(
                                                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                                    contentDescription = stringResource(R.string.expand)
                                                )
                                            }
                                        }
                                        
                                        AnimatedVisibility(visible = expanded) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (session.notes.isNotBlank()) {
                                                    Text(stringResource(R.string.notes), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                    Text(session.notes, fontSize = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                                                    Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
                                                }

                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Column {
                                                        Text(stringResource(R.string.exhaustion), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                                                        Row { (1..5).forEach { i -> Icon(Icons.Filled.Star, null, modifier = Modifier.size(12.dp), tint = if (i <= session.exhaustionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) } }
                                                    }
                                                    Column {
                                                        Text(stringResource(R.string.satisfaction), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                                                        Row { (1..5).forEach { i -> Icon(Icons.Filled.Star, null, modifier = Modifier.size(12.dp), tint = if (i <= session.satisfactionLevel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) } }
                                                    }
                                                }
                                                
                                                Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))

                                                sessionWorkouts.forEach { workout ->
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Column {
                                                            Text(workout.exerciseName, fontWeight = FontWeight.SemiBold)
                                                            Text(stringResource(R.string.f_kg_x_reps, workout.weight, workout.reps), fontSize = 14.sp)
                                                        }
                                                        if (CalendarDayUtils.isEditableDay(workout.dateInMillis)) {
                                                            IconButton(onClick = { viewModel.deleteWorkout(workout.id) }) {
                                                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                                            }
                                                        }
                                                    }
                                                    if (workout != sessionWorkouts.last()) Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
                                                }
                                                Spacer(Modifier.height(8.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Show Uncategorized
                        val unmatchedIds = SessionGrouping.unmatchedSessionIds(workoutsBySession.keys, sessions)
                        if (unmatchedIds.isNotEmpty()) {
                            val allUnmatched = unmatchedIds.flatMap { workoutsBySession[it] ?: emptyList() }
                            val groupedUnmatched = if (isMonthly) {
                                allUnmatched.groupBy {
                                    val cal = Calendar.getInstance().apply { timeInMillis = it.dateInMillis }
                                    cal.apply {
                                        set(Calendar.HOUR_OF_DAY, 0)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }.timeInMillis
                                }.toSortedMap(compareByDescending { it })
                            } else {
                                mapOf(selectedDate to allUnmatched)
                            }

                            groupedUnmatched.forEach { (dateMs, dailyUnmatched) ->
                                if (dailyUnmatched.isNotEmpty()) {
                                    item {
                                        if (isMonthly) {
                                            val dailyStr = SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date(dateMs))
                                            Text(stringResource(R.string.f_uncategorized, dailyStr), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                        }
                                        var expanded by remember { mutableStateOf(false) }
                                        Card(
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(16.dp).clickable { expanded = !expanded }, 
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(stringResource(R.string.uncategorized_sets), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                                        Text(stringResource(R.string.f_sets, dailyUnmatched.size), color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                                                    }
                                                    Icon(
                                                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                                        contentDescription = stringResource(R.string.expand)
                                                    )
                                                }
                                                AnimatedVisibility(visible = expanded) {
                                                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        dailyUnmatched.forEach { workout ->
                                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                                Column {
                                                                    Text(workout.exerciseName, fontWeight = FontWeight.SemiBold)
                                                                    Text(stringResource(R.string.f_kg_x_reps, workout.weight, workout.reps), fontSize = 14.sp)
                                                                }
                                                                if (CalendarDayUtils.isEditableDay(workout.dateInMillis)) {
                                                                    IconButton(onClick = { viewModel.deleteWorkout(workout.id) }) {
                                                                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                                                    }
                                                                }
                                                            }
                                                            if (workout != dailyUnmatched.last()) Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
                                                        }
                                                        Spacer(Modifier.height(8.dp))
                                                    }
                                                }
                                            }
                                        }
                                    } // End item
                                } // End if (dailyUnmatched.isNotEmpty())
                            } // End groupedUnmatched.forEach
                        } // End if (unmatchedIds.isNotEmpty())
                    } // End if (workouts.isNotEmpty())

                    if (nutrition.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(16.dp))
                            Text(stringResource(R.string.nutrition), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        
                        val groupedNutrition = if (isMonthly) {
                            nutrition.groupBy {
                                val cal = Calendar.getInstance().apply { timeInMillis = it.dateInMillis }
                                cal.apply {
                                    set(Calendar.HOUR_OF_DAY, 0)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            }.toSortedMap(compareByDescending { it })
                        } else {
                            mapOf(selectedDate to nutrition)
                        }

                        groupedNutrition.forEach { (dateMs, dailyNutrition) ->
                            if (isMonthly && dailyNutrition.isNotEmpty()) {
                                item(key = "date_header_nutrition_$dateMs") {
                                    val dailyStr = SimpleDateFormat("EEEE, dd MMMM", Locale.getDefault()).format(Date(dateMs))
                                    Text(dailyStr, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                                }
                            }
                            items(dailyNutrition) { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Row(modifier = Modifier.padding(16.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.foodName, fontWeight = FontWeight.Bold)
                                            Text(stringResource(R.string.f_kcal, item.calories))
                                        }
                                    }
                                }
                            } // End items
                        } // End groupedNutrition.forEach
                    } // End if (nutrition.isNotEmpty())
                } // End LazyColumn
            } // End else branch
        } // End Column
    } // End Scaffold
} // End HistoryScreen
