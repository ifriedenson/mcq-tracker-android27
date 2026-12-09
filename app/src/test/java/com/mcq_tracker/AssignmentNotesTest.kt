package com.mcq_tracker

import com.mcq_tracker.domain.AssignmentNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignmentNotesTest {
    private val note = """
        ---
        title: Unit 4 work
        course: BIOL 201
        ---

        # Unit 4

        - [ ] Read chapter 5 @due(2026-01-09) #reading
        - [x] Problem set 1
        * [ ] Lab report 📅 2026-01-12
        - plain bullet, not a task
        Some prose.
    """.trimIndent()

    @Test
    fun `checkbox lines become tasks with their due date`() {
        val tasks = AssignmentNotes.parseTasks(note)
        assertEquals(3, tasks.size)
        assertEquals("Read chapter 5", tasks[0].title)
        assertEquals("2026-01-09", tasks[0].due)
        assertEquals(false, tasks[0].done)
        assertEquals("Problem set 1", tasks[1].title)
        assertEquals(true, tasks[1].done)
        assertEquals("", tasks[1].due)
        assertEquals("Lab report", tasks[2].title)
        assertEquals("2026-01-12", tasks[2].due)
    }

    @Test
    fun `a note with no checkbox lines gives no tasks`() {
        assertTrue(AssignmentNotes.parseTasks("# Title\n\nJust prose.").isEmpty())
    }

    @Test
    fun `the course and title come from the frontmatter`() {
        assertEquals("BIOL 201", AssignmentNotes.noteCourse(note))
        assertEquals("Unit 4 work", AssignmentNotes.noteTitle(note))
        assertEquals("", AssignmentNotes.noteCourse("no frontmatter here"))
    }

    @Test
    fun `a done toggle rewrites one line and keeps every other line`() {
        val rewritten = AssignmentNotes.rewriteDone(note, "Read chapter 5", true)!!
        val before = note.lines()
        val after = rewritten.lines()
        assertEquals(before.size, after.size)
        for (index in before.indices) {
            if (before[index].contains("Read chapter 5")) {
                assertEquals("- [x] Read chapter 5 @due(2026-01-09) #reading", after[index])
            } else {
                assertEquals(before[index], after[index])
            }
        }
    }

    @Test
    fun `a done toggle can uncheck a task`() {
        val rewritten = AssignmentNotes.rewriteDone(note, "Problem set 1", false)!!
        assertTrue(rewritten.contains("- [ ] Problem set 1"))
        assertTrue(!rewritten.contains("- [x] Problem set 1"))
    }

    @Test
    fun `a task that is not in the note is not rewritten`() {
        assertNull(AssignmentNotes.rewriteDone(note, "Read chapter 9", true))
        assertNull(AssignmentNotes.rewriteDone(note, "   ", true))
    }

    @Test
    fun `carriage returns survive the rewrite`() {
        val crlf = "---\r\ncourse: CHEM 101\r\n---\r\n\r\n- [ ] Titration\r\n"
        val rewritten = AssignmentNotes.rewriteDone(crlf, "Titration", true)!!
        assertEquals("---\r\ncourse: CHEM 101\r\n---\r\n\r\n- [x] Titration\r\n", rewritten)
    }
}
