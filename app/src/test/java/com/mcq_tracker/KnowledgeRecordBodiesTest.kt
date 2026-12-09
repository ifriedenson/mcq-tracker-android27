package com.mcq_tracker

import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.KnowledgeRecord
import com.mcq_tracker.importer.NoteBodies
import com.mcq_tracker.importer.NoteImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeRecordBodiesTest {
    private val body = """
        ## Light reactions

        **Chlorophyll**: the green pigment that absorbs light.

        The thylakoid membrane holds the photosystems.

        ${'$'}${'$'}6CO_2 + 6H_2O \rightarrow C_6H_{12}O_6${'$'}${'$'}
    """.trimIndent()

    private fun question(
        id: String = "Q1",
        noteBody: String = body,
        skill: String = "Light reactions",
        attempts: Int = 0,
        correct: Int = 0
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        course = "Biology",
        skill = skill,
        path = "Notes/$id.md",
        sourcePath = "Notes/$id.md",
        noteBody = noteBody,
        attempts = attempts,
        correctCount = correct
    )

    private fun note(path: String = "Imports/Biology/Photosynthesis.md") = ImportedNoteStore.Note(
        id = path,
        path = path,
        title = "Photosynthesis",
        body = "## Light reactions\n\n**Chlorophyll**: green pigment.",
        tags = emptyList(),
        created = "",
        service = "Notion",
        url = "",
        folder = "Imports/Notion",
        importedAt = 1L
    )

    @Test
    fun `a question body yields its heading definition term and formula`() {
        val concepts = KnowledgeRecord.extract(body, "Q-Q1", "Notes/Q1.md")
        assertEquals(
            listOf("Light reactions", "Chlorophyll", "6CO2 + 6H2O \\rightarrow C6H12O6"),
            concepts.map { it.label }
        )
        assertEquals(listOf("heading", "definition", "formula"), concepts.map { it.kind })
    }

    @Test
    fun `the record indexes the note body kept with a question`() {
        val record = KnowledgeRecord.build(emptyList(), listOf(question()), "2026-12-09")
        assertEquals(3, record.concepts)
        assertTrue(record.hasConcepts)
        assertEquals(0, record.notes) // a question body is not a coverage row of its own
    }

    @Test
    fun `an empty body adds nothing`() {
        val record = KnowledgeRecord.build(emptyList(), listOf(question(noteBody = "")), "2026-12-09")
        assertEquals(0, record.concepts)
        assertFalse(record.hasConcepts)
    }

    @Test
    fun `a label in both a note and a question body is counted once`() {
        val record = KnowledgeRecord.build(listOf(note()), listOf(question()), "2026-12-09")
        // Light reactions and Chlorophyll come from the note; the formula from the question body.
        assertEquals(3, record.concepts)
        assertEquals(1, record.notes)
    }

    @Test
    fun `the attach step copies the matching entry text by id`() {
        val rows = listOf(question(id = "Q1", noteBody = ""))
        val entries = listOf(NoteImporter.Entry("Notes/Q1.md", body, ""))
        val attached = NoteBodies.attach(rows, entries)
        assertEquals(body, attached.single().noteBody)
    }

    @Test
    fun `attach leaves a row without a matching entry alone`() {
        val rows = listOf(question(id = "Q2", noteBody = ""))
        val entries = listOf(NoteImporter.Entry("Notes/Q1.md", body, ""))
        assertEquals("", NoteBodies.attach(rows, entries).single().noteBody)
    }
}
