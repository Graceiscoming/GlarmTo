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
}
