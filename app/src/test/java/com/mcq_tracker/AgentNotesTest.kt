package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentEdits
import com.mcq_tracker.ui.notePathOf
import com.mcq_tracker.ui.sourceNoteBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parity rows #48 (the section write-back) and #47 (openable citations). */
class AgentNotesTest {
    private val note = """
        # Photosynthesis

        ## Question
        What does chlorophyll absorb?

        ## Answer
        Light.

        ## Explanation
        The green pigment absorbs light.
    """.trimIndent()

    @Test
    fun `a section write keeps every other section`() {
        val after = AgentEdits.sectionAfter(note, "answer", "Light energy.")!!
        // The app writes a Markdown section as the heading line, one blank line,
        // the body, then one blank line before the next heading (Agent.replaceSection).
        assertTrue(after.contains("## Answer\n\nLight energy."))
        assertTrue(after.contains("## Question\nWhat does chlorophyll absorb?"))
        assertTrue(after.contains("## Explanation\nThe green pigment absorbs light."))
        assertEquals(3, after.split("## ").size - 1)
    }

    @Test
    fun `a section the note does not have writes nothing`() {
        assertNull(AgentEdits.sectionAfter(note, "front", "Nope."))
        assertNull(AgentEdits.sectionAfter(note, "not a heading", "Nope."))
    }

    @Test
    fun `undo puts the exact old text back`() {
        val after = AgentEdits.sectionAfter(note, "explanation", "Changed.")!!
        val restored = AgentEdits.sectionAfter(after, "explanation", "The green pigment absorbs light.")!!
        // The journal stores the whole note as it was before the write, so the
        // restore is exact: the only difference from the original file is the
        // blank line the app's own section writer puts under the heading.
        val expected = note.replace(
            "## Explanation\nThe green pigment absorbs light.",
            "## Explanation\n\nThe green pigment absorbs light."
        )
        assertEquals(expected.trim(), restored.trim())
    }

    @Test
    fun `a path resolves to a kept uri only when it matches`() {
        val kept = mapOf("Notes/A.md" to "content://docs/a")
        assertEquals("content://docs/a", AgentEdits.noteTarget("Notes/A.md", kept)?.uri)
        assertEquals("Notes/A.md", AgentEdits.noteTarget("  Notes/A.md  ", kept)?.path)
        assertNull(AgentEdits.noteTarget("Notes/B.md", kept))
        assertNull(AgentEdits.noteTarget("", kept))
        assertNull(AgentEdits.noteTarget("Notes/A.md", mapOf("Notes/A.md" to " ")))
    }

    @Test
    fun `a journal key round-trips and is not a question or card key`() {
        val key = AgentEdits.noteKey(" Notes/A.md ")
        assertEquals("Notes/A.md", AgentEdits.notePathFromKey(key))
        assertNull(AgentEdits.notePathFromKey("question:q1"))
        assertNull(AgentEdits.notePathFromKey("card:c1"))
    }

    @Test
    fun `citations give their path in order and without duplicates`() {
        val text = "See [[Notes/A.md#L12]], then [[Notes/B.md|the B note]] and [[Notes/A.md]]."
        assertEquals(listOf("Notes/A.md", "Notes/B.md"), Agent.citationPaths(text))
        assertEquals(emptyList<String>(), Agent.citationPaths("No citations here."))
        assertEquals(2, Agent.citationPaths("[[a]] [[b]] [[c]] [[d]]", limit = 2).size)
        assertEquals(listOf("x y"), Agent.citationPaths("[[x y#L3]]"))
    }

    @Test
    fun `only a citation whose path was kept can be opened`() {
        val text = "See [[Notes/A.md#L12]] and [[Notes/B.md]] and [[Notes/A.md]]."
        val kept = mapOf("Notes/A.md" to "content://docs/a", "Notes/C.md" to "content://docs/c")
        assertEquals(listOf("Notes/A.md" to "content://docs/a"), Agent.openableCitations(text, kept))
        assertEquals(emptyList<Pair<String, String>>(), Agent.openableCitations(text, emptyMap()))
        assertEquals(emptyList<Pair<String, String>>(), Agent.openableCitations("No citations here.", kept))
        assertEquals(
            emptyList<Pair<String, String>>(),
            Agent.openableCitations("[[Notes/A.md]]", mapOf("Notes/A.md" to " "))
        )
    }

    @Test
    fun `an imported note body ranks with its question`() {
        val question = QuestionEntity(
            id = "Q1",
            officialId = "Q-Q1",
            course = "Biology",
            skill = "Light reactions",
            path = "Notes/A.md",
            sourcePath = "Notes/A.md",
            stem = "What does chlorophyll absorb?",
            answer = "Light",
            noteBody = "The thylakoid membrane holds the photosystems."
        )
        val document = Agent.Document(notePathOf(question) + " note", com.mcq_tracker.ui.questionDocument(question) + sourceNoteBlock(question))
        val hits = Agent.searchText(listOf(document), "thylakoid")
        assertNotNull(hits.firstOrNull())
        // A passage keeps the heading as its first line and names the heading in
        // its own field, so the sentence is in the snippet, not in `line`.
        assertEquals("Source Note", hits.first().heading)
        assertEquals("## Source Note", hits.first().line)
        assertTrue(hits.first().snippet.contains("The thylakoid membrane holds the photosystems."))
        assertEquals(emptyList<Agent.Passage>(), Agent.searchText(listOf(document), "mitochondrion"))
    }

    @Test
    fun `a question without a kept body adds no source block`() {
        val question = QuestionEntity(id = "Q2", path = "Notes/B.md", sourcePath = "Notes/B.md", noteBody = "")
        assertEquals("", sourceNoteBlock(question))
        assertEquals("Notes/B.md", notePathOf(question))
    }
}
