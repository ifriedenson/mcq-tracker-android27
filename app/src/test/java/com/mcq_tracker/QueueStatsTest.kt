package com.mcq_tracker

import com.mcq_tracker.data.AttemptEntity
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class QueueStatsTest {
    private val today = "2026-12-06"

    @Test
    fun neverAttemptedQuestionsAreNewAndNeverDue() {
        val fresh = QuestionEntity(id = "a")
        assertTrue(QuestionQueue.isNew(fresh))
        assertFalse(QuestionQueue.isDue(fresh, today))
        assertNull(QuestionQueue.accuracy(fresh))
    }

    @Test
    fun dueRequiresAnAttemptAndAReviewDateOnOrBeforeToday() {
        val due = QuestionEntity(id = "a", attempts = 2, correctCount = 1, nextReview = today)
        assertTrue(QuestionQueue.isDue(due, today))
        val future = due.copy(id = "b", nextReview = "2026-12-20")
        assertFalse(QuestionQueue.isDue(future, today))
        val missing = due.copy(id = "c", nextReview = null)
        assertFalse(QuestionQueue.isDue(missing, today))
    }

    @Test
    fun expiredKnownAndBuriedStatusesBecomeActiveAgain() {
        val known = QuestionEntity(id = "a", studyStatus = "known", knownUntil = "2026-12-20")
        assertFalse(QuestionQueue.isStudyable(known, today))
        assertTrue(QuestionQueue.isStudyable(known.copy(knownUntil = "2026-12-01"), today))
        val buried = QuestionEntity(id = "b", studyStatus = "buried", buriedUntil = "2026-12-07")
        assertFalse(QuestionQueue.isStudyable(buried, today))
        assertFalse(QuestionQueue.isStudyable(QuestionEntity(id = "c", studyStatus = "suspended"), today))
        assertFalse(QuestionQueue.isStudyable(QuestionEntity(id = "d", studyStatus = "excluded"), today))
    }

    @Test
    fun mixedReviewPutsDueThenNewThenMissed() {
        val questions = listOf(
            QuestionEntity(id = "missed", attempts = 3, correctCount = 2, result = "incorrect", nextReview = "2026-12-30"),
            QuestionEntity(id = "new"),
            QuestionEntity(id = "due", attempts = 1, correctCount = 0, result = "incorrect", nextReview = "2026-12-01")
        )
        val queue = QuestionQueue.build(questions, SessionMode.MIXED, today, 10)
        assertEquals(listOf("due", "new", "missed"), queue.map { it.id })
    }

    @Test
    fun dueReviewOnlyReturnsDueQuestions() {
        val questions = listOf(
            QuestionEntity(id = "due", attempts = 1, nextReview = today),
            QuestionEntity(id = "future", attempts = 1, nextReview = "2027-01-01"),
            QuestionEntity(id = "new")
        )
        assertEquals(listOf("due"), QuestionQueue.build(questions, SessionMode.DUE, today, 10).map { it.id })
    }

    @Test
    fun weakestSkillSessionSelectsThatSkillOnly() {
        val questions = listOf(
            QuestionEntity(id = "a", skill = "Algebra", attempts = 3, correctCount = 1),
            QuestionEntity(id = "b", skill = "Algebra", attempts = 2, correctCount = 2),
            QuestionEntity(id = "c", skill = "Geometry", attempts = 4, correctCount = 3)
        )
        val queue = QuestionQueue.build(questions, SessionMode.WEAK, today, 10, "Algebra")
        assertEquals(setOf("a", "b"), queue.map { it.id }.toSet())
    }

    @Test
    fun flaggedQuestionsAreSelected() {
        val questions = listOf(
            QuestionEntity(id = "a", flagged = true),
            QuestionEntity(id = "b")
        )
        assertEquals(listOf("a"), QuestionQueue.build(questions, SessionMode.FLAGGED, today, 10).map { it.id })
        assertTrue(QuestionQueue.weight(questions[0], today) > QuestionQueue.weight(questions[1], today))
    }

    @Test
    fun readinessFollowsThePluginFormula() {
        val questions = listOf(
            QuestionEntity(id = "a", attempts = 1, correctCount = 1, nextReview = "2026-12-20"),
            QuestionEntity(id = "b")
        )
        // 0.5 × accuracy(1.0) + 0.32 × coverage(0.5) + 0.18 × (1 − backlog 0) = 84
        assertEquals(84, QuestionQueue.readiness(questions, due = 0, daysLeft = null))
        assertEquals(0, QuestionQueue.readiness(emptyList(), 0, null))
        // Two days before an exam costs four points.
        assertEquals(80, QuestionQueue.readiness(questions, due = 0, daysLeft = 1))
    }

    @Test
    fun overallAndSkillsSummariseAttempts() {
        val questions = listOf(
            QuestionEntity(id = "a", skill = "Algebra", attempts = 3, correctCount = 1, nextReview = today),
            QuestionEntity(id = "b", skill = "Geometry", attempts = 2, correctCount = 2),
            QuestionEntity(id = "c")
        )
        val overall = Stats.overall(questions, today)
        assertEquals(3, overall.total)
        assertEquals(2, overall.attempted)
        assertEquals(5, overall.attempts)
        assertEquals(3, overall.correct)
        assertEquals(0.6, overall.accuracy!!, 0.0001)
        assertEquals(1, overall.due)
        assertEquals(1, overall.newCount)

        val skills = Stats.skills(questions)
        assertEquals("Algebra", skills[0].skill)
        assertEquals(1.0 / 3.0, skills[0].accuracy, 0.0001)
        assertEquals("Algebra", Stats.weakest(questions)!!.skill)
    }

    @Test
    fun heatmapBuildsTwelveMondayFirstWeeksFromAttempts() {
        val todayDate = LocalDate.of(2026, 12, 6)
        val now = todayDate.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val weeks = Stats.heatmap(
            listOf(AttemptEntity(questionId = "a", correct = true, elapsedSec = 120, createdAt = now)),
            todayDate
        )
        assertEquals(12, weeks.size)
        assertEquals("2026-09-14", weeks.first().start)
        val todayRow = weeks.last().days.first { it.date == "2026-12-06" }
        assertEquals(1, todayRow.attempts)
        assertEquals(2, todayRow.minutes)
        assertEquals(1, todayRow.level)
    }

    @Test
    fun heatmapLevelsMatchThePluginThresholds() {
        assertEquals(0, Stats.activityLevel(0, 0))
        assertEquals(1, Stats.activityLevel(5, 1))
        assertEquals(2, Stats.activityLevel(20, 1))
        assertEquals(3, Stats.activityLevel(40, 1))
        assertEquals(4, Stats.activityLevel(0, 20))
    }
}
