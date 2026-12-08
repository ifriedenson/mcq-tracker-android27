package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.MixedReview
import com.mcq_tracker.domain.TodayDashboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixedReviewTest {
    private val today = "2026-12-08"

    private fun item(type: TodayDashboard.ItemType, id: String, isNew: Boolean = false) =
        TodayDashboard.DueItem(type, id, id, "", "", "", isNew, if (isNew) "" else "2026-12-01")

    private fun question(id: String, attempts: Int, due: String? = null) =
        QuestionEntity(id = id, stem = "Stem $id", answer = "B", attempts = attempts, nextReview = due)

    private fun card(id: String, attempts: Int, due: String? = null) = Flashcards.Card(
        id = id,
        title = "Card $id",
        front = "front $id",
        back = "back $id",
        deck = "General",
        attempts = attempts,
        nextReview = due.orEmpty()
    )

    @Test
    fun weaveAlternatesQuestionCardAndVocabulary() {
        val woven = MixedReview.weave(
            listOf(
                item(TodayDashboard.ItemType.QUESTION, "q1"),
                item(TodayDashboard.ItemType.QUESTION, "q2"),
                item(TodayDashboard.ItemType.CARD, "c1"),
                item(TodayDashboard.ItemType.CARD, "c2"),
                item(TodayDashboard.ItemType.VOCAB, "v1")
            )
        )
        assertEquals(listOf("q1", "c1", "v1", "q2", "c2"), woven.map { it.id })
    }

    @Test
    fun dueWorkIsWovenBeforeNewWork() {
        val queue = MixedReview.build(
            questions = listOf(question("q1", 2, "2026-12-01"), question("q2", 0)),
            cards = listOf(card("c1", 3, "2026-12-02"), card("c2", 0)),
            cardsEnabled = true,
            today = today,
            dailyCap = 0
        )
        assertEquals(listOf("q1", "c1", "q2", "c2"), queue.items.map { it.id })
        assertTrue(queue.items[0].isNew.not())
        assertTrue(queue.items[2].isNew)
    }

    @Test
    fun theDailyCapIsAppliedBeforeWeaving() {
        val queue = MixedReview.build(
            questions = listOf(question("q1", 1, "2026-12-01"), question("q2", 1, "2026-12-02")),
            cards = listOf(card("c1", 1, "2026-12-03")),
            cardsEnabled = true,
            today = today,
            dailyCap = 2
        )
        assertEquals(2, queue.items.size)
        assertEquals(1, queue.deferred)
    }

    @Test
    fun limitZeroKeepsEverythingAndOtherLimitsClamp() {
        val questions = (1..5).map { question("q$it", 1, "2026-12-01") }
        val all = MixedReview.build(questions, emptyList(), true, today, 0, limit = 0)
        assertEquals(5, all.items.size)
        val two = MixedReview.build(questions, emptyList(), true, today, 0, limit = 2)
        assertEquals(2, two.items.size)
        val clamped = MixedReview.build(questions, emptyList(), true, today, 0, limit = 5_000)
        assertEquals(5, clamped.items.size)
    }

    @Test
    fun anUnknownGradeFallsBackToGood() {
        val grade = MixedReview.gradeOf("nonsense")
        assertEquals("good", grade.key)
        assertEquals(2, grade.confidence)
        assertTrue(grade.correct)
    }

    @Test
    fun theFourGradesCarryThePluginAttemptValues() {
        assertEquals(listOf("again", "hard", "good", "easy"), MixedReview.GRADES.map { it.key })
        assertEquals(false, MixedReview.GRADES.first().correct)
        assertEquals(0, MixedReview.GRADES.first().confidence)
        assertEquals(4, MixedReview.GRADES.last().rating)
    }

    @Test
    fun typeLabelsMatchThePlugin() {
        assertEquals("Question", MixedReview.typeLabel(item(TodayDashboard.ItemType.QUESTION, "q")))
        assertEquals("Flashcard", MixedReview.typeLabel(item(TodayDashboard.ItemType.CARD, "c")))
        assertEquals("Vocabulary", MixedReview.typeLabel(item(TodayDashboard.ItemType.VOCAB, "v")))
    }

    @Test
    fun mixedWorkNeedsBothFamilies() {
        val onlyQuestions = MixedReview.Queue(
            listOf(item(TodayDashboard.ItemType.QUESTION, "q1")),
            TodayDashboard.DueCounts(questions = 1),
            0
        )
        assertFalse(MixedReview.hasMixedWork(onlyQuestions))
        val both = MixedReview.Queue(
            listOf(item(TodayDashboard.ItemType.QUESTION, "q1"), item(TodayDashboard.ItemType.CARD, "c1")),
            TodayDashboard.DueCounts(questions = 1, cards = 1),
            0
        )
        assertTrue(MixedReview.hasMixedWork(both))
    }

    @Test
    fun summaryLinesUseSingularAndPlural() {
        assertEquals("1 item reviewed · 1 recalled.", MixedReview.summaryLine(1, 1))
        assertEquals("3 items reviewed · 2 recalled.", MixedReview.summaryLine(3, 2))
        assertEquals("Again 1 · Hard 0 · Good 2 · Easy 0", MixedReview.gradeLine(1, 0, 2, 0))
    }

    @Test
    fun progressCountsFromOne() {
        assertEquals("1 / 4", MixedReview.progress(0, 4))
        assertEquals("4 / 4", MixedReview.progress(3, 4))
    }
}
