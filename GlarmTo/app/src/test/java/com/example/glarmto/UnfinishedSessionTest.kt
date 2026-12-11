package com.example.glarmto

import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.StaticFakeSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A session left running when the app was killed is resumed if recent, otherwise closed. */
class UnfinishedSessionTest {

    private val hour = 60L * 60 * 1000
    private val now = 1_000_000_000_000L

    private lateinit var dao: RecordingFakeGlarmToDao
    private lateinit var repo: GlarmToRepository

    @Before
    fun setup() {
        dao = RecordingFakeGlarmToDao()
        repo = GlarmToRepository(dao, StaticFakeSessionManager())
    }

    private fun open(id: Int, startedHoursAgo: Long, name: String = "") = WorkoutSessionEntity(
        sessionId = id, startTimeInMillis = now - startedHoursAgo * hour, dateInMillis = 0,
        username = "testuser", sessionName = name
    )

    @Test
    fun `a recent unfinished session is returned to carry on`() = runBlocking {
        dao.unfinishedSessions += open(3, startedHoursAgo = 1)

        val resumed = repo.resumeOrCloseUnfinishedSessions(now = now)

        assertEquals(3, resumed?.sessionId)
        assertTrue(dao.updatedSessions.isEmpty())
    }

    @Test
    fun `an old unfinished session is closed at its last set`() = runBlocking {
        dao.unfinishedSessions += open(4, startedHoursAgo = 30)
        dao.insertedWorkouts += WorkoutEntity(
            exerciseName = "Squat", weight = 1.0, reps = 1, dateInMillis = 0, username = "testuser",
            sessionId = 4, loggedAtMillis = now - 29 * hour
        )

        val resumed = repo.resumeOrCloseUnfinishedSessions(now = now, defaultName = { "Auto" })

        assertNull(resumed)
        val closed = dao.updatedSessions.single()
        assertEquals(now - 29 * hour, closed.endTimeInMillis)
        assertEquals(3600L, closed.durationSeconds)
        assertEquals("Auto", closed.sessionName)
    }

    @Test
    fun `an old session with no timed sets ends where it started`() = runBlocking {
        dao.unfinishedSessions += open(5, startedHoursAgo = 48, name = "Legs")

        repo.resumeOrCloseUnfinishedSessions(now = now, defaultName = { "Auto" })

        val closed = dao.updatedSessions.single()
        assertEquals(closed.startTimeInMillis, closed.endTimeInMillis)
        assertEquals(0L, closed.durationSeconds)
        assertEquals("a name the user gave is kept", "Legs", closed.sessionName)
    }

    @Test
    fun `only the newest is resumed and older leftovers are closed`() = runBlocking {
        dao.unfinishedSessions += open(1, startedHoursAgo = 50)
        dao.unfinishedSessions += open(2, startedHoursAgo = 2)

        val resumed = repo.resumeOrCloseUnfinishedSessions(now = now)

        assertEquals(2, resumed?.sessionId)
        assertEquals(listOf(1), dao.updatedSessions.map { it.sessionId })
    }

    @Test
    fun `nothing to do when every session is finished`() = runBlocking {
        assertNull(repo.resumeOrCloseUnfinishedSessions(now = now))
        assertTrue(dao.updatedSessions.isEmpty())
    }
}
