package com.mcq_tracker

import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.KnowledgeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeRecordTest {
    private fun note(
        path: String = "Imports/Biology/Photosynthesis.md",
        title: String = "Photosynthesis",
        body: String = "## Light reactions\n\n**Chlorophyll**: green pigment.\n\nThe stroma is the fluid around the thylakoids."
    ) = ImportedNoteStore.Note(
        id = path,
        path = path,
        title = title,
        body = body,
        tags = emptyList(),
        created = "",
        service = "Notion",
        url = "",
        folder = "Imports/Notion",
        importedAt = 1L
    )

    private fun question(
        id: String,
        sourcePath: String = "Imports/Biology/Photosynthesis.md",
        skill: String = "Light reactions",
        attempts: Int = 0,
        correct: Int = 0,
        nextReview: String? = null,
        result: String = "",
        error: String = "",
        history: List<String> = emptyList()
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        course = "Biology",
        skill = skill,
        sourcePath = sourcePath,
        attempts = attempts,
        correctCount = correct,
        nextReview = nextReview,
        result = result,
        lastErrorType = error,
        historyJson = history.joinToString("\n")
    )

    @Test
    fun `extracts headings definitions and bold terms deterministically`() {
        val concepts = KnowledgeRecord.extract(note().body, note().title, note().path)
        assertEquals(listOf("Light reactions", "Chlorophyll"), concepts.map { it.label })
        assertEquals(listOf("heading", "definition"), concepts.map { it.kind })
        assertEquals(concepts, KnowledgeRecord.extract(note().body, note().title, note().path))
    }

    @Test
    fun `linked evidence makes a concept known and due`() {
        val record = KnowledgeRecord.build(
            listOf(note()),
            listOf(
                question(
                    "a",
                    skill = "Light reactions",
                    attempts = 3,
                    correct = 3,
                    nextReview = "2026-12-05"
                )
            ),
            "2026-12-06"
        )
        assertEquals(1, record.notes)
        assertEquals(2, record.concepts)
        assertEquals(1, record.known)
        assertEquals(1, record.due)
        assertEquals(1, record.noteRows.first().known)
        assertEquals("developing", record.noteRows.first().band)
        assertEquals(0.5, record.noteRows.first().coverage, 0.001)
    }

    @Test
    fun `a question with no source link leaves concepts untested`() {
        val record = KnowledgeRecord.build(
            listOf(note()),
            listOf(question("a", sourcePath = "Vault/Elsewhere.md", skill = "Genetics", attempts = 2, correct = 2)),
            "2026-12-06"
        )
        assertEquals(0, record.known)
        assertTrue(record.weak.isEmpty())
        assertEquals(0, record.noteRows.first().tested)
    }

    @Test
    fun `misconceptions group by the plugin error label and list concepts`() {
        val record = KnowledgeRecord.build(
            listOf(note()),
            listOf(
                question(
                    "a",
                    skill = "Light reactions",
                    attempts = 2,
                    correct = 0,
                    result = "incorrect",
                    error = "content_gap",
                    history = listOf(
                        "2026-12-01T10:00:00|incorrect|10|A|2|content_gap|",
                        "2026-12-02T10:00:00|incorrect|10|A|2|content_gap|"
                    )
                )
            ),
            "2026-12-06"
        )
        assertEquals(1, record.misconceptions.size)
        assertEquals("Content gap", record.misconceptions.first().label)
        assertEquals(2, record.misconceptions.first().count)
        assertEquals(listOf("Light reactions"), record.misconceptions.first().concepts)
        assertEquals(1, record.weak.size)
        assertEquals(2, record.weak.first().incorrect)
    }

    @Test
    fun `an empty note list produces the honest empty record`() {
        val record = KnowledgeRecord.build(emptyList(), emptyList(), "2026-12-06")
        assertFalse(record.hasConcepts)
        assertEquals(0, record.notes)
        assertEquals(0, record.concepts)
    }
}
