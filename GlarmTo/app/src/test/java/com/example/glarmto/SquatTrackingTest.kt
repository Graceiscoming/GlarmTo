package com.example.glarmto

import com.example.glarmto.data.util.FillCenterTransform
import com.example.glarmto.data.util.PoseExercise
import com.example.glarmto.data.util.RepCounter
import org.junit.Assert.assertEquals
import org.junit.Test

class SquatTrackingTest {

    @Test
    fun `fill center scales both axes the same and centres the crop`() {
        // 480x640 image in a 1080x2400 view: height decides (2400/640 = 3.75), width overflows and is cropped.
        val t = FillCenterTransform.of(480, 640, 1080, 2400)
        assertEquals(3.75f, t.scale, 0.0001f)
        assertEquals((1080 - 480 * 3.75f) / 2f, t.offsetX, 0.001f)
        assertEquals(0f, t.offsetY, 0.001f)
        assertEquals("image centre lands on view centre", 540f, t.x(240f), 0.001f)
        assertEquals(1200f, t.y(320f), 0.001f)
    }

    @Test
    fun `fill center with an unknown size changes nothing`() {
        assertEquals(FillCenterTransform.IDENTITY, FillCenterTransform.of(0, 0, 1080, 2400))
    }

    @Test
    fun `a rep counts only after going deep and standing back up`() {
        val c = RepCounter()
        listOf(175.0, 130.0, 100.0, 150.0, 170.0).forEach { c.onAngle(it) }
        assertEquals("half rep not counted", 0, c.reps)

        listOf(120.0, 85.0, 80.0, 120.0).forEach { c.onAngle(it) }
        assertEquals("still coming up", 0, c.reps)
        c.onAngle(170.0)
        assertEquals(1, c.reps)

        listOf(170.0, 175.0).forEach { c.onAngle(it) }
        assertEquals("standing still adds nothing", 1, c.reps)

        listOf(85.0, 170.0, 80.0, 165.0).forEach { c.onAngle(it) }
        assertEquals(3, c.reps)

        c.reset()
        assertEquals(0, c.reps)
    }

    @Test
    fun `landmark ids match ML Kit`() {
        assertEquals(com.google.mlkit.vision.pose.PoseLandmark.LEFT_HIP, PoseExercise.SQUAT.leftJoints.first)
        assertEquals(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_ANKLE, PoseExercise.SQUAT.rightJoints.third)
        assertEquals(com.google.mlkit.vision.pose.PoseLandmark.LEFT_SHOULDER, PoseExercise.PUSH_UP.leftJoints.first)
        assertEquals(com.google.mlkit.vision.pose.PoseLandmark.RIGHT_WRIST, PoseExercise.BICEP_CURL.rightJoints.third)
        assertEquals(com.google.mlkit.vision.pose.PoseLandmark.LEFT_ELBOW, PoseExercise.SHOULDER_PRESS.leftJoints.second)
    }

    @Test
    fun `a bicep curl counts when the arm curls in and straightens again`() {
        val c = PoseExercise.BICEP_CURL.newCounter()
        listOf(170.0, 100.0, 40.0, 100.0, 165.0).forEach { c.onAngle(it) }
        assertEquals(1, c.reps)
        assertEquals(PoseExercise.Phase.BOTTOM, PoseExercise.BICEP_CURL.phase(40.0))
        assertEquals(PoseExercise.Phase.TOP, PoseExercise.BICEP_CURL.phase(165.0))
    }
}
