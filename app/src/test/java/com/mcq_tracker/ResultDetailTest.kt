package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.NumericGrading
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.ResultDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultDetailTest {
    private fun multipleChoice() = QuestionEntity(
        id = "q",
        questionType = QuestionMode.MCQ,
        answer = "B",
        choicesJson = Codec.pack(listOf(listOf("A", "alpha"), listOf("B", "beta"), listOf("C", "gamma")))
    )

    @Test
    fun multipleChoiceMarksTheKeyAndThePick() {
        val question = multipleChoice()
        val graded = NumericGrading.grade("mcq", question.numericSpec(), "C")!!
        val detail = ResultDetails.of(question, graded, "C", 75, 60)
        assertEquals("Correct answer", detail.choices[1].tag)
        assertEquals("Your answer", detail.choices[2].tag)
        assertEquals("", detail.choices[0].tag)
        assertEquals("1:15 (target 1:00)", detail.timeLine)
    }

    @Test
    fun correctPickAndKeyShareThePluginTag() {
        val question = multipleChoice()
        val graded = NumericGrading.grade("mcq", question.numericSpec(), "B")!!
        val detail = ResultDetails.of(question, graded, "B", 42, 0)
        assertEquals("Your answer · correct", detail.choices[1].tag)
        assertEquals("0:42", detail.timeLine)
    }

    @Test
    fun selectAllShowsBothSets() {
        val question = QuestionEntity(
            id = "q",
            questionType = QuestionMode.MULTI,
            answer = "A, C",
            choicesJson = Codec.pack(listOf(listOf("A", "a"), listOf("B", "b"), listOf("C", "c")))
        )
        val graded = NumericGrading.grade("multi", question.numericSpec(), "A")!!
        val detail = ResultDetails.of(question, graded, "A", 30, 0)
        assertEquals("Correct answers: A, C · Your answer: A", detail.summary)
        assertEquals("Your answer · correct", detail.choices[0].tag)
        assertEquals("Correct answer", detail.choices[2].tag)
    }

    @Test
    fun writtenAnswersShowTheInterpretation() {
        val question = QuestionEntity(id = "q", questionType = QuestionMode.SPR, answer = "3/4")
        val graded = NumericGrading.grade("spr", question.numericSpec(), "0.75")!!
        val detail = ResultDetails.of(question, graded, "0.75", 42, 0)
        assertEquals("Your answer: 0.75 · Correct answer: 3/4", detail.summary)
        assertNotNull(detail.numericNote)
    }

    @Test
    fun matchingReviewsEveryRow() {
        val question = QuestionEntity(
            id = "q",
            questionType = QuestionMode.MATCH,
            pairsJson = Codec.pack(listOf(listOf("Osmosis", "water"), listOf("Diffusion", "solute")))
        )
        val graded = Matching.grade(question.pairs, "[1,0]")
        val detail = ResultDetails.of(question, graded, "[1,0]", 80, 0)
        assertEquals(2, detail.matches.size)
        assertFalse(detail.matches[0].right)
        assertEquals("solute", detail.matches[0].picked)
        assertTrue(detail.matches[0].correctRight == "water")
    }

    @Test
    fun selfGradedWithAKeyStillShowsTheAnswer() {
        val question = QuestionEntity(id = "q", questionType = QuestionMode.SELF, answer = "mitochondria")
        val graded = GradedAnswer(correct = true, mode = "self", expected = "mitochondria")
        val detail = ResultDetails.of(question, graded, "the mitochondria", 60, 0)
        assertEquals("Correct answer: mitochondria", detail.summary)
        assertEquals("1:00", detail.timeLine)
    }
}
