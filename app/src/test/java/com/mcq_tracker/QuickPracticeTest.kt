package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.QuickPractice
import com.mcq_tracker.domain.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPracticeTest {
    private val today = "2026-12-06"

    @Test
    fun duePoolWinsWhenAnythingIsDue() {
        val due = QuestionEntity(id = "due", attempts = 1, nextReview = "2026-12-01")
        val fresh = QuestionEntity(id = "new")
        val known = QuestionEntity(id = "known", studyStatus = "known", knownUntil = "2026-12-20")
        val pool = QuickPractice.pool(listOf(fresh, known, due), today)
        assertEquals(SessionMode.DUE, pool.mode)
        assertEquals(listOf("due"), pool.questions.map { it.id })
        assertEquals("questions due today", pool.label)
    }

    @Test
    fun smartPoolIsEverythingStudyableWhenNothingIsDue() {
        val fresh = QuestionEntity(id = "new")
        val known = QuestionEntity(id = "known", studyStatus = "known", knownUntil = "2026-12-20")
        val pool = QuickPractice.pool(listOf(fresh, known), today)
        assertEquals(SessionMode.MIXED, pool.mode)
        assertEquals(listOf("new"), pool.questions.map { it.id })
        assertEquals("available questions", pool.label)
    }

    @Test
    fun aDailyMarkerSurvivesThePackedSession() {
        val saved = QuickPractice.SavedSession(
            ids = listOf("a", "b"),
            index = 0,
            mode = SessionMode.MIXED,
            label = "Daily quiz",
            minutes = null,
            limit = 2,
            startedAt = 1_000L,
            remainingSec = null,
            paused = false,
            dailyDate = "2026-12-06"
        )
        assertEquals("2026-12-06", QuickPractice.unpack(QuickPractice.pack(saved))!!.session.dailyDate)
    }

    @Test
    fun packedTimedSessionRoundTrips() {
        val saved = QuickPractice.SavedSession(
            ids = listOf("a", "b"),
            index = 1,
            mode = SessionMode.DUE,
            label = "questions due today",
            minutes = 5,
            limit = 50,
            startedAt = 1_000L,
            remainingSec = 240,
            paused = false
        )
        val restored = QuickPractice.unpack(QuickPractice.pack(saved))
        assertTrue(restored != null)
        assertFalse(restored!!.expired)
        assertEquals(saved, restored.session)
    }

    @Test
    fun timedSessionThatRanOutIsExpired() {
        val saved = QuickPractice.SavedSession(
            ids = listOf("a"),
            index = 0,
            mode = SessionMode.MIXED,
            label = "available questions",
            minutes = 5,
            limit = 50,
            startedAt = 1_000L,
            remainingSec = 0,
            paused = true
        )
        assertTrue(QuickPractice.unpack(QuickPractice.pack(saved))!!.expired)
        val counted = saved.copy(minutes = null, remainingSec = null)
        assertFalse(QuickPractice.unpack(QuickPractice.pack(counted))!!.expired)
    }

    @Test
    fun malformedSessionsAreRejected() {
        assertNull(QuickPractice.unpack(null))
        assertNull(QuickPractice.unpack(""))
        assertNull(QuickPractice.unpack("v1\n0"))
        val saved = QuickPractice.SavedSession(listOf("a"), 0, SessionMode.MIXED, "", null, 10, 1_000L, null, false)
        val pastEnd = saved.copy(index = 4)
        assertNull(QuickPractice.unpack(QuickPractice.pack(pastEnd)))
    }

    @Test
    fun remainingSecondsRespectsPause() {
        val session = QuickPractice.SavedSession(
            ids = listOf("a"),
            index = 0,
            mode = SessionMode.MIXED,
            label = "",
            minutes = 5,
            limit = 50,
            startedAt = 0L,
            remainingSec = 300,
            paused = true
        )
        assertEquals(300, QuickPractice.remainingSeconds(session, 999_999L))
        assertNull(QuickPractice.remainingSeconds(session.copy(minutes = null), 999_999L))
    }
}
