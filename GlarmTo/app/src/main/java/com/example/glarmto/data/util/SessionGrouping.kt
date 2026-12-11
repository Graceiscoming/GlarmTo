package com.example.glarmto.data.util

import com.example.glarmto.data.local.entity.WorkoutSessionEntity

/** Decides which logged sets belong in the "Uncategorized sets" card. */
object SessionGrouping {

    /**
     * The session ids (from [workoutSessionIds], the keys of the sets grouped by session) that have no
     * session in [sessions]: sets logged outside a session (null) or whose session is not on screen.
     *
     * Computed from the session list itself, not while the list is drawn: LazyColumn runs item
     * content later than the code that builds the list, so a set filled in from the items is still
     * empty when it is read.
     */
    fun unmatchedSessionIds(
        workoutSessionIds: Collection<Int?>,
        sessions: List<WorkoutSessionEntity>
    ): List<Int?> {
        val shown = sessions.mapTo(HashSet()) { it.sessionId }
        return workoutSessionIds.filter { it == null || it !in shown }
    }
}
