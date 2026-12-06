package com.mcq_tracker

import com.mcq_tracker.importer.NoteImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImporterTest {
    private fun entry(path: String, body: String) = NoteImporter.Entry(path, body)

    private val question = """
        ---
        course: Biology
        skill: Cells
        question_type: mcq
        answer: B
        ---

        ## Question
        Which organelle makes ATP?

        ## Answer Choices
        - A. Nucleus
        - B. Mitochondrion
    """.trimIndent()

    @Test
    fun importsAQuestionNoteWithItsProperties() {
        val result = NoteImporter.import(listOf(entry("vault/q1.md", question)))
        assertEquals(1, result.questions.size)
        val q = result.questions.first()
        assertEquals("q1", q.id)
        assertEquals("Biology", q.course)
        assertEquals("Cells", q.skill)
        assertEquals("B", q.answer)
        assertEquals(2, q.choices.size)
        assertTrue(result.issues.isEmpty())
    }

    @Test
    fun skipsNotesThatAreNotQuestions() {
        val prose = "# Lecture 3\n\nSome notes about the cell cycle."
        val result = NoteImporter.import(listOf(entry("vault/lecture.md", prose)))
        assertEquals(0, result.questions.size)
        assertEquals(1, result.skipped.size)
    }

    @Test
    fun flagsQuestionsWithNoAnswerOrNoChoices() {
        val noAnswer = question.replace("answer: B\n", "")
        val result = NoteImporter.import(listOf(entry("vault/q1.md", noAnswer)))
        assertEquals(1, result.questions.size)
        assertTrue(result.issues.single().reasons.any { it == "No answer key" })

        val noChoices = """
            ---
            question_type: mcq
            answer: B
            ---

            ## Question
            Which organelle?
        """.trimIndent()
        val second = NoteImporter.import(listOf(entry("vault/q2.md", noChoices)))
        assertTrue(second.issues.single().reasons.contains("No answer choices"))
    }

    @Test
    fun duplicateIdsAreReportedOnce() {
        val result = NoteImporter.import(
            listOf(
                entry("vault/q1.md", question),
                entry("other/q1.md", question)
            )
        )
        assertEquals(1, result.questions.size)
        assertEquals(1, result.duplicates.size)
    }

    @Test
    fun stimulusIdBorrowsThePassageFromTheSourceNote() {
        val source = """
            ---
            question_type: mcq
            answer: A
            ---

            ## Stimulus

            A long passage about the cell cycle.

            ## Question
            What is the passage about?

            ## Answer Choices
            - A. The cell cycle
            - B. Photosynthesis
        """.trimIndent()
        val dependent = """
            ---
            question_type: mcq
            answer: B
            stimulus_id: passage
            ---

            ## Question
            Which phase comes next?

            ## Answer Choices
            - A. G1
            - B. S
        """.trimIndent()
        val result = NoteImporter.import(
            listOf(
                entry("vault/passage.md", source),
                entry("vault/q2.md", dependent)
            )
        )
        val borrowed = result.questions.first { it.id == "q2" }
        assertEquals("A long passage about the cell cycle.", borrowed.stimulus)
    }

    @Test
    fun matchingNotesAreNotFlaggedForMissingAnswer() {
        val text = """
            ---
            question_type: matching
            ---

            ## Question
            Match the terms.

            ## Pairs
            - Osmosis :: water movement
            - Diffusion :: solute movement
        """.trimIndent()
        val result = NoteImporter.import(listOf(entry("vault/match.md", text)))
        assertEquals(1, result.questions.size)
        assertTrue(result.issues.isEmpty())
    }
}
