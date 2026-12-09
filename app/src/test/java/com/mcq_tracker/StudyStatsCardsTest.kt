package com.mcq_tracker

import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.StudyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyStatsCardsTest {
    private fun sm2(ease: Double) = "sm2|3|10|$ease|2026-12-20T00:00:00|2026-12-01T00:00:00|0"

    private fun fsrs(stability: Double, difficulty: Double) =
        "fsrs6|2|2026-12-20T00:00:00|2026-12-01T00:00:00|$stability|$difficulty|0|$stability|0|3|1"

    private fun card(
        id: String,
        deck: String = "Biology",
        interval: Int = 10,
        attempts: Int = 2,
        nextReview: String = "2026-12-09",
        ease: Double? = 2.6,
        stability: Double? = null,
        difficulty: Double? = 4.0
    ) = Flashcards.Card(
        id = id,
        title = id,
        deck = deck,
        front = "Front",
        back = "Back",
        attempts = attempts,
        intervalDays = interval,
        nextReview = nextReview,
        sm2 = ease?.let { sm2(it) }.orEmpty(),
        fsrs = stability?.let { fsrs(it, difficulty ?: 4.0) }.orEmpty()
    )

    @Test
    fun `the maturity split adds up to the card count`() {
        val cards = listOf(
            card("a", interval = 0),
            card("b", interval = 5),
            card("c", interval = 40),
            card("d", interval = 90)
        )
        val split = StudyStats.cardMaturity(cards)
        assertEquals(cards.size, split.values.sum())
        assertEquals(1, split["learning"])
        assertEquals(1, split["young"])
        assertEquals(2, split["mature"])
    }

    @Test
    fun `per-deck rows sum to the same total and count the due cards`() {
        val cards = listOf(
            card("a", deck = "Biology", nextReview = "2026-12-09"),
            card("b", deck = "Biology", nextReview = "2026-12-20"),
            card("c", deck = "Chemistry", nextReview = "2026-12-01"),
            card("d", deck = "  ", nextReview = "2026-12-09")
        )
        val rows = StudyStats.deckRows(cards, "2026-12-09")
        assertEquals(cards.size, rows.sumOf { it.cards })
        assertEquals(cards.sumOf { it.attempts }, rows.sumOf { it.reviews })
        val biology = rows.first { it.deck == "Biology" }
        assertEquals(2, biology.cards)
        assertEquals(1, biology.due)
        assertEquals(10.0, biology.averageInterval!!, 0.001)
        assertTrue(rows.any { it.deck == "Unsorted" })
        assertEquals("Biology", rows.first().deck)
    }

    @Test
    fun `an empty store gives empty panels and no memory figure`() {
        val report = StudyStats.build(emptyList(), emptyList(), "2026-12-09", cards = emptyList())
        assertTrue(report.decks.isEmpty())
        assertNull(report.metrics.memoryNow)
        assertEquals(0, report.totals.cards)
        assertEquals(0, report.metrics.intervals.total)
        assertEquals(0, StudyStats.cardMaturity(emptyList()).values.sum())
    }

    @Test
    fun `the card figures read the stored scheduler state`() {
        val cards = listOf(
            card("a", interval = 0, ease = 1.4),
            card("b", interval = 10, ease = 2.8),
            card("c", interval = 40, ease = null, stability = 30.0, difficulty = 6.0)
        )
        val report = StudyStats.build(emptyList(), emptyList(), "2026-12-09", cards = cards)
        assertEquals(3, report.totals.cards)
        assertEquals(6, report.totals.cardReviews)
        assertEquals(2, report.metrics.intervals.total)
        assertEquals(2, report.metrics.ease.total)
        assertEquals(1, report.metrics.stability.total)
        assertEquals(1, report.metrics.difficulty.total)
        assertEquals(1, report.metrics.memoryCards)
        assertTrue(report.metrics.memoryNow!! in 0.0..1.0)
    }
}
