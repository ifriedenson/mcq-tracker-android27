package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.domain.TodayDashboard
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayDashboardTest {
    private val today = "2026-12-06"
    private val now = LocalDateTime.parse("2026-12-06T12:00:00")

    private fun question(
        id: String,
        course: String = "AP Biology",
        attempts: Int = 0,
        next: String? = null,
        correct: Int = 0,
        status: String = "active",
        flagged: Boolean = false,
        result: String = ""
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        course = course,
        skill = "Cells",
        attempts = attempts,
        nextReview = next,
        correctCount = correct,
        studyStatus = status,
        flagged = flagged,
        result = result
    )

    private fun card(
        id: String,
        deck: String = "General",
        course: String = "AP Biology",
        attempts: Int = 0,
        next: String = "",
        status: String = "active",
        kind: String = "card"
    ): Flashcards.Card = Flashcards.normalizeCard(
        Flashcards.Card(
            id = id,
            title = id,
            deck = deck,
            course = course,
            kind = kind,
            front = "Front $id",
            back = "Back $id",
            attempts = attempts,
            nextReview = next,
            studyStatus = status
        )
    )!!

    private fun assignment(
        id: String,
        due: String,
        estimate: Int,
        status: String = "todo",
        type: String = "homework",
        course: String = "AP Biology"
    ): Assignments.Assignment = Assignments.normalizeAssignment(
        Assignments.Assignment(
            id = id,
            title = "Assignment $id",
            course = course,
            type = type,
            category = "",
            due = due,
            estimate = estimate,
            status = status
        )
    )!!

    @Test
    fun `header counts visible due new and hidden and uses the plugin wording`() {
        val header = TodayDashboard.header(
            listOf(
                question("due", attempts = 1, next = "2026-12-05"),
                question("new"),
                question("later", attempts = 1, next = "2026-12-20"),
                question("hidden", status = "excluded")
            ),
            today
        )
        assertEquals(4, header.total)
        assertEquals(3, header.visible)
        assertEquals(1, header.hidden)
        assertEquals(1, header.due)
        assertEquals(1, header.fresh)
        assertEquals("1 due · 1 new · 3 questions · 1 hidden", header.text)
    }

    @Test
    fun `flashcard counts exclude hidden and follow the card scheduler`() {
        val cards = listOf(
            card("due", attempts = 1, next = "2026-12-05"),
            card("new"),
            card("later", attempts = 1, next = "2026-12-20"),
            card("hidden", status = "suspended")
        )
        val counts = TodayDashboard.flashcardCounts(cards, enabled = true, today = today, now = now)
        assertEquals(4, counts.total)
        assertEquals(1, counts.due)
        assertEquals(1, counts.fresh)
        assertEquals(2, counts.dueOrNew)
    }

    @Test
    fun `due queue merges questions and cards due before new and caps the whole list`() {
        val questions = listOf(
            question("qDue", attempts = 1, next = "2026-12-01"),
            question("qNew"),
            question("qLater", attempts = 1, next = "2026-12-10"),
            question("qHidden", status = "excluded")
        )
        val cards = listOf(
            card("cDue", attempts = 1, next = "2026-12-02"),
            card("cNew"),
            card("cLater", attempts = 1, next = "2026-12-20")
        )
        val queue = TodayDashboard.dueQueue(questions, cards, true, today, dailyCap = 2, limit = 5, now = now)
        assertEquals(listOf("qDue", "cDue"), queue.items.map { it.id })
        assertEquals(2, queue.deferred)
        assertEquals(2, queue.counts.questions)
        assertEquals(2, queue.counts.cardTotal)
        assertEquals(1, queue.shown.questions)
        assertEquals(1, queue.shown.cardTotal)
        assertEquals(TodayDashboard.ItemType.QUESTION, queue.items.first().type)
    }

    @Test
    fun `daily tasks put review first then the nearest assignment deadlines`() {
        val questions = listOf(question("qDue", attempts = 1, next = "2026-12-05"))
        val cards = listOf(card("cNew"))
        val assignments = listOf(
            assignment("today", "2026-12-06", 30),
            assignment("tomorrow", "2026-12-07", 45),
            assignment("later", "2026-12-20", 60),
            assignment("done", "2026-12-06", 10, status = "submitted")
        )
        val tasks = TodayDashboard.tasks(questions, cards, true, assignments, today, now)
        assertEquals("Review 2 due items", tasks.first().title)
        assertEquals("Questions and flashcards due today", tasks.first().meta)
        assertEquals(listOf("Assignment today", "Assignment tomorrow"), tasks.drop(1).map { it.title })
        assertEquals("AP Biology · Due today · ~30m", tasks[1].meta)
        val work = TodayDashboard.workload(assignments, today)
        assertEquals(30, work.todayMinutes)
        assertEquals(45, work.tomorrowMinutes)
        assertEquals(75, work.weekMinutes)
        assertEquals(0, work.overdueMinutes)
    }

    @Test
    fun `study plan scopes local questions and cards to the planner exam`() {
        val questions = listOf(
            question("a", attempts = 2, correct = 1, next = "2026-12-05"),
            question("b", attempts = 2, correct = 2, next = "2026-12-20"),
            question("c", course = "Chemistry"),
            question("hidden", status = "excluded", next = "2026-12-01")
        )
        val cards = listOf(
            card("c1", attempts = 1, next = "2026-12-04"),
            card("c2", next = "2026-12-20"),
            card("hidden-card", status = "suspended")
        )
        val assignments = listOf(assignment("lab", "2026-12-09", 30))
        val plan = StudyWorkspace.Plan(
            id = "p1",
            course = "AP Biology",
            examDate = "2026-12-11",
            topics = listOf(StudyWorkspace.Topic("t1", "Cells"))
        )
        val study = TodayDashboard.studyPlan(
            plans = listOf(plan),
            questions = questions,
            cards = cards,
            assignments = assignments,
            lectures = listOf(StudyWorkspace.Lecture("l1", "AP Biology", "2026-12-02", "Cells")),
            readings = emptyList(),
            today = today
        )
        assertNotNull(study)
        assertEquals(5, study!!.daysLeft)
        assertEquals("AP Biology", study.course)
        assertEquals(2, study.total)
        assertEquals(1, study.due)
        assertEquals(0, study.fresh)
        assertEquals(2, study.cardsDue)
        assertEquals(listOf("a", "b"), study.poolIds)
        assertTrue(study.evidence.first().startsWith("Accuracy: 75%"))
        assertTrue(study.workItems.contains("Review 1 lecture"))
        assertTrue(study.workItems.contains("Finish 1 assignment"))
        assertEquals(79, study.readiness)
    }

    @Test
    fun `next exam uses the local planner and recommends the AP practice resource`() {
        val exam = TodayDashboard.nextExam(
            listOf(StudyWorkspace.Plan(id = "p1", course = "AP Biology", examDate = "2026-12-11")),
            today
        )!!
        assertEquals("AP Biology", exam.course)
        assertEquals("2026-12-11", exam.examDay)
        assertEquals(5, exam.daysLeft)
        assertEquals("Released free-response questions", exam.resourceTitle)
        assertTrue(exam.resourceUrl.contains("past-exam-questions"))
        assertNull(TodayDashboard.nextExam(emptyList(), today))
    }

    @Test
    fun `readiness applies the two-day urgency penalty and clamps`() {
        val questions = listOf(question("a", attempts = 1, correct = 1))
        assertEquals(100, TodayDashboard.readiness(questions, due = 0, daysLeft = 4))
        assertEquals(96, TodayDashboard.readiness(questions, due = 0, daysLeft = 2))
        assertEquals(0, TodayDashboard.readiness(emptyList(), due = 0, daysLeft = 2))
    }

    @Test
    fun `cram pool skips long future reviews unless the question was missed`() {
        val questions = listOf(
            question("future", attempts = 2, next = "2027-06-01"),
            question("missed", attempts = 2, next = "2027-06-01", result = "incorrect"),
            question("due", attempts = 2, next = "2026-12-01")
        )
        assertEquals(listOf("missed", "due"), TodayDashboard.cramPool(questions, today, 10).map { it.id })
    }
}
