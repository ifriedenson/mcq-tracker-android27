package com.mcq_tracker

import com.mcq_tracker.domain.PendingAttempts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingAttemptsTest {
    private fun row(id: String = "q1", at: Long = 1000L, picked: String = "B") = PendingAttempts.Pending(
        questionId = id,
        picked = picked,
        correct = true,
        confidence = 2,
        seconds = 12,
        createdAt = at
    )

    @Test
    fun `a queued row survives the round trip`() {
        val rows = listOf(row())
        val decoded = PendingAttempts.decode(PendingAttempts.encode(rows))
        assertEquals(rows, decoded)
    }

    @Test
    fun `the same graded answer is queued once`() {
        val once = PendingAttempts.enqueue(emptyList(), row())
        val twice = PendingAttempts.enqueue(once, row())
        assertEquals(1, twice.size)
    }

    @Test
    fun `a different answer to the same question is its own row`() {
        val rows = PendingAttempts.enqueue(emptyList(), row(at = 1000L))
        val next = PendingAttempts.enqueue(rows, row(at = 2000L))
        assertEquals(2, next.size)
    }

    @Test
    fun `a successful retry removes only its own row`() {
        val rows = PendingAttempts.enqueue(PendingAttempts.enqueue(emptyList(), row()), row(at = 2000L))
        val left = PendingAttempts.remove(rows, row().key)
        assertEquals(1, left.size)
        assertEquals(2000L, left.first().createdAt)
    }

    @Test
    fun `the queue keeps the newest rows up to the cap`() {
        var rows = emptyList<PendingAttempts.Pending>()
        repeat(PendingAttempts.MAX + 5) { rows = PendingAttempts.enqueue(rows, row(at = it.toLong())) }
        assertEquals(PendingAttempts.MAX, rows.size)
        assertEquals(PendingAttempts.MAX + 4L, rows.last().createdAt)
    }

    @Test
    fun `a malformed line is dropped and the rest is kept`() {
        val text = PendingAttempts.encode(listOf(row())) + "\nnot-a-row\n"
        val decoded = PendingAttempts.decode(text)
        assertEquals(1, decoded.size)
    }

    @Test
    fun `an empty queue decodes to nothing`() {
        assertTrue(PendingAttempts.decode(null).isEmpty())
        assertTrue(PendingAttempts.decode("").isEmpty())
    }

    @Test
    fun `a tab in the picked answer cannot break the line format`() {
        val rows = listOf(row(picked = "A\tB"))
        val decoded = PendingAttempts.decode(PendingAttempts.encode(rows))
        assertEquals(1, decoded.size)
        assertEquals("A B", decoded.first().picked)
    }
}
