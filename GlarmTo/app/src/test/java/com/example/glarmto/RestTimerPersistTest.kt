package com.example.glarmto

import android.app.Application
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.preferences.SessionManager
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.CalendarDayUtils
import com.example.glarmto.testsupport.MainDispatcherRule
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.TestTexts
import com.example.glarmto.ui.workout.WorkoutViewModel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The rest timer's end time is saved, so a new ViewModel (after the app was killed) carries on with it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class RestTimerPersistTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    /** Keeps the timer in memory, standing in for SharedPreferences. */
    private class MemorySession : SessionManager(null) {
        var timer: Pair<Long, Int>? = null
        override fun getCurrentUser() = "testuser"
        override fun saveRestTimer(endsAtMillis: Long, totalSeconds: Int) { timer = endsAtMillis to totalSeconds }
        override fun clearRestTimer() { timer = null }
        override fun getRestTimer() = timer
    }

    private var now = 1_000_000L
    private val session = MemorySession()
    private val dao = RecordingFakeGlarmToDao().apply { mockUserFlow.value = UserEntity(username = "testuser") }
    private val repository = GlarmToRepository(dao, session)

    private fun newVm() = WorkoutViewModel(repository, TestTexts.english, clock = { now },
        todayProvider = { CalendarDayUtils.normalizeToLocalDayStart(now) })

    @Test
    fun `a running rest continues in a new view model with the time that is left`() {
        newVm().startRestTimer(90)
        assertEquals(now + 90_000 to 90, session.timer)

        now += 30_000 // app killed and reopened 30 s later
        val vm = newVm()

        assertTrue(vm.isTimerRunning.value)
        assertEquals(60, vm.restTimeSeconds.value)
        assertEquals(90, vm.initialRestTime.value)
    }

    @Test
    fun `a rest that ended while the app was closed is dropped, and skip clears it`() {
        val first = newVm()
        first.startRestTimer(30)
        now += 31_000

        val vm = newVm()
        assertFalse(vm.isTimerRunning.value)
        assertNull(session.timer)

        vm.startRestTimer(60)
        vm.stopRestTimer()
        assertNull(session.timer)
    }
}
