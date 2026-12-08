package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.CardScheduler
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.InsightsOverview
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.domain.StudyWorkspace
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsOverviewTest {
    private fun question(
        id: String,
        course: String = "Biology",
        attempts: Int = 0,
        correct: Int = 0,
        nextReview: String? = null,
        history: List<String> = emptyList(),
        studyStatus: String = "active"
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        course = course,
        skill = "Cells",
        attempts = attempts,
        correctCount = correct,
        nextReview = nextReview,
        studyStatus = studyStatus,
        historyJson = history.joinToString("\n")
    )

    private fun card(
        id: String,
        course: String = "Biology",
        attempts: Int = 0,
        nextReview: String = "",
        fsrs: String = "",
        history: String = "[]"
    ) = Flashcards.normalizeCard(
        Flashcards.Card(
            id = id,
            title = id,
            course = course,
            front = "Front $id",
            back = "Back $id",
            attempts = attempts,
            nextReview = nextReview,
            fsrs = fsrs,
            historyJson = history
        )
    )!!

    @Test
    fun `grade snapshot uses the plugin letters and keeps practice separate from gradebook`() {
        val questions = listOf(
            question("a", attempts = 10, correct = 9),
            question("b", course = "Chemistry", attempts = 5, correct = 2),
            question("c", course = "", attempts = 4, correct = 1)
        )
        val settings = Assignments.Settings(
            courses = listOf(Assignments.CourseConfig("Biology", credits = 4.0))
        )
        val rows = listOf(
            Assignments.Assignment(
                id = "hw",
                title = "Homework",
                course = "Biology",
                type = "homework",
                category = "homework",
                status = "graded",
                percent = 90.0
            )
        )
        val stats = Assignments.stats(rows, settings, "2026-12-06")
        val snapshot = InsightsOverview.gradeSnapshot(questions, stats)
        assertEquals(19, snapshot.overallAttempts)
        assertEquals("D", snapshot.overallGrade)
        assertEquals(0.6315, snapshot.overallAccuracy!!, 0.001)
        assertEquals(listOf("No course", "Chemistry", "Biology"), snapshot.practiceCourses.map { it.course })
        assertEquals(listOf("F", "F", "A"), snapshot.practiceCourses.map { it.grade })
        assertTrue(snapshot.hasGradebook)
        assertEquals(1, snapshot.gradedCourses)
        assertEquals("A-", snapshot.gradebook.first().letter)
        assertEquals(3.7, snapshot.gpa!!, 0.001)
    }

    @Test
    fun `due load counts only the next seven days and studyability`() {
        val questions = listOf(
            question("due", attempts = 1, nextReview = "2026-12-07"),
            question("later", attempts = 1, nextReview = "2026-12-20"),
            question("hidden", attempts = 1, nextReview = "2026-12-08", studyStatus = "excluded")
        )
        val cards = listOf(
            card("a", attempts = 1, nextReview = "2026-12-08"),
            card("b", attempts = 1, nextReview = "2026-12-09")
        )
        val load = InsightsOverview.dueLoad(questions, cards, "2026-12-06")
        assertEquals(7, load.days.size)
        assertEquals(3, load.total)
        assertEquals(1, load.days.first { it.date == "2026-12-07" }.count)
        assertEquals(1, load.days.first { it.date == "2026-12-08" }.count)
        assertEquals(1, load.days.first { it.date == "2026-12-09" }.count)
        assertEquals(3, load.activeDays)
    }

    @Test
    fun `heatmap adds study minutes questions and card reviews`() {
        val sessions = listOf(
            StudyLog.Session(id = "s", date = "2026-12-06", minutes = 45),
            StudyLog.Session(id = "old", date = "2026-11-30", minutes = 10)
        )
        val questions = listOf(
            question("q", history = listOf("2026-12-06T10:00:00|correct|10|A|2||"))
        )
        val cards = listOf(
            card("c", history = "[{\"when\":\"2026-12-06T11:00:00\",\"grade\":\"good\",\"correct\":true}]")
        )
        val weeks = InsightsOverview.heatmap(sessions, questions, cards, "2026-12-06")
        assertEquals(12, weeks.size)
        val today = weeks.flatMap { it.days }.first { it.date == "2026-12-06" }
        assertEquals(45, today.minutes)
        assertEquals(2, today.attempts)
        assertEquals(3, today.level)
        val monday = weeks.flatMap { it.days }.first { it.date == "2026-11-30" }
        assertEquals(10, monday.minutes)
    }

    @Test
    fun `memory now counts only FSRS cards with a stability estimate`() {
        val reviewed = CardScheduler.fsrsResult("", 3, LocalDateTime.parse("2026-11-01T12:00:00"), 0.9)
        val fsrs = card("f", fsrs = reviewed.encoded)
        val plain = card("plain")
        val memory = InsightsOverview.memory(listOf(fsrs, plain), "2026-12-06", LocalDateTime.parse("2026-12-06T12:00:00"))
        assertEquals(1, memory.cards)
        assertNotNull(memory.now)
        assertTrue(memory.now!! in 0.0..1.0)
        assertNull(InsightsOverview.memory(listOf(plain), "2026-12-06", LocalDateTime.parse("2026-12-06T12:00:00")).now)
    }

    @Test
    fun `exam uses the nearest planner exam with local readiness and mastery`() {
        val plan = StudyWorkspace.Plan(
            id = "p",
            course = "Biology",
            examDate = "2026-12-10",
            targetPasses = 2,
            topics = listOf(
                StudyWorkspace.Topic("a", "Cells", passes = 2, targetPasses = 2),
                StudyWorkspace.Topic("b", "Genes", passes = 0, targetPasses = 2)
            )
        )
        val workspace = StudyWorkspace.State(plans = listOf(plan))
        val questions = listOf(
            question("one", attempts = 2, correct = 2),
            question("two", attempts = 2, correct = 0)
        )
        val exam = InsightsOverview.exam(workspace, questions, emptyList(), emptyList(), emptyList(), "2026-12-06")
        assertNotNull(exam)
        assertEquals("Biology", exam!!.course)
        assertEquals(4, exam.daysLeft)
        assertEquals(1, exam.masteredTopics)
        assertEquals(2, exam.declaredTopics)
        assertEquals(50, exam.masteryPct)
        assertTrue(exam.readiness!! in 0..100)
    }

    @Test
    fun `overview has no activity on an empty install`() {
        val overview = InsightsOverview.build(
            questions = emptyList(),
            cards = emptyList(),
            assignments = emptyList(),
            assignmentSettings = Assignments.Settings(),
            workspace = StudyWorkspace.State(),
            readings = emptyList(),
            sessions = emptyList(),
            today = "2026-12-06"
        )
        assertFalse(overview.hasActivity)
        assertEquals(0, overview.dueLoad.total)
        assertEquals(0, overview.health.total)
        assertNull(overview.exam)
        assertEquals(0, overview.cardsTotal)
    }
}
