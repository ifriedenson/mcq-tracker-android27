package com.mcq_tracker

import com.mcq_tracker.domain.Welcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeTest {
    @Test
    fun `the guide shows once, only after loading and only without questions`() {
        assertFalse(Welcome.shouldShow(Welcome.State(), hasQuestions = false, loading = true))
        assertFalse(Welcome.shouldShow(Welcome.State(), hasQuestions = true, loading = false))
        assertFalse(
            Welcome.shouldShow(
                Welcome.State(seenVersion = "0.10.0", dismissed = true),
                hasQuestions = false,
                loading = false
            )
        )
        assertTrue(Welcome.shouldShow(Welcome.State(), hasQuestions = false, loading = false))
    }

    @Test
    fun `seen state keeps the version and marks it dismissed`() {
        val seen = Welcome.markSeen(Welcome.State())
        assertEquals("seen", seen.seenVersion)
        assertTrue(seen.dismissed)
        assertTrue(seen.seen)
        assertEquals("0.10.0", Welcome.markSeen(Welcome.State(), "0.10.0").seenVersion)
    }

    @Test
    fun `completed steps are known ids only and never repeat`() {
        val normalized = Welcome.normalize(
            "seen",
            dismissed = false,
            completed = listOf("example", "bogus", "example", "review")
        )
        assertEquals(listOf("example", "review"), normalized.completed)

        val once = Welcome.markStep(Welcome.State(), "answer")
        assertEquals(listOf("answer"), once.completed)
        assertEquals(listOf("answer"), Welcome.markStep(once, "answer").completed)
        assertEquals(listOf("answer"), Welcome.markStep(once, "bogus").completed)
    }

    @Test
    fun `the setup steps match the plugin's three-step quick start`() {
        assertEquals(listOf("example", "answer", "review"), Welcome.STEP_IDS)
        assertEquals("Try a ready-made question", Welcome.SETUP_STEPS[0].title)
        assertEquals("Answer and check", Welcome.SETUP_STEPS[1].title)
        assertEquals("Let the review come back", Welcome.SETUP_STEPS[2].title)
        assertTrue(Welcome.SETUP_STEPS[2].body.contains("Today"))
    }

    @Test
    fun `the example is one ordinary MCQ with the plugin's metadata`() {
        val question = Welcome.exampleQuestion()
        assertEquals(Welcome.EXAMPLE_ID, question.id)
        assertEquals("Getting started", question.course)
        assertEquals("Plugin setup", question.skill)
        assertEquals("easy", question.difficulty)
        assertEquals("A", question.answer)
        assertEquals(4, question.choices.size)
        assertEquals(listOf("A", "B", "C", "D"), question.choices.map { it.letter })
        assertEquals(Welcome.EXAMPLE.question, question.stem)
        assertEquals(Welcome.EXAMPLE.explanation, question.explanation)
        assertEquals(0, question.attempts)
        assertEquals("Questions/Getting started example.md", question.path)
    }

    @Test
    fun `the example answer is the Today tab and the review returns tomorrow`() {
        assertTrue(Welcome.EXAMPLE.question.contains("Android"))
        assertTrue(Welcome.EXAMPLE.choices.first().contains("Today"))
        assertTrue(Welcome.EXAMPLE.choices.drop(1).none { it.contains("Today") })
        assertTrue(Welcome.TOMORROW.contains("tomorrow"))
        assertTrue(Welcome.TOMORROW.contains("Today"))
    }
}
