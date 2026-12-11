package com.example.glarmto

import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.PasswordHasher
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import com.example.glarmto.testsupport.MutableFakeSessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L7: password length for new accounts, usernames trimmed and matched ignoring case. */
class AccountRulesTest {

    /** A fake whose getUser looks the name up exactly, like Room does. */
    private class ExactNameDao : RecordingFakeGlarmToDao() {
        override fun getUser(username: String): Flow<UserEntity?> =
            MutableStateFlow(insertedUsers.lastOrNull { it.username == username })
    }

    private val session = MutableFakeSessionManager()
    private val dao = ExactNameDao()
    private val repo = GlarmToRepository(dao, session, passwordIterations = 2)

    @Test
    fun `short passwords are refused for new accounts`() = runBlocking {
        assertFalse(repo.register("newbie", "12345"))
        assertTrue(dao.insertedUsers.isEmpty())
        assertTrue(repo.register("newbie", "123456"))
    }

    @Test
    fun `a name differing only in case is taken, and names are trimmed`() = runBlocking {
        assertTrue(repo.register("  Grace ", "secret1"))
        assertEquals("Grace", dao.insertedUsers.single().username)
        assertFalse(repo.register("grace", "secret2"))
        assertEquals(1, dao.insertedUsers.size)
    }

    @Test
    fun `login finds the account whatever the case and logs in as its real name`() = runBlocking {
        dao.insertedUsers += UserEntity(username = "Grace", password = PasswordHasher.hash("secret1", iterations = 2))

        assertTrue(repo.login(" grace ", "secret1"))
        assertEquals("Grace", session.getCurrentUser())
        assertFalse(repo.login("GRACE", "wrong"))
    }

    private suspend fun loggedInAs(name: String, password: String) {
        dao.insertedUsers += UserEntity(username = name, password = PasswordHasher.hash(password, iterations = 2))
        session.loginUser(name)
    }

    @Test
    fun `change password needs the current one and a long enough new one`() = runBlocking {
        loggedInAs("Grace", "secret1")

        assertEquals(GlarmToRepository.AccountResult.WRONG_PASSWORD, repo.changePassword("nope", "newpass1"))
        assertEquals(GlarmToRepository.AccountResult.TOO_SHORT, repo.changePassword("secret1", "abc"))
        assertEquals(GlarmToRepository.AccountResult.OK, repo.changePassword("secret1", "newpass1"))
        assertTrue(PasswordHasher.verify("newpass1", dao.passwordUpdates.last().second))
    }

    @Test
    fun `delete account removes only that user's data and logs out`() = runBlocking {
        loggedInAs("Grace", "secret1")
        dao.insertedWorkouts += com.example.glarmto.data.local.entity.WorkoutEntity(id = 1, exerciseName = "Squat", weight = 1.0, reps = 1, dateInMillis = 0, username = "Grace")
        dao.insertedWorkouts += com.example.glarmto.data.local.entity.WorkoutEntity(id = 2, exerciseName = "Squat", weight = 1.0, reps = 1, dateInMillis = 0, username = "Other")
        dao.insertedWater += com.example.glarmto.data.local.entity.WaterEntity(1, "Grace", 0, 250)

        assertEquals(GlarmToRepository.AccountResult.WRONG_PASSWORD, repo.deleteAccount("bad"))
        assertEquals(2, dao.insertedWorkouts.size)

        assertEquals(GlarmToRepository.AccountResult.OK, repo.deleteAccount("secret1"))
        assertEquals(listOf("Other"), dao.insertedWorkouts.map { it.username })
        assertTrue(dao.insertedWater.isEmpty())
        assertTrue(dao.insertedUsers.isEmpty())
        assertEquals(null, session.getCurrentUser())
    }
}
