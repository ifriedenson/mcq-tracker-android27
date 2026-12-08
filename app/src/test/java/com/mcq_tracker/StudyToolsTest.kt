package com.mcq_tracker

import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyToolsTest {
    @Test
    fun `goal normalization uses the plugin target and completion rules`() {
        val goal = StudyWorkspace.createStudyGoal("  Finish unit 3  ", "Biology", "0", "2026-12-20", 1000L)!!

        assertEquals("Finish unit 3", goal.title)
        assertEquals(1, goal.targetMinutes)
        assertEquals(0, goal.minutes)
        assertFalse(goal.done)
        assertEquals("2026-12-20", goal.due)

        val completed = StudyWorkspace.normalizeGoal(goal.copy(minutes = 5))!!
        assertTrue(completed.done)
        assertEquals(5, completed.minutes)
        assertNull(StudyWorkspace.createStudyGoal("   ", "", "60", "", 1L))
    }

    @Test
    fun `goal summary and ordering match the plugin`() {
        val first = StudyWorkspace.createStudyGoal("No date", "", "60", "", 1000L)!!
        val earlier = StudyWorkspace.createStudyGoal("Earlier", "", "60", "2026-12-10", 2000L)!!
        val done = StudyWorkspace.createStudyGoal("Done", "", "30", "2026-12-01", 3000L)!!
            .let { it.copy(done = true, minutes = it.targetMinutes) }

        val summary = StudyWorkspace.goalSummary(listOf(first, earlier, done))
        assertEquals(3, summary.total)
        assertEquals(2, summary.open)
        assertEquals(1, summary.done)
        assertEquals(30, summary.minutes)
        assertEquals(150, summary.target)
        assertEquals(20, summary.percent)
        assertEquals(earlier.id, StudyWorkspace.openGoals(listOf(first, earlier, done)).first().id)
        assertEquals("1h", StudyWorkspace.formatStudyMinutes(60))
        assertEquals("1h 15m", StudyWorkspace.formatStudyMinutes(75))
        assertEquals("45m", StudyWorkspace.formatStudyMinutes(45))
        assertEquals(50, StudyWorkspace.goalPercent(earlier.copy(minutes = 30)))
        assertEquals(100, StudyWorkspace.goalPercent(earlier.copy(minutes = 90)))
    }

    @Test
    fun `topics split on commas and semicolons with case-insensitive de-duplication`() {
        assertEquals(
            listOf("glycolysis", "Krebs cycle", "ATP synthase"),
            StudyWorkspace.parseTopicList("glycolysis, Krebs cycle; glycolysis; ATP synthase")
        )
        assertEquals(emptyList<String>(), StudyWorkspace.parseTopicList(" ; , "))
    }

    @Test
    fun `bulk lecture lines report the plugin issue wording`() {
        val (lectures, issues) = StudyWorkspace.parseLectureLines(
            "Biology | 2026-12-05 | Cellular respiration | glycolysis, Krebs cycle\n" +
                "# ignored\n" +
                "Biology only\n" +
                " | not-a-date | No course",
            now = 5000L
        )

        assertEquals(1, lectures.size)
        assertEquals("Cellular respiration", lectures.single().title)
        assertEquals(listOf("glycolysis", "Krebs cycle"), lectures.single().topicList)
        assertEquals(
            listOf(
                "Line 3: use Course | YYYY-MM-DD | Lecture title.",
                "Line 4: add a course, a real YYYY-MM-DD date and a title."
            ),
            issues
        )
    }

    @Test
    fun `next lecture uses today and title order`() {
        val first = StudyWorkspace.createLecture("Biology", "2026-12-06", "B cells", "", 1L)!!
        val second = StudyWorkspace.createLecture("Biology", "2026-12-06", "A cells", "", 2L)!!
        val past = StudyWorkspace.createLecture("Biology", "2026-12-05", "Past", "", 3L)!!

        assertEquals(second.id, StudyWorkspace.nextLecture(listOf(first, second, past), "2026-12-06")!!.id)
        assertNull(StudyWorkspace.nextLecture(listOf(past), "2026-12-06"))
    }

    @Test
    fun `exam goal follows the active plan`() {
        val plan = StudyWorkspace.Plan(id = "p", course = "Biology", examDate = "2026-12-16")
        val goal = StudyWorkspace.examGoalFromPlan(plan, "2026-12-06", 1000L)!!

        assertEquals("Biology exam prep", goal.title)
        assertEquals("Biology", goal.course)
        assertEquals(450, goal.targetMinutes)
        assertEquals("2026-12-16", goal.due)
    }

    @Test
    fun `Cornell parser reads cues notes margins and summary`() {
        val parsed = Cornell.parse(
            """
            Title: Cellular respiration
            Course: Biology
            Cue: Where does glycolysis happen?
            Note: In the cytoplasm.
            Margin: Key term: glycolysis
            Cue: What carries electrons?
            Note: NADH and FADH2.
            Summary: Respiration converts glucose into ATP.
            """.trimIndent()
        )

        assertTrue(parsed.valid)
        assertEquals("Cellular respiration", parsed.title)
        assertEquals("Biology", parsed.course)
        assertEquals(2, parsed.cues.size)
        assertEquals("Where does glycolysis happen?", parsed.cues[0].cue)
        assertEquals("In the cytoplasm.", parsed.cues[0].note)
        assertEquals("Key term: glycolysis", parsed.cues[0].margin)
        assertEquals(emptyList<String>(), parsed.issues)
    }

    @Test
    fun `Cornell parser reports missing cue and title`() {
        val parsed = Cornell.parse("Note: orphan\n\nCue: What?\nNote: Answer.")

        assertFalse(parsed.valid)
        assertTrue(parsed.issues.contains("Add a Cue: line before each Note: line."))
        assertTrue(parsed.issues.contains("Add a Title: line."))
    }

    @Test
    fun `Cornell template and generated note keep the plugin block shape`() {
        val template = Cornell.template("Cellular respiration", "Biology")
        assertTrue(template.startsWith("Title: Cellular respiration\nCourse: Biology\nCue: What is the main idea?"))
        assertTrue(template.contains("Summary: Summarise the note in two or three sentences."))

        val note = Cornell.buildNote("Cellular \"respiration\"", "Biology", "2026-12-06")
        assertTrue(note.startsWith("---\ncornell: true\ntitle: \"Cellular \\\"respiration\\\"\"\ncourse: \"Biology\"\ncreated: 2026-12-06\n---"))
        assertTrue(note.contains("```cornell-note"))
    }

    @Test
    fun `Cornell highlight terms keep explicit unique margin terms`() {
        assertEquals(
            listOf("glycolysis", "osmosis"),
            Cornell.highlightTerms("Key term: glycolysis; See: osmosis; Term: glycolysis")
        )
        assertEquals(emptyList<String>(), Cornell.highlightTerms("just a page number"))
    }

    @Test
    fun `lecture normalization keeps the compiled fields`() {
        val normalized = StudyWorkspace.normalize(
            StudyWorkspace.State(
                lectures = listOf(
                    StudyWorkspace.Lecture(
                        id = "l",
                        course = "Biology",
                        date = "2026-12-05",
                        title = "Cells",
                        topics = "ATP, membranes",
                        processedOn = "2026-12-06",
                        processedPath = "Notes/Cells.md"
                    )
                )
            )
        ).lectures.single()

        assertEquals(listOf("ATP", "membranes"), normalized.topicList)
        assertTrue(normalized.processed)
        assertEquals("2026-12-06", normalized.processedOn)
        assertEquals("Notes/Cells.md", normalized.processedPath)
        assertNotNull(normalized.id)
    }
}
