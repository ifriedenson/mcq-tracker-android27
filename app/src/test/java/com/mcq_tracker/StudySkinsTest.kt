package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.StudySkins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudySkinsTest {
    private fun items() = listOf(
        StudySkins.Item("q1", "Front one", "Back one"),
        StudySkins.Item("q2", "Front two", "Back two"),
        StudySkins.Item("q3", "Front three", "Back three"),
        StudySkins.Item("q4", "Front four", "Back four"),
        StudySkins.Item("q5", "Front five", "Back five")
    )

    @Test
    fun `the queue is stable for the same seed and limited`() {
        val first = StudySkins.queue(items(), "seed-a")
        val again = StudySkins.queue(items(), "seed-a")
        assertEquals(first.map { it.id }, again.map { it.id })
        assertEquals(items().map { it.id }.toSet(), first.map { it.id }.toSet())
        assertEquals(2, StudySkins.queue(items(), "seed-a", limit = 2).size)
    }

    @Test
    fun `flip reveals once and moves on with the back hidden`() {
        val start = StudySkins.Flip()
        assertFalse(start.revealed)
        val shown = StudySkins.reveal(start)
        assertTrue(shown.revealed)
        val next = StudySkins.nextFlip(shown, 3)!!
        assertEquals(1, next.index)
        assertFalse(next.revealed)
        assertNull(StudySkins.nextFlip(StudySkins.Flip(index = 2), 3))
    }

    @Test
    fun `test options hold four distinct choices and the right one`() {
        val options = StudySkins.options(items().first(), items(), "seed-a")
        assertEquals(4, options.size)
        assertEquals(options.size, options.distinct().size)
        assertTrue(options.contains("Back one"))
        assertTrue(StudySkins.isRight(items().first(), "Back one"))
        assertFalse(StudySkins.isRight(items().first(), "Back two"))
    }

    @Test
    fun `a small set gives fewer options rather than a repeat`() {
        val small = listOf(StudySkins.Item("a", "Front a", "Back a"), StudySkins.Item("b", "Front b", "Back b"))
        val options = StudySkins.options(small.first(), small, "seed")
        assertEquals(2, options.size)
        assertEquals(options.size, options.distinct().size)
    }

    @Test
    fun `learn keeps an item on again and drops it otherwise`() {
        assertEquals(4, StudySkins.learnRemaining(4, "again"))
        assertEquals(3, StudySkins.learnRemaining(4, "good"))
        assertEquals(0, StudySkins.learnRemaining(0, "easy"))
    }

    @Test
    fun `match clears both sides on a right pair and counts a wrong one`() {
        val board = StudySkins.startMatch(items(), "seed-a")
        val left = board.pairs.first()
        val picked = StudySkins.pickLeft(board, left.id)
        assertEquals(left.id, picked.picked)

        val wrong = StudySkins.pickRight(picked, board.backs.first { it != left.back })
        assertEquals(1, wrong.misses)
        assertNull(wrong.picked)
        assertTrue(wrong.matched.isEmpty())

        val right = StudySkins.pickRight(picked, left.back)
        assertEquals(1, right.matches)
        assertTrue(right.matched.contains(left.id))
        assertNull(right.picked)
        assertFalse(right.done)
    }

    @Test
    fun `a letter answer becomes the choice text`() {
        val question = QuestionEntity(
            id = "q1",
            stem = "Which ion moves into the cell?",
            choicesJson = Codec.pack(listOf(listOf("A", "Sodium"), listOf("B", "Potassium"))),
            answer = "B"
        )
        val mapped = StudySkins.fromQuestions(listOf(question)).single()
        assertEquals("Potassium", mapped.back)
        assertEquals(listOf("Sodium", "Potassium"), mapped.choices)
        // A question with no back at all is skipped rather than shown blank.
        assertTrue(StudySkins.fromQuestions(listOf(QuestionEntity(id = "q2", stem = "Empty"))).isEmpty())
    }
}
