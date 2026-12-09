package com.mcq_tracker

import com.mcq_tracker.importer.NoteImporter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * #57: a question imported from a picked file keeps that file's URI, so the
 * Data screen can write the tracked properties back into the same note.
 */
class QuestionSourceUriTest {
    private val note = """
        ---
        question_id: q-1
        course: Biology
        answer: B
        ---

        ## Question

        Which organelle makes ATP?

        ## Answer Choices

        - A. Nucleus
        - B. Mitochondrion
    """.trimIndent()

    @Test
    fun aPickedFileKeepsItsDocumentUri() {
        val result = NoteImporter.import(
            listOf(NoteImporter.Entry("Questions/q-1.md", note, "content://docs/tree/Questions/q-1.md"))
        )

        assertEquals(1, result.questions.size)
        assertEquals("content://docs/tree/Questions/q-1.md", result.questions[0].sourceUri)
        assertEquals("Questions/q-1.md", result.questions[0].path)
    }

    @Test
    fun pastedTextAndSamplesHaveNoUri() {
        val result = NoteImporter.import(listOf(NoteImporter.Entry("pasted-note.md", note)))

        assertEquals("", result.questions[0].sourceUri)
    }

    @Test
    fun aBorrowedStimulusKeepsTheBorrowerUri() {
        val stimulus = """
            ---
            question_id: passage-1
            answer: A
            ---

            ## Stimulus

            Mitochondria have a double membrane.

            ## Question

            Read the passage.

            ## Answer Choices

            - A. A mitochondrion
            - B. A nucleus
        """.trimIndent()
        val borrower = """
            ---
            question_id: q-2
            stimulus_id: passage-1
            answer: A
            ---

            ## Question

            What does the passage describe?

            ## Answer Choices

            - A. A mitochondrion
            - B. A nucleus
        """.trimIndent()

        val result = NoteImporter.import(
            listOf(
                NoteImporter.Entry("Questions/passage-1.md", stimulus, "content://docs/Questions/passage-1.md"),
                NoteImporter.Entry("Questions/q-2.md", borrower, "content://docs/Questions/q-2.md")
            )
        )

        val borrowed = result.questions.first { it.id == "q-2" }
        assertEquals("content://docs/Questions/q-2.md", borrowed.sourceUri)
        assertEquals("Mitochondria have a double membrane.", borrowed.stimulus)
    }
}
