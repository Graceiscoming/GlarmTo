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
 * Counts squat reps from the knee angle (hip–knee–ankle, degrees): a rep is going below [bottomAngle]
 * and then standing back up above [topAngle]. Half reps (not low enough) are not counted.
 */
class SquatRepCounter(
    private val bottomAngle: Double = 90.0,
    private val topAngle: Double = 160.0
) {
    var reps = 0
        private set
    private var reachedBottom = false

    /** Feeds one knee angle; returns the rep count after it. */
    fun onKneeAngle(angle: Double): Int {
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
