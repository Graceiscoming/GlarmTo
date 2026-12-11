package com.example.glarmto

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.glarmto.data.local.AppDatabase
import com.example.glarmto.data.local.entity.UserEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the real `saveOnboardingProfile` SQL on an in-memory Room database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class OnboardingProfileRoomTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `only the profile columns change`() = runBlocking {
        val dao = db.glarmToDao()
        val original = UserEntity(
            username = "anna", password = "pbkdf2-sha256\$20\$aa\$bb", createdAt = 1234L,
            xp = 450, level = 4, defaultRestSeconds = 90, macroProteinPct = 40, dailyWaterGoalMl = 3000
        )
        dao.insertUser(original)

        val rows = dao.saveOnboardingProfile("anna", 25, false, 60.5, 165.0, 1900, "Cut", 4)

        assertEquals(1, rows)
        val saved = dao.getUser("anna").first()!!
        assertEquals(
            original.copy(
                age = 25, isMale = false, weight = 60.5, height = 165.0,
                dailyGoal = 1900, goal = "Cut", workoutDays = 4, profileSetup = true
            ),
            saved
        )
        assertTrue(saved.password.isNotEmpty())
    }

    @Test
    fun `unknown user updates no rows`() {
        assertEquals(0, db.glarmToDao().saveOnboardingProfile("ghost", 25, true, 70.0, 175.0, 2300, "Maintain", 3))
    }
}
