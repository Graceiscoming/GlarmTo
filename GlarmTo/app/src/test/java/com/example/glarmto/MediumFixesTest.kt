package com.example.glarmto

import android.app.Application
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.MuscleGroup
import com.example.glarmto.data.util.RecoveryCalculator
import com.example.glarmto.testsupport.MainDispatcherRule
import com.example.glarmto.testsupport.MutableFakeSessionManager
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import com.example.glarmto.testsupport.TestTexts
import com.example.glarmto.ui.workout.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** M6 (custom exercise names count toward recovery) and M7 (no crash without a logged-in user). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MediumFixesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val hour = 60L * 60 * 1000
    private val now = 1_000L * hour

    private fun set(name: String) =
        WorkoutEntity(exerciseName = name, weight = 60.0, reps = 8, dateInMillis = now, loggedAtMillis = now - hour)

    @Test
    fun `a typed-in exercise name still counts toward recovery`() {
        val result = RecoveryCalculator.calculate(listOf(set("Barbell Back Squat")), now)

        assertEquals(1f - (0.15f - 1f / 48f), result.getValue(MuscleGroup.Legs), 0.001f)
    }

    @Test
    fun `names nothing recognises are still ignored`() {
        val result = RecoveryCalculator.calculate(listOf(set("Zumba")), now)

        MuscleGroup.values().forEach { assertEquals(1f, result.getValue(it), 0.0001f) }
    }

    @Test
    fun `weekly balance for the AI generator counts typed-in names`() = runBlocking {
        val dao = RecordingFakeGlarmToDao()
        val real = System.currentTimeMillis()
        dao.insertedWorkouts += WorkoutEntity(
            exerciseName = "Incline DB Bench", weight = 30.0, reps = 10, dateInMillis = real - hour,
            username = "testuser", loggedAtMillis = real - hour
        )
        val vm = WorkoutViewModel(GlarmToRepository(dao, StaticFakeSessionManager()), TestTexts.english)

        val context = vm.getAiGeneratorContext()

        assertEquals(1, context.weeklyMuscleSets[MuscleGroup.Chest])
    }

    @Test
    fun `AI generator context without a logged-in user does not crash`() = runBlocking {
        val vm = WorkoutViewModel(
            GlarmToRepository(RecordingFakeGlarmToDao(), MutableFakeSessionManager()), TestTexts.english
        )

        val context = vm.getAiGeneratorContext()

        assertTrue(context.weeklyMuscleSets.isEmpty())
    }
}
