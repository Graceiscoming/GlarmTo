package com.example.glarmto.ui.workout

import com.example.glarmto.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.util.Log
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.glarmto.data.util.PoseAngleMath
import com.example.glarmto.data.util.FillCenterTransform
import com.example.glarmto.data.util.PoseExercise
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.example.glarmto.ui.camera.CameraSession

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun AiPoseTrackerScreen(onClose: () -> Unit) {
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Releases the camera, the pose detector and the analysis thread when this screen leaves.
    val cameraSession = remember { CameraSession() }
    DisposableEffect(cameraSession) { onDispose { cameraSession.close() } }

    var detectedPose by remember { mutableStateOf<Pose?>(null) }
    var transform by remember { mutableStateOf(FillCenterTransform.IDENTITY) }
    var feedbackRes by remember { mutableStateOf(R.string.pose_stand_in_front) }
    // Read through .value inside the camera callback, so picking another exercise takes effect at once.
    val exerciseState = remember { mutableStateOf(PoseExercise.SQUAT) }
    val counterState = remember { mutableStateOf(PoseExercise.SQUAT.newCounter()) }
    var reps by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    if (cameraPermissionState.status.isGranted) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }

                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        // The screen may have been closed before the camera provider was ready.
                        if (cameraSession.isClosed) return@addListener
                        val cameraProvider = cameraProviderFuture.get()

                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }

                        // Use Front Camera for Form Checking usually
                        val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        val options = PoseDetectorOptions.Builder()
                            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                            .build()
                        val poseDetector = cameraSession.own(PoseDetection.getClient(options))

                        imageAnalysis.setAnalyzer(cameraSession.analysisExecutor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (!cameraSession.isClosed && mediaImage != null) {
                                val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                
                                // Calculate scaling factors.
                                // We assume portrait orientation for the camera.
                                val isPortrait = imageProxy.imageInfo.rotationDegrees == 90 || imageProxy.imageInfo.rotationDegrees == 270
                                val imageWidth = if (isPortrait) imageProxy.height else imageProxy.width
                                val imageHeight = if (isPortrait) imageProxy.width else imageProxy.height
                                
                                // The listeners below run on the main thread (ML Kit's default), so Compose
                                // state is only written there, never from this camera thread.
                                poseDetector.process(image)
                                    .addOnSuccessListener(ContextCompat.getMainExecutor(ctx)) { pose ->
                                        transform = FillCenterTransform.of(imageWidth, imageHeight, previewView.width, previewView.height)
                                        detectedPose = pose

                                        // Feedback from whichever side the camera sees better.
                                        val exercise = exerciseState.value
                                        val leg = listOf(exercise.leftJoints, exercise.rightJoints).map { (h, k, a) ->
                                            Triple(pose.getPoseLandmark(h), pose.getPoseLandmark(k), pose.getPoseLandmark(a))
                                        }.maxByOrNull { (h, k, _) -> minOf(h?.inFrameLikelihood ?: 0f, k?.inFrameLikelihood ?: 0f) }
                                        val hip = leg?.first
                                        val knee = leg?.second
                                        val ankle = leg?.third

                                        if (hip != null && knee != null && ankle != null &&
                                            hip.inFrameLikelihood > 0.8f && knee.inFrameLikelihood > 0.8f) {

                                            val angle = PoseAngleMath.getAngle(hip, knee, ankle)
                                            reps = counterState.value.onAngle(angle)
                                            val legs = exercise == PoseExercise.SQUAT || exercise == PoseExercise.LUNGE
                                            feedbackRes = when (exercise.phase(angle)) {
                                                PoseExercise.Phase.BOTTOM -> if (legs) R.string.pose_good_depth else R.string.pose_rep_bottom
                                                PoseExercise.Phase.MIDDLE -> if (legs) R.string.pose_go_lower else R.string.pose_keep_going
                                                PoseExercise.Phase.TOP -> if (legs) R.string.pose_standing else R.string.pose_rep_top
                                            }
                                        } else {
                                            feedbackRes = R.string.pose_not_visible
                                        }
                                    }
                                    .addOnCompleteListener { imageProxy.close() }
                            } else {
                                imageProxy.close()
                            }
                        }

                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                imageAnalysis
                            )
                            val unbind = { cameraProvider.unbind(preview, imageAnalysis) }
                            if (!cameraSession.onUnbind(unbind)) unbind()
                        } catch (exc: Exception) {
                            Log.e("AiPoseTracker", "Use case binding failed", exc)
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            // Draw Skeleton
            detectedPose?.let { pose ->
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val getPoint = { type: Int ->
                        pose.getPoseLandmark(type)?.let {
                            // Because front camera is mirrored, we might need to flip X coordinates
                            val x = size.width - transform.x(it.position.x)
                            val y = transform.y(it.position.y)
                            Offset(x, y)
                        }
                    }

                    // Draw Left Arm
                    val lShoulder = getPoint(PoseLandmark.LEFT_SHOULDER)
                    val lElbow = getPoint(PoseLandmark.LEFT_ELBOW)
                    val lWrist = getPoint(PoseLandmark.LEFT_WRIST)
                    
                    if (lShoulder != null && lElbow != null) drawLine(Color.Green, lShoulder, lElbow, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (lElbow != null && lWrist != null) drawLine(Color.Green, lElbow, lWrist, strokeWidth = 8f, cap = StrokeCap.Round)

                    // Draw Right Arm
                    val rShoulder = getPoint(PoseLandmark.RIGHT_SHOULDER)
                    val rElbow = getPoint(PoseLandmark.RIGHT_ELBOW)
                    val rWrist = getPoint(PoseLandmark.RIGHT_WRIST)
                    
                    if (rShoulder != null && rElbow != null) drawLine(Color.Cyan, rShoulder, rElbow, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (rElbow != null && rWrist != null) drawLine(Color.Cyan, rElbow, rWrist, strokeWidth = 8f, cap = StrokeCap.Round)

                    // Draw Torso connection
                    if (lShoulder != null && rShoulder != null) drawLine(Color.White, lShoulder, rShoulder, strokeWidth = 8f, cap = StrokeCap.Round)

                    // Draw Left Leg
                    val lHip = getPoint(PoseLandmark.LEFT_HIP)
                    val lKnee = getPoint(PoseLandmark.LEFT_KNEE)
                    val lAnkle = getPoint(PoseLandmark.LEFT_ANKLE)
                    
                    if (lShoulder != null && lHip != null) drawLine(Color.White, lShoulder, lHip, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (lHip != null && lKnee != null) drawLine(Color.Red, lHip, lKnee, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (lKnee != null && lAnkle != null) drawLine(Color.Red, lKnee, lAnkle, strokeWidth = 8f, cap = StrokeCap.Round)

                    // Draw Right Leg
                    val rHip = getPoint(PoseLandmark.RIGHT_HIP)
                    val rKnee = getPoint(PoseLandmark.RIGHT_KNEE)
                    val rAnkle = getPoint(PoseLandmark.RIGHT_ANKLE)
                    
                    if (rShoulder != null && rHip != null) drawLine(Color.White, rShoulder, rHip, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (rHip != null && rKnee != null) drawLine(Color.Magenta, rHip, rKnee, strokeWidth = 8f, cap = StrokeCap.Round)
                    if (rKnee != null && rAnkle != null) drawLine(Color.Magenta, rKnee, rAnkle, strokeWidth = 8f, cap = StrokeCap.Round)
                    
                    if (lHip != null && rHip != null) drawLine(Color.White, lHip, rHip, strokeWidth = 8f, cap = StrokeCap.Round)
                    
                    // Draw circles on joints
                    val allPoints = listOfNotNull(lShoulder, lElbow, lWrist, rShoulder, rElbow, rWrist, lHip, lKnee, lAnkle, rHip, rKnee, rAnkle)
                    for (point in allPoints) {
                        drawCircle(Color.Yellow, radius = 12f, center = point)
                    }
                }
            }

            // UI Overlay
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(onClick = onClose, colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha=0.5f))) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
                    }
                }

                // Which exercise to watch; switching starts the count again.
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PoseExercise.values().forEach { ex ->
                        FilterChip(
                            selected = exerciseState.value == ex,
                            onClick = {
                                exerciseState.value = ex
                                counterState.value = ex.newCounter()
                                reps = 0
                                feedbackRes = R.string.pose_stand_in_front
                            },
                            label = { Text(stringResource(poseExerciseLabel(ex))) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                        )
                    }
                }
                
                Spacer(modifier = Modifier.weight(1f))
                
                Surface(
                    color = if (feedbackRes == R.string.pose_good_depth || feedbackRes == R.string.pose_rep_bottom) Color(0xFF4CAF50).copy(alpha = 0.8f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(feedbackRes),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.f_pose_reps, reps),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.camera_permission_is_required))
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { cameraPermissionState.launchPermissionRequest() }) {
                Text(stringResource(R.string.grant_permission))
            }
        }
    }
}

private fun poseExerciseLabel(ex: PoseExercise): Int = when (ex) {
    PoseExercise.SQUAT -> R.string.pose_ex_squat
    PoseExercise.LUNGE -> R.string.pose_ex_lunge
    PoseExercise.PUSH_UP -> R.string.pose_ex_push_up
    PoseExercise.BICEP_CURL -> R.string.pose_ex_bicep_curl
    PoseExercise.SHOULDER_PRESS -> R.string.pose_ex_shoulder_press
}
