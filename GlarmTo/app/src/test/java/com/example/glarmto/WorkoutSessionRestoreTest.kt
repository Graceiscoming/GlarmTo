package com.example.glarmto

import android.app.Application
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.testsupport.MainDispatcherRule
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import com.example.glarmto.testsupport.TestTexts
import com.example.glarmto.ui.workout.WorkoutViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The running session and the rest timer live in the ViewModel and come back after the app is killed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WorkoutSessionRestoreTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    private lateinit var dao: RecordingFakeGlarmToDao
    private lateinit var repository: GlarmToRepository
    private var now = System.currentTimeMillis()
    private val today = CalendarDayUtils.normalizeToLocalDayStart(now)

    @Before
    fun setup() {
        dao = RecordingFakeGlarmToDao()
        dao.mockUserFlow.value = UserEntity(username = "testuser")
        repository = GlarmToRepository(dao, StaticFakeSessionManager())
    }

    private fun newVm() = WorkoutViewModel(repository, TestTexts.english, clock = { now }, todayProvider = { today })

    @Test
    fun `an unfinished session is picked up when the screen starts again`() = runBlocking {
        val start = now - 20 * 60 * 1000L
        dao.unfinishedSessions += WorkoutSessionEntity(
            sessionId = 9, startTimeInMillis = start, dateInMillis = today, username = "testuser"
        )

        val vm = newVm()
        delay(200)

        assertTrue(vm.isWorkingOut.value)
        assertEquals(9, vm.currentSessionId.value)
        assertEquals(start, vm.workoutStartTime.value)
        assertEquals(today, vm.selectedDate.value)
    }

    @Test
    fun `start does not create a second session when one is restored`() = runBlocking {
        dao.unfinishedSessions += WorkoutSessionEntity(
            sessionId = 9, startTimeInMillis = now - 60_000, dateInMillis = today, username = "testuser"
        )

        val vm = newVm()
        vm.startWorkout()
        delay(200)

        assertEquals(9, vm.currentSessionId.value)
        assertTrue(dao.insertedSessions.isEmpty())
    }

    @Test
    fun `finishing keeps the session on the day it started even if another day is shown`() = runBlocking {
        val vm = newVm()
        delay(50)
        vm.startWorkout()
        delay(200)
        vm.setSelectedDateFromLocalInstant(today - 24 * 60 * 60 * 1000L)
        vm.endWorkout(name = "Push")
        delay(200)

        assertEquals(today, dao.updatedSessions.single().dateInMillis)
        assertFalse(vm.isWorkingOut.value)
        assertNull(vm.currentSessionId.value)
    }

    @Test
    fun `rest timer counts from the clock and can be changed`() = runBlocking {
        val vm = newVm()
        vm.startRestTimer(90)
        assertTrue(vm.isTimerRunning.value)
        assertEquals(90, vm.restTimeSeconds.value)

        now += 20_000
        vm.addRestTime(30)
        assertEquals(100, vm.restTimeSeconds.value)
        assertEquals(120, vm.initialRestTime.value)

        vm.cutRestTime(300)
        assertEquals("never below one second", 1, vm.restTimeSeconds.value)

        vm.stopRestTimer()
        assertFalse(vm.isTimerRunning.value)
        assertEquals(0, vm.restTimeSeconds.value)
    }

    @Test
    fun `finishing the workout stops the rest timer`() = runBlocking {
        val vm = newVm()
        delay(50)
        vm.startWorkout()
        delay(200)
        vm.startRestTimer(60)
        vm.endWorkout()
        delay(200)

        assertFalse(vm.isTimerRunning.value)
    }
}
