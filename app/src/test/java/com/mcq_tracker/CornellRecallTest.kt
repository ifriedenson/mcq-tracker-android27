package com.mcq_tracker

import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CornellRecallTest {
    private val items = listOf(
        Cornell.RecallItem("What is the main idea?", "The light reactions make ATP."),
        Cornell.RecallItem("Where does it happen?", "In the thylakoid membrane.")
    )

    @Test
    fun `a recall block round trips through the note`() {
        val note = Cornell.buildNote("Cellular respiration", "Biology", "2026-12-09", items)
        assertTrue(note.contains("```recall"))
        val parsed = Cornell.parseRecall(note)
        assertEquals(items, parsed.items)
        assertEquals(emptyList<String>(), parsed.issues)
    }

    @Test
    fun `a note without the block reads as empty and quiet`() {
        val note = Cornell.buildNote("Cellular respiration", "Biology", "2026-12-09")
        assertFalse(note.contains("```recall"))
        val parsed = Cornell.parseRecall(note)
        assertEquals(emptyList<Cornell.RecallItem>(), parsed.items)
        assertEquals(emptyList<String>(), parsed.issues)
    }

    @Test
    fun `a malformed block line is reported and the good items survive`() {
        val note = """
            # Note

            ```recall
            Q: What is the main idea?
            A: The light reactions make ATP.
            this line belongs to nothing
            Q: Where does it happen?
            A: In the thylakoid membrane.
            ```
        """.trimIndent()
        val parsed = Cornell.parseRecall(note)
        assertEquals(2, parsed.items.size)
        assertEquals(1, parsed.issues.size)
        assertTrue(parsed.issues.first().contains("belongs to nothing"))
    }

    @Test
    fun `a colon inside the answer is kept`() {
        val note = """
            ```recall
            Q: What is the ratio?
            A: It is 3:1 for chlorophyll a and b.
            ```
        """.trimIndent()
        val parsed = Cornell.parseRecall(note)
        assertEquals(1, parsed.items.size)
        assertEquals("It is 3:1 for chlorophyll a and b.", parsed.items.first().answer)
    }

    @Test
    fun `an item without an answer is reported`() {
        val parsed = Cornell.parseRecall("```recall\nQ: Only a question\n```")
        assertEquals(1, parsed.items.size)
        assertEquals("", parsed.items.first().answer)
        assertEquals(1, parsed.issues.size)
    }

    @Test
    fun `the note editor reads one item per line`() {
        assertEquals(
            listOf(
                Cornell.RecallItem("What is the main idea?", "The light reactions make ATP."),
                Cornell.RecallItem("A line without a bar", "")
            ),
            Cornell.parseRecallLines("What is the main idea? | The light reactions make ATP.\n\nA line without a bar")
        )
    }

    @Test
    fun `practice text spells out Answer so it is not read as a choice letter`() {
        val text = Cornell.practiceText(items, "Biology", "Photosynthesis")
        assertTrue(text.startsWith("Q: What is the main idea?\nAnswer: The light reactions make ATP."))
        assertTrue(text.contains("Course: Biology"))
        assertTrue(text.contains("Skill: Photosynthesis"))
        assertFalse(text.contains("\nA: "))
    }

    @Test
    fun `a recall result is kept once per note and item`() {
        val state = StudyWorkspace.State()
        val once = StudyWorkspace.recordRecall(state, "note-1", 0, "again", 1L)
        val twice = StudyWorkspace.recordRecall(once, "note-1", 0, "good", 2L)
        assertEquals(1, twice.recallResults.size)
        assertEquals("good", twice.recallResults.first().grade)
        assertEquals("good", StudyWorkspace.recallFor(twice, "note-1")[0])
        assertNull(StudyWorkspace.recallFor(twice, "note-2")[0])
        assertEquals(state, StudyWorkspace.recordRecall(state, "note-1", 0, "skip", 3L))
    }

    @Test
    fun `a lecture keeps its note path`() {
        val lecture = StudyWorkspace.createLecture(
            "Biology",
            "2026-12-09",
            "Photosynthesis",
            "light, dark",
            1L,
            "Course notes/Photosynthesis.md"
        )
        assertEquals("Course notes/Photosynthesis.md", lecture?.notePath)
        assertEquals(listOf("light", "dark"), lecture?.topicList)
        assertEquals("", StudyWorkspace.createLecture("Biology", "2026-12-09", "Photosynthesis", "x", 1L)?.notePath)
    }
}
