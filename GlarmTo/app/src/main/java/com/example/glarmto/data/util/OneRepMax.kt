package com.example.glarmto.data.util

/** Estimated one-rep max (Epley). One rep is the weight itself; no weight or reps gives 0. */
object OneRepMax {
    fun epley(weight: Double, reps: Double): Double = when {
        weight <= 0 || reps <= 0 -> 0.0
        reps == 1.0 -> weight
        else -> weight * (1 + 0.0333 * reps)
    }

    fun epley(weight: Double, reps: Int): Double = epley(weight, reps.toDouble())
}
