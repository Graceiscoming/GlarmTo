package com.example.glarmto

import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.util.PasswordHasher
import com.example.glarmto.testsupport.MutableFakeSessionManager
import com.example.glarmto.testsupport.RecordingFakeGlarmToDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Saving the onboarding profile must not touch the password. It used to rebuild the whole user row,
 * which blanked the password, and a blank password lets any password log in.
 */
class OnboardingProfileTest {

    private lateinit var dao: RecordingFakeGlarmToDao
    private lateinit var session: MutableFakeSessionManager
    private lateinit var repo: GlarmToRepository

    @Before
    fun setup() {
        dao = RecordingFakeGlarmToDao()
        session = MutableFakeSessionManager()
        repo = GlarmToRepository(dao, session, passwordIterations = 20)
    }

    private suspend fun completeOnboarding() = repo.saveOnboardingProfile(
        age = 25, isMale = false, weight = 60.0, height = 165.0,
        dailyGoal = 1900, goal = "Cut", workoutDays = 4
    )

    @Test
    fun `password still works after onboarding and a wrong one is refused`() = runBlocking {
        assertTrue(repo.register("anna", "Pa55word!"))
        val hashBefore = dao.mockUserFlow.value!!.password

        assertTrue(completeOnboarding())

        assertEquals(hashBefore, dao.mockUserFlow.value!!.password)
        repo.logout()
        assertFalse(repo.login("anna", "anything-else"))
        assertTrue(repo.login("anna", "Pa55word!"))
    }

    @Test
    fun `onboarding saves the profile fields and marks setup done`() = runBlocking {
        repo.register("anna", "Pa55word!")
        completeOnboarding()

        val user = dao.mockUserFlow.value!!
        assertEquals(25, user.age)
        assertFalse(user.isMale)
        assertEquals(60.0, user.weight, 0.0)
        assertEquals(165.0, user.height, 0.0)
        assertEquals(1900, user.dailyGoal)
        assertEquals("Cut", user.goal)
        assertEquals(4, user.workoutDays)
        assertTrue(user.profileSetup)
        assertTrue(session.isProfileSetup())
    }

    @Test
    fun `onboarding keeps columns it does not own`() = runBlocking {
        repo.register("anna", "Pa55word!")
        val before = dao.mockUserFlow.value!!.copy(xp = 450, level = 4, defaultRestSeconds = 90, macroProteinPct = 40)
        dao.mockUserFlow.value = before

        completeOnboarding()

        val after = dao.mockUserFlow.value!!
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(450L, after.xp)
        assertEquals(4, after.level)
        assertEquals(90, after.defaultRestSeconds)
        assertEquals(40, after.macroProteinPct)
        assertTrue(PasswordHasher.isHashed(after.password))
        assertNull(dao.lastUpdatedUser) // never rewrites the whole row
    }

    @Test
    fun `onboarding without a logged-in user changes nothing`() = runBlocking {
        assertFalse(completeOnboarding())
        assertFalse(session.isProfileSetup())
    }
}
