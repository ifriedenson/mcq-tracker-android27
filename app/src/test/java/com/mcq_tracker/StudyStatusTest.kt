package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StudyStatusTest {
    private val today = LocalDate.of(2026, 12, 6)
    private val todayText = "2026-12-06"

    @Test
    fun knownSnoozesForFourteenDaysAndClearsOtherProperties() {
        val question = QuestionEntity(
            id = "q",
            studyStatus = "excluded",
            excludedOn = "2026-12-01",
            excludedReason = "manual",
            suspendedOn = "2026-11-01",
            buriedUntil = "2026-12-02"
        )
        val known = StudyStatus.set(question, "known", today)
        assertEquals("known", known.studyStatus)
        assertEquals(14, known.knownDays)
        assertEquals("2026-12-20", known.knownUntil)
        assertNull(known.excludedOn)
        assertEquals("", known.excludedReason)
        assertNull(known.suspendedOn)
        assertNull(known.buriedUntil)
        assertFalse(question.copy(studyStatus = "known").flagged)

        assertEquals("known", StudyStatus.effective(known, todayText))
        assertEquals("known", StudyStatus.effective(known, "2026-12-19"))
        assertEquals("active", StudyStatus.effective(known, "2026-12-20"))
    }

    @Test
    fun buryLastsUntilTomorrow() {
        val buried = StudyStatus.set(QuestionEntity(id = "q"), "buried", today)
        assertEquals("buried", buried.studyStatus)
        assertEquals("2026-12-07", buried.buriedUntil)
        assertEquals("buried", StudyStatus.effective(buried, todayText))
        assertEquals("active", StudyStatus.effective(buried, "2026-12-07"))
    }

    @Test
    fun suspendAndExcludeNeverExpire() {
        val suspended = StudyStatus.set(QuestionEntity(id = "q"), "suspended", today)
        val excluded = StudyStatus.set(QuestionEntity(id = "q"), "excluded", today)
        assertEquals("2026-12-06", suspended.suspendedOn)
        assertEquals("2026-12-06", excluded.excludedOn)
        assertEquals("manual", excluded.excludedReason)
        assertEquals("suspended", StudyStatus.effective(suspended, "2030-01-01"))
        assertEquals("excluded", StudyStatus.effective(excluded, "2030-01-01"))
    }

    @Test
    fun excludeKeepsACustomReason() {
        val excluded = StudyStatus.set(QuestionEntity(id = "q"), "excluded", today, reason = "retired from the deck")
        assertEquals("retired from the deck", excluded.excludedReason)
        val blank = StudyStatus.set(QuestionEntity(id = "q"), "excluded", today, reason = "   ")
        assertEquals("manual", blank.excludedReason)
    }

    @Test
    fun restoreClearsEveryStatusProperty() {
        val hidden = StudyStatus.set(QuestionEntity(id = "q"), "known", today)
        val active = StudyStatus.set(hidden, "active", today)
        assertEquals("active", active.studyStatus)
        assertEquals(0, active.knownDays)
        assertNull(active.knownUntil)
        assertNull(active.excludedOn)
        assertEquals("", active.excludedReason)
        assertNull(active.suspendedOn)
        assertNull(active.buriedUntil)
        assertEquals("active", StudyStatus.effective(active, todayText))
    }

    @Test
    fun knownDaysAreClampedToThePluginRange() {
        assertEquals(14, StudyStatus.normalizeDays(null))
        assertEquals(14, StudyStatus.normalizeDays(0))
        assertEquals(7, StudyStatus.normalizeDays(7))
        assertEquals(3650, StudyStatus.normalizeDays(5000))
    }

    @Test
    fun summariesAndNoticesUseThePluginWording() {
        val known = StudyStatus.set(QuestionEntity(id = "q"), "known", today)
        assertEquals("Known until 2026-12-20", StudyStatus.summary(known, todayText))
        assertEquals("Known for 14 days (until 2026-12-20).", StudyStatus.notice(known, todayText))

        val buried = StudyStatus.set(QuestionEntity(id = "q"), "buried", today)
        assertEquals("Buried until 2026-12-07", StudyStatus.summary(buried, todayText))
        assertEquals("Buried for today. It returns tomorrow (2026-12-07).", StudyStatus.notice(buried, todayText))

        val excluded = StudyStatus.set(QuestionEntity(id = "q"), "excluded", today)
        assertEquals("Excluded on 2026-12-06", StudyStatus.summary(excluded, todayText))
        assertEquals("Excluded from practice. Restore it from Hidden items.", StudyStatus.notice(excluded, todayText))

        assertEquals("Restored to practice.", StudyStatus.notice(QuestionEntity(id = "q"), todayText))
        assertEquals("", StudyStatus.summary(known, "2026-12-20"))
    }

    @Test
    fun hiddenQuestionsLeaveTheQueueUntilTheyExpire() {
        val questions = listOf(
            QuestionEntity(id = "suspended", studyStatus = "suspended"),
            QuestionEntity(id = "excluded", studyStatus = "excluded"),
            QuestionEntity(id = "known", studyStatus = "known", knownUntil = "2026-12-20"),
            QuestionEntity(id = "buried", studyStatus = "buried", buriedUntil = "2026-12-07"),
            QuestionEntity(id = "expired", studyStatus = "known", knownUntil = "2026-12-05", attempts = 1, nextReview = "2026-12-01"),
            QuestionEntity(id = "active")
        )
        val queue = QuestionQueue.build(questions, SessionMode.SMART, todayText, 20)
        assertEquals(setOf("expired", "active"), queue.map { it.id }.toSet())
        assertTrue(QuestionQueue.isDue(questions[4], todayText))
        assertEquals(1, QuestionQueue.newCount(questions, todayText))
    }
}
