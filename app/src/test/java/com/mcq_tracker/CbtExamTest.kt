package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.CbtExam
import com.mcq_tracker.domain.ExamItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CbtExamTest {
    private fun items(count: Int = 4): List<ExamItem> = List(count) { index ->
        ExamItem(
            question = QuestionEntity(
                id = "Q${index + 1}",
                officialId = "Q-Q${index + 1}",
                course = "Biology",
                questionType = "mcq",
                stem = "Question ${index + 1}"
            ),
            section = 0
        )
    }

    @Test
    fun `a jump keeps the answers already given`() {
        var list = CbtExam.answer(items(), 0, "A")
        list = CbtExam.answer(list, 2, "C")
        val nav = CbtExam.go(CbtExam.start(list.size), 3, list.size)
        assertEquals(3, nav.index)
        assertEquals("A", list[0].sel)
        assertEquals("C", list[2].sel)
        assertEquals(2, CbtExam.summary(list).answered)
        val back = CbtExam.go(nav, 0, list.size)
        assertEquals(0, back.index)
        assertEquals("A", list[0].sel)
    }

    @Test
    fun `next and back stay inside the test`() {
        val start = CbtExam.start(3)
        assertEquals(1, CbtExam.next(start, 3).index)
        assertEquals(0, CbtExam.back(start, 3).index)
        assertEquals(0, CbtExam.go(start, -1, 3).index)
        assertEquals(2, CbtExam.go(start, 9, 3).index)
        assertEquals(0, CbtExam.start(0).index)
        assertEquals(0, CbtExam.next(CbtExam.start(0), 0).index)
    }

    @Test
    fun `one answer per question and the newest wins`() {
        var list = CbtExam.answer(items(), 1, "A")
        list = CbtExam.answer(list, 1, "B")
        assertEquals(4, list.size)
        assertEquals("B", list[1].sel)
        assertEquals(1, CbtExam.summary(list).answered)
    }

    @Test
    fun `a flag toggles on the item and survives a jump`() {
        var list = CbtExam.toggleFlag(items(), 1)
        assertTrue(list[1].flagged)
        val nav = CbtExam.go(CbtExam.start(list.size), 3, list.size)
        assertTrue(list[1].flagged)
        assertEquals(1, CbtExam.summary(list).flagged)
        list = CbtExam.toggleFlag(list, 1)
        assertFalse(list[1].flagged)
        assertEquals(3, nav.index)
    }

    @Test
    fun `the summary counts the questions left blank`() {
        var list = CbtExam.answer(items(5), 0, "A")
        list = CbtExam.answer(list, 4, "D")
        val summary = CbtExam.summary(list)
        assertEquals(5, summary.total)
        assertEquals(2, summary.answered)
        assertEquals(3, summary.blank)
        assertEquals(0, summary.flagged)
        assertEquals(1, CbtExam.firstBlank(list))
        assertNull(CbtExam.firstBlank(items(2).map { it.copy(sel = "A") }))
    }

    @Test
    fun `the review screen flag follows the caller`() {
        val nav = CbtExam.start(4)
        assertFalse(nav.review)
        assertTrue(CbtExam.openReview(nav).review)
        assertFalse(CbtExam.closeReview(CbtExam.openReview(nav)).review)
    }
}
