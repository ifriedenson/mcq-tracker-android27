package com.mcq_tracker

import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.domain.TodayDashboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayExamsTest {
    private fun plan(id: String, course: String, examDate: String) =
        StudyWorkspace.Plan(id = id, course = course, examDate = examDate)

    @Test
    fun `the carousel lists the nearest exams first`() {
        val plans = listOf(
            plan("p3", "Calculus AB", "2026-06-01"),
            plan("p1", "Biology", "2026-01-20"),
            plan("p2", "Chemistry", "2026-03-02")
        )
        val exams = TodayDashboard.upcomingExams(plans, "2026-01-10")
        assertEquals(listOf("Biology", "Chemistry", "Calculus AB"), exams.map { it.course })
        assertEquals(listOf(10, 51, 142), exams.map { it.daysLeft })
    }

    @Test
    fun `a past exam is not in the carousel`() {
        val exams = TodayDashboard.upcomingExams(
            listOf(plan("p1", "Biology", "2025-12-01"), plan("p2", "Chemistry", "2026-03-02")),
            "2026-01-10"
        )
        assertEquals(listOf("Chemistry"), exams.map { it.course })
    }

    @Test
    fun `the carousel takes the nearest exam and the limit holds`() {
        val plans = (1..5).map { plan("p$it", "Course $it", "2026-0$it-20") }
        val exams = TodayDashboard.upcomingExams(plans, "2026-01-01", limit = 2)
        assertEquals(2, exams.size)
        assertEquals("Course 1", exams.first().course)
        assertEquals("Course 1", TodayDashboard.nextExam(plans, "2026-01-01")?.course)
    }

    @Test
    fun `an AP course gets its official resource link`() {
        val exam = TodayDashboard.nextExam(listOf(plan("p1", "AP Biology", "2026-01-20")), "2026-01-10")
        assertTrue(exam != null && exam.resourceUrl.isNotBlank())
    }
}
