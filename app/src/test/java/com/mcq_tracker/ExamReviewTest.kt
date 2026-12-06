package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.ExamItem
import com.mcq_tracker.domain.ExamReview
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.SectionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamReviewTest {
    private fun question(
        id: String,
        answer: String = "A",
        type: String = QuestionMode.MCQ,
        skill: String = "Cells",
        explanation: String = "Because.",
        pairs: List<List<String>> = emptyList()
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        questionType = type,
        answer = answer,
        skill = skill,
        explanation = explanation,
        pairsJson = if (pairs.isEmpty()) "" else Codec.pack(pairs)
    )

    private fun item(question: QuestionEntity, sel: String, confidence: Int = 0, seconds: Double = 0.0, flagged: Boolean = false, section: Int = 0) =
        ExamItem(question, section, sel, confidence, flagged, seconds)

    @Test
    fun summaryCountsAnsweredCorrectAndBlanks() {
        val items = listOf(
            item(question("q1"), "A", confidence = 3, seconds = 10.0),
            item(question("q2", answer = "B"), "C", confidence = 1, seconds = 20.0),
            item(question("q3"), "", seconds = 5.0, section = 1),
            item(
                question("q4", type = QuestionMode.MATCH, pairs = listOf(listOf("L1", "R1"), listOf("L2", "R2"))),
                "[0,1]",
                seconds = 4.0,
                section = 1
            )
        )
        val sections = Exam.buildSections(
            4,
            listOf(SectionSpec("Reading", 2, 10), SectionSpec("Writing", 2, 10)),
            1_000_000L
        )
        val summary = ExamReview.summarize(items, sections, usedSeconds = 100, allowedSeconds = 200, timeUp = false, passScore = 70)
        assertEquals(4, summary.total)
        assertEquals(3, summary.answered)
        assertEquals(2, summary.correct)
        assertEquals(50, summary.percent)
        assertFalse(summary.passed == true)
        assertEquals(2, summary.sections.size)
        assertEquals("Reading", summary.sections[0].name)
        assertEquals(2, summary.sections[0].total)
        assertEquals(2, summary.sections[0].answered)
        assertEquals(1, summary.sections[0].correct)
        assertEquals(30, summary.sections[0].seconds)
        assertEquals(2, summary.sections[1].total)
        assertEquals(1, summary.sections[1].answered)
        assertEquals(1, summary.sections[1].correct)
        assertEquals(9, summary.sections[1].seconds)
        assertEquals(100 / 3, summary.avgSeconds)
    }

    @Test
    fun confidenceLevelsOnlyCountAnsweredRatedItems() {
        val items = listOf(
            item(question("q1"), "A", confidence = 3),
            item(question("q2", answer = "B"), "C", confidence = 1),
            item(question("q3", answer = "B"), "", confidence = 2)
        )
        val summary = ExamReview.summarize(items, emptyList(), 30, 60, false, 0)
        assertEquals(2, summary.rated)
        assertEquals(1, summary.confidence[2].total)
        assertEquals(1, summary.confidence[2].correct)
        assertEquals(1, summary.confidence[0].total)
        assertEquals(0, summary.confidence[0].correct)
        assertEquals(0, summary.confidence[1].total)
    }

    @Test
    fun passMarkIsOnlyReportedWhenSet() {
        val items = listOf(item(question("q1"), "A"), item(question("q2", answer = "B"), "B"))
        assertNull(ExamReview.summarize(items, emptyList(), 10, 20, false, 0).passed)
        assertTrue(ExamReview.summarize(items, emptyList(), 10, 20, false, 100).passed == true)
        assertEquals(100, ExamReview.summarize(items, emptyList(), 10, 20, false, 100).percent)
    }

    @Test
    fun matchingItemsCarryTheirPairTally() {
        val match = question("m1", type = QuestionMode.MATCH, pairs = listOf(listOf("L1", "R1"), listOf("L2", "R2")))
        val summary = ExamReview.summarize(listOf(item(match, "[0,0]")), emptyList(), 5, 10, false, 0)
        assertEquals(1, summary.results[0].right)
        assertEquals(2, summary.results[0].total)
        assertFalse(summary.results[0].correct == true)
    }

    @Test
    fun skillsAreSortedByWeakness() {
        val items = listOf(
            item(question("q1", skill = "Genes"), "A"),
            item(question("q2", answer = "B", skill = "Cells"), "C"),
            item(question("q3", skill = "Cells"), "A")
        )
        val summary = ExamReview.summarize(items, emptyList(), 10, 20, false, 0)
        assertEquals(listOf("Cells", "Genes"), summary.skills.map { it.skill })
        assertEquals(2, summary.skills[0].total)
        assertEquals(1, summary.skills[1].total)
    }

    @Test
    fun blankItemsHaveNoCorrectVerdict() {
        val summary = ExamReview.summarize(listOf(item(question("q1"), "")), emptyList(), 5, 10, false, 0)
        assertNull(summary.results[0].correct)
        assertEquals(0, summary.answered)
        assertEquals(0, summary.percent)
        assertEquals(0, summary.avgSeconds)
    }

    @Test
    fun percentMatchesThePluginsRounding() {
        assertEquals(33, ExamReview.percent(1, 3))
        assertEquals(67, ExamReview.percent(2, 3))
        assertEquals(100, ExamReview.percent(2, 2))
        assertNull(ExamReview.percent(0, 0))
    }
}
