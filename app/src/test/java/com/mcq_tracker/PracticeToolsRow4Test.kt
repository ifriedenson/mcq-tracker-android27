package com.mcq_tracker

import com.mcq_tracker.domain.PracticeTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Row #4: the question menu lists only the visited paths, and the unscheduled
 * break is its own row rather than a question from the queue.
 */
class PracticeToolsRow4Test {
    private val ids = listOf("Q1", "Q2", "Q3", "Q4")

    @Test
    fun `the menu lists only the visited questions, in queue order`() {
        assertEquals(listOf(1, 3), PracticeTools.visibleIndexes(ids, setOf("Q2", "Q4"), showAll = false))
    }

    @Test
    fun `asking for the whole queue lists every row`() {
        assertEquals(listOf(0, 1, 2, 3), PracticeTools.visibleIndexes(ids, setOf("Q2"), showAll = true))
    }

    @Test
    fun `a visit to a question outside the queue does not add a row`() {
        assertEquals(emptyList<Int>(), PracticeTools.visibleIndexes(ids, setOf("Q9"), showAll = false))
    }

    @Test
    fun `the current question is listed once it is visited`() {
        assertEquals(listOf(0), PracticeTools.visibleIndexes(ids, setOf("Q1"), showAll = false))
    }

    @Test
    fun `a break has its own id and is not a question`() {
        val id = PracticeTools.breakId(1700000000000L)
        assertEquals("break-1700000000000", id)
        assertTrue(PracticeTools.isBreak(id))
        assertFalse(PracticeTools.isBreak("Q1"))
        assertFalse(ids.contains(id))
    }
}
