package com.example.glarmto

import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.util.SessionGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sets that belong to a listed session must not show up again under "Uncategorized sets". */
class SessionGroupingTest {

    private fun session(id: Int) = WorkoutSessionEntity(
        sessionId = id, startTimeInMillis = 0, durationSeconds = 0, dateInMillis = 0, username = "u"
    )

    @Test
    fun `sets of listed sessions are not uncategorized`() {
        val result = SessionGrouping.unmatchedSessionIds(listOf(1, 2), listOf(session(1), session(2)))
        assertTrue(result.isEmpty())
    }

    @Test
    fun `sets outside any session are uncategorized`() {
        assertEquals(listOf<Int?>(null), SessionGrouping.unmatchedSessionIds(listOf(1, null), listOf(session(1))))
    }

    @Test
    fun `sets whose session is not in the list are uncategorized`() {
        assertEquals(listOf<Int?>(7), SessionGrouping.unmatchedSessionIds(listOf(1, 7), listOf(session(1))))
    }

    @Test
    fun `no sessions means every set is uncategorized`() {
        assertEquals(listOf(null, 3), SessionGrouping.unmatchedSessionIds(listOf(null, 3), emptyList()))
    }
}
