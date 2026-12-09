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
        assertEquals("tag_correct_answer", detail.choices[1].tag)
        assertEquals("tag_your_answer", detail.choices[2].tag)
        assertEquals("", detail.choices[0].tag)
        assertEquals("1:15", detail.timeLine)
        assertEquals("1:00", detail.targetClock)
    }

    @Test
    fun correctPickAndKeyShareThePluginTag() {
        val question = multipleChoice()
        val graded = NumericGrading.grade("mcq", question.numericSpec(), "B")!!
        val detail = ResultDetails.of(question, graded, "B", 42, 0)
        assertEquals("tag_your_answer_correct", detail.choices[1].tag)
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
        assertEquals("result_multi_summary", detail.summary?.key)
        assertEquals(listOf("A, C", "A"), detail.summary?.args)
        assertEquals("tag_your_answer_correct", detail.choices[0].tag)
        assertEquals("tag_correct_answer", detail.choices[2].tag)
    }

    @Test
    fun writtenAnswersShowTheInterpretation() {
        val question = QuestionEntity(id = "q", questionType = QuestionMode.SPR, answer = "3/4")
        val graded = NumericGrading.grade("spr", question.numericSpec(), "0.75")!!
        val detail = ResultDetails.of(question, graded, "0.75", 42, 0)
        assertEquals("result_spr_summary", detail.summary?.key)
        assertEquals(listOf("0.75", "3/4"), detail.summary?.args)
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
        assertEquals("result_self_summary", detail.summary?.key)
        assertEquals(listOf("mitochondria"), detail.summary?.args)
        assertEquals("1:00", detail.timeLine)
    }
}
