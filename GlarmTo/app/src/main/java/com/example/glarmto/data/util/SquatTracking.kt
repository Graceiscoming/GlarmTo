package com.example.glarmto.data.util

import kotlin.math.max

/**
 * Maps camera-image coordinates onto a PreviewView that uses FILL_CENTER: the image is scaled by the
 * same factor on both axes until it covers the view, then centred, so part of it is cropped.
 * Scaling X and Y separately (the old way) stretched the skeleton away from the body.
 */
data class FillCenterTransform(val scale: Float, val offsetX: Float, val offsetY: Float) {
    fun x(imageX: Float) = imageX * scale + offsetX
    fun y(imageY: Float) = imageY * scale + offsetY

    companion object {
        val IDENTITY = FillCenterTransform(1f, 0f, 0f)

        fun of(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int): FillCenterTransform {
            if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return IDENTITY
            val scale = max(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
            return FillCenterTransform(
                scale,
                (viewWidth - imageWidth * scale) / 2f,
                (viewHeight - imageHeight * scale) / 2f
            )
        }
    }
}

/**
 * Exercises the camera tracker knows. Each one watches a single joint angle (degrees, the middle landmark
 * is the joint) on whichever side the camera sees better: a rep is going below [bottomAngle] and coming
 * back above [topAngle]. Landmark ids are ML Kit's PoseLandmark constants.
 */
enum class PoseExercise(
    val leftJoints: Triple<Int, Int, Int>,
    val rightJoints: Triple<Int, Int, Int>,
    val bottomAngle: Double,
    val topAngle: Double
) {
    SQUAT(Triple(LEFT_HIP, LEFT_KNEE, LEFT_ANKLE), Triple(RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE), 90.0, 160.0),
    LUNGE(Triple(LEFT_HIP, LEFT_KNEE, LEFT_ANKLE), Triple(RIGHT_HIP, RIGHT_KNEE, RIGHT_ANKLE), 100.0, 160.0),
    PUSH_UP(Triple(LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST), Triple(RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST), 90.0, 155.0),
    BICEP_CURL(Triple(LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST), Triple(RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST), 50.0, 150.0),
    SHOULDER_PRESS(Triple(LEFT_SHOULDER, LEFT_ELBOW, LEFT_WRIST), Triple(RIGHT_SHOULDER, RIGHT_ELBOW, RIGHT_WRIST), 90.0, 160.0);

    /** Where in the movement an angle is, for the on-screen hint. */
    fun phase(angle: Double): Phase = when {
        angle < bottomAngle -> Phase.BOTTOM
        angle > topAngle -> Phase.TOP
        else -> Phase.MIDDLE
    }

    enum class Phase { BOTTOM, MIDDLE, TOP }

    fun newCounter() = RepCounter(bottomAngle, topAngle)
}

// ML Kit PoseLandmark ids (kept as plain numbers so this file has no ML Kit dependency).
private const val LEFT_SHOULDER = 11
private const val RIGHT_SHOULDER = 12
private const val LEFT_ELBOW = 13
private const val RIGHT_ELBOW = 14
private const val LEFT_WRIST = 15
private const val RIGHT_WRIST = 16
private const val LEFT_HIP = 23
private const val RIGHT_HIP = 24
private const val LEFT_KNEE = 25
private const val RIGHT_KNEE = 26
private const val LEFT_ANKLE = 27
private const val RIGHT_ANKLE = 28

/**
 * Counts reps from one joint angle (degrees): a rep is going below [bottomAngle] and then back above
 * [topAngle]. Half reps (not deep enough) are not counted.
 */
class RepCounter(
    private val bottomAngle: Double = 90.0,
    private val topAngle: Double = 160.0
) {
    var reps = 0
        private set
    private var reachedBottom = false

    /** Feeds one joint angle; returns the rep count after it. */
    fun onAngle(angle: Double): Int {
        if (angle < bottomAngle) reachedBottom = true
        else if (angle > topAngle && reachedBottom) {
            reps++
            reachedBottom = false
        }
        return reps
    }

    fun reset() {
        reps = 0
        reachedBottom = false
    }
}
