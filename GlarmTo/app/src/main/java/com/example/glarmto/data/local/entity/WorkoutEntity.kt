package com.example.glarmto.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workout_log")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val exerciseName: String,
    val weight: Double,
    val reps: Int,
    val dateInMillis: Long,
    val username: String = "admin",
    val sessionId: Int? = null,
    /** Rate of perceived exertion (1–10), optional. */
    val rpe: Int? = null,
    /** XP this set actually earned (0 if none, e.g. past the daily cap), so deleting it takes back only that much. */
    val xpAwarded: Int = 0,
    /**
     * When the set was actually done (epoch ms), unlike [dateInMillis] which is midnight of the chosen day.
     * 0 = unknown (old rows with no session); read it through `performedAtMillis()` in `SetTime`.
     */
    val loggedAtMillis: Long = 0,
    /** Midnight of the day [xpAwarded] was earned; 0 = unknown (rows from before this was stored). */
    val xpAwardedOn: Long = 0
)
