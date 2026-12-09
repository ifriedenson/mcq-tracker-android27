package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.NoteMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteWriteBackTest {
    private val note = """
        ---
        question_id: q-1
        course: Biology
        skill: Photosynthesis
        answer: B
        result: incorrect
        attempts: 0
        correct_count: 0
        streak: 0
        next_review: ""
        interval: 0
        time_spent_total: 0
        history:
          - "2026-01-01|A|wrong"
        ---

        ## Question

        Which organelle makes ATP?

        ## Answer Choices

        - A. Nucleus
        - B. Mitochondrion

        ## Answer

        > **Correct Answer: B**

        My teacher's note stays here.
    """.trimIndent()

    private val tracked = QuestionEntity(
        id = "q-1",
        course = "Biology",
        skill = "Photosynthesis",
        answer = "B",
        attempts = 3,
        correctCount = 2,
        streak = 1,
        nextReview = "2026-12-15",
        intervalDays = 3,
        timeSpentTotal = 95,
        lastAnswer = "B",
        lastConfidence = 2,
        lastErrorType = "Careless",
        skipCount = 1,
        lastSkipped = "2026-12-01",
        dateAttempted = "2026-12-09",
        firstAttempted = "2026-12-01",
        flagged = true,
        needsFixing = true,
        studyStatus = "active",
        knownDays = 0,
        historyJson = "2026-12-09|B|wrong\n2026-12-10|B|right",
        path = "Questions/q-1.md",
        sourceUri = "content://docs/Questions/q-1.md"
    )

    @Test
    fun theBodyAndUnrelatedPropertiesAreKept() {
        val updated = NoteMarkdown.writeBack(note, tracked)

        assertTrue(updated.contains("Which organelle makes ATP?"))
        assertTrue(updated.contains("- B. Mitochondrion"))
        assertTrue(updated.contains("> **Correct Answer: B**"))
        assertTrue(updated.contains("My teacher's note stays here."))
        assertTrue(updated.contains("course: Biology"))
        assertTrue(updated.contains("skill: Photosynthesis"))
        assertTrue(updated.contains("question_id: q-1"))
    }

    @Test
    fun trackedPropertiesAreReplacedOnceAndNotDuplicated() {
        val updated = NoteMarkdown.writeBack(note, tracked)

        assertEquals(1, Regex("^attempts:", RegexOption.MULTILINE).findAll(updated).count())
        assertEquals(1, Regex("^history:", RegexOption.MULTILINE).findAll(updated).count())
        assertTrue(updated.contains("attempts: 3"))
        assertTrue(updated.contains("correct_count: 2"))
        assertTrue(updated.contains("streak: 1"))
        assertTrue(updated.contains("interval: 3"))
        assertTrue(updated.contains("next_review: \"2026-12-15\""))
        assertTrue(updated.contains("result: \"\""))
        assertTrue(updated.contains("flagged: true"))
        assertTrue(updated.contains("time_spent_total: 95"))
    }

    @Test
    fun oldHistoryRowsAreReplacedByTheNewOnes() {
        val once = NoteMarkdown.writeBack(note, tracked)
        val twice = NoteMarkdown.writeBack(note, tracked.copy(attempts = 4))

        assertFalse(once.contains("2026-01-01|A|wrong"))
        assertTrue(once.contains("2026-12-09|B|wrong"))
        assertTrue(once.contains("2026-12-10|B|right"))
        assertEquals(1, Regex("^history:", RegexOption.MULTILINE).findAll(twice).count())
        assertEquals(2, Regex("^  - \"", RegexOption.MULTILINE).findAll(twice).count())
        assertTrue(twice.contains("attempts: 4"))
    }

    @Test
    fun theWrittenNoteParsesBackToTheStoredValues() {
        val parsed = NoteMarkdown.parseQuestion("Questions/q-1.md", NoteMarkdown.writeBack(note, tracked))

        assertEquals("q-1", parsed?.id)
        assertEquals(3, parsed?.attempts)
        assertEquals(2, parsed?.correctCount)
        assertEquals(1, parsed?.streak)
        assertEquals("2026-12-15", parsed?.nextReview)
        assertEquals(3, parsed?.intervalDays)
        assertEquals(95, parsed?.timeSpentTotal)
        assertEquals("B", parsed?.lastAnswer)
        assertEquals(2, parsed?.lastConfidence)
        assertEquals("Careless", parsed?.lastErrorType)
        assertEquals(1, parsed?.skipCount)
        assertEquals("2026-12-01", parsed?.firstAttempted)
        assertEquals(true, parsed?.flagged)
        assertEquals(true, parsed?.needsFixing)
        assertEquals("2026-12-09|B|wrong\n2026-12-10|B|right", parsed?.historyJson)
        assertTrue(parsed?.stem.orEmpty().contains("Which organelle"))
    }

    @Test
    fun aNoteWithoutFrontmatterGetsOnlyTheTrackedBlock() {
        val plain = """
            ## Question

            Name the powerhouse of the cell.

            ## Answer

            > **Correct Answer: Mitochondria**
        """.trimIndent()

        val updated = NoteMarkdown.writeBack(plain, tracked)

        assertTrue(updated.startsWith("---"))
        assertTrue(updated.contains("attempts: 3"))
        assertTrue(updated.contains("Name the powerhouse of the cell."))
        assertTrue(updated.contains("> **Correct Answer: Mitochondria**"))
        assertEquals(2, Regex("^---$", RegexOption.MULTILINE).findAll(updated).count())
    }

    @Test
    fun aSecondWriteIsStable() {
        val once = NoteMarkdown.writeBack(note, tracked)
        val twice = NoteMarkdown.writeBack(once, tracked)

        assertEquals(once, twice)
    }
}
