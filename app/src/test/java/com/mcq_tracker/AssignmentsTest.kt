package com.mcq_tracker

import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.Assignments.Assignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignmentsTest {
    private fun assignment(
        title: String = "Problem set",
        course: String = "BIOL 201",
        type: String = "homework",
        due: String = "2026-12-06",
        status: String = "graded",
        points: Double? = 100.0,
        earned: Double? = 90.0,
        weight: Double = 1.0,
        estimate: Int = 0,
        category: String = ""
    ): Assignment = Assignments.normalizeAssignment(
        Assignment(
            id = title,
            title = title,
            course = course,
            type = type,
            category = category,
            due = due,
            status = status,
            points = points,
            earned = earned,
            weight = weight,
            estimate = estimate
        )
    )!!

    @Test
    fun `type aliases statuses dates and scores follow the plugin`() {
        assertEquals("test", Assignments.normalizeType("Midterm"))
        assertEquals("project", Assignments.normalizeType("paper"))
        assertEquals("other", Assignments.normalizeType("something else"))
        assertEquals("submitted", Assignments.normalizeStatus("done"))
        assertEquals("in-progress", Assignments.normalizeStatus("doing"))
        assertEquals("submitted", Assignments.normalizeStatus("", checked = true))
        assertEquals("2026-11-02", Assignments.normalizeDate("2026/11/2"))
        assertEquals("2026-11-02", Assignments.normalizeDate("Due 2026-11-02"))
        assertEquals("", Assignments.normalizeDate("not a date"))
        assertEquals(90.0, assignment().percent!!, 0.001)
        assertEquals(0.0, assignment(status = "missing").percent!!, 0.001)
        assertNull(assignment(status = "excused").percent)
        assertEquals("Test", Assignments.typeLabel("midterm"))
    }

    @Test
    fun `weighted category grades exclude ungraded work and compute the final target`() {
        val assignments = listOf(
            assignment("Homework 1", earned = 90.0, weight = 1.0),
            assignment("Homework 2", earned = 80.0, weight = 1.0),
            assignment("Quiz 1", type = "quiz", earned = 70.0),
            assignment("Ungraded", status = "submitted", earned = null),
            assignment("Excused", status = "excused", earned = null)
        )
        val row = Assignments.courseRow(Assignments.Settings(), "BIOL 201", assignments)

        assertEquals(85.0, row.categories.first { it.id == "homework" }.percent!!, 0.001)
        assertEquals(3, row.categories.first { it.id == "homework" }.assignments)
        assertEquals(2, row.categories.first { it.id == "homework" }.graded)
        assertEquals(70.0, row.categories.first { it.id == "quiz" }.percent!!, 0.001)
        assertEquals(78.3, row.current!!, 0.001)
        assertEquals("C+", row.letter)
        assertEquals(2.3, row.gpaPoints!!, 0.001)
        assertEquals(136.8, row.neededFinal!!, 0.001)
    }

    @Test
    fun `missing work counts as zero and excused work does not count`() {
        val row = Assignments.courseRow(
            Assignments.Settings(),
            "BIOL 201",
            listOf(
                assignment("Good", earned = 90.0),
                assignment("Missing", status = "missing", earned = null),
                assignment("Excused", status = "excused", earned = null)
            )
        )

        assertEquals(2, row.categories.first { it.id == "homework" }.assignments)
        assertEquals(45.0, row.categories.first { it.id == "homework" }.percent!!, 0.001)
        assertEquals(45.0, row.current!!, 0.001)
    }

    @Test
    fun `assignment weights are the fallback when every category weight is zero`() {
        val settings = Assignments.Settings(categories = Assignments.DEFAULT_CATEGORIES.map { it.copy(weight = 0.0) })
        val row = Assignments.courseRow(
            settings,
            "BIOL 201",
            listOf(
                assignment("Heavy", earned = 100.0, weight = 3.0),
                assignment("Light", earned = 0.0, weight = 1.0)
            )
        )

        assertEquals(75.0, row.current!!, 0.001)
        assertEquals("C", row.letter)
    }

    @Test
    fun `gpa is credit weighted and unweighted gpa is separate`() {
        val assignments = listOf(
            assignment("A", course = "BIOL 201", earned = 95.0),
            assignment("B", course = "CHEM 101", earned = 83.0)
        )
        val settings = Assignments.Settings(
            courses = listOf(
                Assignments.CourseConfig("BIOL 201", credits = 3.0),
                Assignments.CourseConfig("CHEM 101", credits = 4.0)
            )
        )
        val stats = Assignments.stats(assignments, settings, "2026-12-06")

        assertEquals(3.43, stats.gpa!!, 0.001)
        assertEquals(3.5, stats.unweightedGpa!!, 0.001)
        assertEquals(7.0, stats.credits, 0.001)
        assertEquals(2, stats.gradedCourses)
    }

    @Test
    fun `workload buckets overdue today tomorrow and the next seven days`() {
        val rows = listOf(
            assignment("Overdue", due = "2026-12-05", status = "todo", earned = null, estimate = 30),
            assignment("Today", due = "2026-12-06", status = "todo", earned = null, estimate = 20),
            assignment("Tomorrow", due = "2026-12-07", status = "todo", earned = null, estimate = 40),
            assignment("Three days", due = "2026-12-09", status = "todo", earned = null, estimate = 10),
            assignment("Ten days", due = "2026-12-16", status = "todo", earned = null, estimate = 60),
            assignment("No estimate", due = "2026-12-07", status = "todo", earned = null, estimate = 0)
        )
        val work = Assignments.workload(rows, "2026-12-06")

        assertEquals(20, work.todayMinutes)
        assertEquals(40, work.tomorrowMinutes)
        assertEquals(70, work.weekMinutes)
        assertEquals(30, work.overdueMinutes)
        assertEquals(160, work.total)
        assertEquals(listOf("2026-12-06", "2026-12-07", "2026-12-09"), work.byDay.map { it.date })
    }

    @Test
    fun `due state labels and task sorting use open then due then title`() {
        val today = "2026-12-06"
        assertEquals("1 day overdue", Assignments.dueState(assignment(due = "2026-12-05"), today).label)
        assertEquals("Due today", Assignments.dueState(assignment(due = today), today).label)
        assertEquals("Due tomorrow", Assignments.dueState(assignment(due = "2026-12-07"), today).label)
        assertEquals("Due in 7 days", Assignments.dueState(assignment(due = "2026-12-13"), today).label)
        assertEquals("No date", Assignments.dueState(assignment(due = ""), today).label)

        val openB = assignment("B", due = "2026-12-07", status = "todo", earned = null)
        val openA = assignment("A", due = "2026-12-07", status = "todo", earned = null)
        val done = assignment("Done", due = "2026-12-01", status = "submitted", earned = 100.0)
        assertEquals(listOf("A", "B"), Assignments.tasksForFilter(listOf(openB, done, openA), "open").map { it.title })
        assertEquals(listOf("Done"), Assignments.tasksForFilter(listOf(openB, done, openA), "graded").map { it.title })
    }

    @Test
    fun `course settings override target final weight and credits`() {
        val settings = Assignments.Settings(
            targetGrade = 90.0,
            finalWeight = 20.0,
            courses = listOf(Assignments.CourseConfig("BIOL 201", credits = 4.0, target = 95.0, finalWeight = 30.0))
        )
        assertEquals(95.0, Assignments.courseTarget(settings, "biol 201"), 0.001)
        assertEquals(30.0, Assignments.courseFinalWeight(settings, "BIOL 201"), 0.001)
        assertEquals(4.0, Assignments.courseCredits(settings, "BIOL 201"), 0.001)
        assertEquals(90.0, Assignments.courseTarget(settings, "CHEM 101"), 0.001)
    }

    @Test
    fun `create and update require a title and course`() {
        assertNull(
            Assignments.createAssignment("", "Biology", "homework", "", "todo", "", "", "", "", "a", 1L)
        )
        assertNull(
            Assignments.createAssignment("Essay", "", "homework", "", "todo", "", "", "", "", "a", 1L)
        )
        val created = Assignments.createAssignment(
            "Essay", "Biology", "paper", "2026/12/07", "in progress", "100", "88", "2", "1h 30m", "a", 1L
        )!!
        assertEquals("project", created.type)
        assertEquals("2026-12-07", created.due)
        assertEquals(90, created.estimate)
        assertEquals(88.0, created.percent!!, 0.001)

        val updated = Assignments.updateAssignment(
            created, "Essay 2", "Biology", "exam", "2026-12-08", "graded", "100", "95", "1", "", 2L
        )!!
        assertEquals("a", updated.id)
        assertEquals("Essay 2", updated.title)
        assertEquals("exam", updated.type)
        assertEquals(95.0, updated.percent!!, 0.001)
        assertEquals(2L, updated.updatedAt)
    }

    @Test
    fun `settings normalize categories and courses with plugin bounds`() {
        val normalized = Assignments.normalizeSettings(
            Assignments.Settings(
                targetGrade = 150.0,
                finalWeight = -4.0,
                categories = listOf(Assignments.Category("homework", "Wrong label", 150.0)),
                courses = listOf(
                    Assignments.CourseConfig(" Biology ", credits = 99.0, target = 120.0, finalWeight = -1.0),
                    Assignments.CourseConfig("biology", credits = 1.0)
                )
            )
        )

        assertEquals(100.0, normalized.targetGrade, 0.001)
        assertEquals(0.0, normalized.finalWeight, 0.001)
        assertEquals(100.0, normalized.categories.first { it.id == "homework" }.weight, 0.001)
        assertEquals("Homework", normalized.categories.first { it.id == "homework" }.label)
        assertEquals(1, normalized.courses.size)
        assertEquals(30.0, normalized.courses.single().credits, 0.001)
        assertEquals(100.0, normalized.courses.single().target!!, 0.001)
        assertEquals(0.0, normalized.courses.single().finalWeight!!, 0.001)
    }

    @Test
    fun `empty stats have no grade and no workload`() {
        val stats = Assignments.stats(emptyList(), Assignments.Settings(), "2026-12-06")
        assertNull(stats.gpa)
        assertEquals(0, stats.summary.total)
        assertTrue(stats.courses.isEmpty())
        assertEquals(0, stats.workload.total)
        assertNotNull(Assignments.letterForPercent(93.0))
    }
}
