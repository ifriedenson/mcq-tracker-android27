package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.History
import com.mcq_tracker.domain.Scheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SchedulerTest {
    private val now = LocalDateTime.of(2026, 12, 6, 10, 30, 0)

    @Test
    fun defaultLadderAdvancesOneRungPerCorrectAnswer() {
        assertEquals(1, Scheduler.days(0, true, 3).nextInDays)
        assertEquals(3, Scheduler.days(1, true, 3).nextInDays)
        assertEquals(7, Scheduler.days(2, true, 3).nextInDays)
        assertEquals(21, Scheduler.days(3, true, 3).nextInDays)
        assertEquals(60, Scheduler.days(4, true, 3).nextInDays)
        assertEquals(60, Scheduler.days(9, true, 3).nextInDays)
    }

    @Test
    fun guessingAndMissesFollowThePlugin() {
        val guessing = Scheduler.days(2, true, 1)
        assertEquals(2, guessing.nextInDays)
        assertEquals(2, guessing.streak)

        val miss = Scheduler.days(4, false, 3)
        assertEquals(1, miss.nextInDays)
        assertEquals(0, miss.streak)
    }

    @Test
    fun customIntervalsAreHonoured() {
        val intervals = listOf(2, 5)
        assertEquals(2, Scheduler.days(0, true, 3, intervals).nextInDays)
        assertEquals(5, Scheduler.days(1, true, 3, intervals).nextInDays)
        assertEquals(5, Scheduler.days(8, true, 3, intervals).nextInDays)
    }

    @Test
    fun applyWritesCountersScheduleAndHistory() {
        val question = QuestionEntity(id = "q1", streak = 1, attempts = 2, correctCount = 1)
        val updated = Scheduler.apply(question, correct = true, confidence = 3, seconds = 42, chosen = "B", now = now)
        assertEquals(3, updated.attempts)
        assertEquals(2, updated.correctCount)
        assertEquals(2, updated.streak)
        assertEquals("2026-12-09", updated.nextReview) // streak 2 → the 3-day rung
        assertEquals(3, updated.intervalDays)
        assertEquals(42, updated.timeSpentTotal)
        assertEquals("B", updated.lastAnswer)
        assertEquals("correct", updated.result)
        assertEquals("2026-12-06T10:30:00", updated.firstAttempted)

        val rows = History.parse(updated.historyJson)
        assertEquals(1, rows.size)
        assertEquals("correct", rows[0].result)
        assertEquals(42, rows[0].seconds)
        assertEquals(3, rows[0].confidence)
    }

    @Test
    fun historyRowsNeverSplitOnPipesInAnswers() {
        val question = QuestionEntity(id = "q1")
        val updated = Scheduler.apply(question, true, 3, 5, "a|b\nc", now)
        val rows = History.parse(updated.historyJson)
        assertEquals(1, rows.size)
        assertEquals("a/b/c", rows[0].answer)
    }

    @Test
    fun skipLogsWithoutTouchingCountersAndPullsReviewForward() {
        val question = QuestionEntity(
            id = "q1",
            attempts = 4,
            correctCount = 3,
            streak = 2,
            nextReview = "2027-01-01"
        )
        val updated = Scheduler.skip(question, now)
        assertEquals(4, updated.attempts)
        assertEquals(3, updated.correctCount)
        assertEquals(2, updated.streak)
        assertEquals(1, updated.skipCount)
        assertEquals("2026-12-06", updated.lastSkipped)
        assertEquals("2026-12-07", updated.nextReview)

        val rows = History.parse(updated.historyJson)
        assertEquals(1, rows.size)
        assertEquals("skipped", rows[0].result)
        assertEquals(0, rows[0].seconds)
    }

    @Test
    fun skipKeepsARecentReviewDate() {
        val question = QuestionEntity(id = "q1", nextReview = "2026-12-06")
        assertEquals("2026-12-06", Scheduler.skip(question, now).nextReview)
        val neverScheduled = QuestionEntity(id = "q2")
        assertEquals("2026-12-07", Scheduler.skip(neverScheduled, now).nextReview)
    }

    @Test
    fun missesAreMarkedForRepair() {
        val question = QuestionEntity(id = "q1")
        val updated = Scheduler.apply(question, false, 2, 10, "C", now)
        assertTrue(updated.needsFixing)
        assertEquals("incorrect", updated.result)
        assertEquals("2026-12-07", updated.nextReview)
    }
}
