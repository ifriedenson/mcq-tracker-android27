package com.mcq_tracker

import com.mcq_tracker.domain.CardGrading
import com.mcq_tracker.domain.CardScheduler
import com.mcq_tracker.domain.Flashcards
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardsTest {
    private val today = "2026-12-06"
    private val now = LocalDateTime.parse("2026-12-06T12:00:00")

    private fun card(
        id: String = "c1",
        front: String = "Capital of France",
        back: String = "Paris",
        deck: String = "General",
        course: String = "French",
        type: String = "basic",
        attempts: Int = 0,
        nextReview: String = "",
        nextAt: String = "",
        status: String = "active",
        cardType: String = type
    ): Flashcards.Card = Flashcards.normalizeCard(
        Flashcards.Card(
            id = id,
            title = front,
            deck = deck,
            course = course,
            front = front,
            back = back,
            cardType = cardType,
            attempts = attempts,
            nextReview = nextReview,
            nextReviewAt = nextAt,
            studyStatus = status
        )
    )!!

    @Test
    fun `card creation normalizes fields and cloze markers`() {
        val cloze = Flashcards.createCard("", "The ==capital== of France is ==Paris==.", "Paris", "Deck", "French", cardType = "cloze")
        assertNotNull(cloze)
        assertEquals("The […] of France is […].", cloze!!.front)
        assertEquals("capital · Paris", cloze.back)
        assertEquals("cloze", cloze.cardType)
        assertNull(Flashcards.createCard("", "only front", "", "Deck", ""))
        assertEquals("basic", Flashcards.normalizeCardType("nonsense"))
        assertEquals("unsorted", Flashcards.normalizeDeck("").lowercase())
    }

    @Test
    fun `queue is due then new and respects deck course limit`() {
        val settings = Flashcards.Settings(reviewLimit = 2)
        val due = card("due", attempts = 1, nextReview = "2026-12-05")
        val fresh = card("new", front = "New")
        val later = card("later", attempts = 1, nextReview = "2026-12-20")
        val other = card("other", deck = "Spanish", front = "Hola", course = "Spanish", attempts = 1, nextReview = "2026-12-05")
        val queue = Flashcards.queue(listOf(later, fresh, due, other), settings, deck = "General", today = today, now = now)
        assertEquals(listOf("due", "new"), queue.map { it.id })
        assertEquals(1, Flashcards.stats(listOf(later, fresh, due), today, now).due)
        assertEquals(1, Flashcards.stats(listOf(later, fresh, due), today, now).fresh)
        assertEquals(listOf("General", "Spanish"), Flashcards.deckSummary(listOf(due, other), settings, today, now).map { it.name })
    }

    @Test
    fun `triage finds duplicate long echoed answer and single cloze`() {
        val a = card("a", front = "Same front", back = "Answer")
        val b = card("b", front = "same front!", back = "Other")
        val long = card("long", front = "x".repeat(221), back = "answer")
        val echo = card("echo", front = "The capital is Paris", back = "Paris")
        val cloze = card("cloze", front = "One […] only", back = "one", cardType = "cloze")
        val rows = Flashcards.triageIssues(listOf(a, b, long, echo, cloze))
        assertEquals(5, rows.size)
        assertEquals(1, rows.first { it.id == "a" }.reasons.count { it.code == "duplicate" })
        assertTrue(rows.first { it.id == "long" }.reasons.any { it.code == "too-long" })
        assertTrue(rows.first { it.id == "echo" }.reasons.any { it.code == "answer-in-question" })
        assertTrue(rows.first { it.id == "cloze" }.reasons.any { it.code == "single-cloze" })
    }

    @Test
    fun `ladder and adaptive timing match the plugin`() {
        assertEquals(1, CardScheduler.ladderDays(0, listOf(1, 3, 7), "again"))
        assertEquals(2, CardScheduler.ladderDays(0, listOf(1, 3, 7), "hard"))
        assertEquals(1, CardScheduler.ladderDays(0, listOf(1, 3, 7), "good"))
        assertEquals(3, CardScheduler.ladderDays(0, listOf(1, 3, 7), "easy"))
        assertEquals(3, CardScheduler.ladderDays(2, listOf(1, 3, 7), "good"))
        assertEquals(7, CardScheduler.ladderDays(2, listOf(1, 3, 7), "easy"))
        assertEquals(7, CardScheduler.adaptiveIntervalDays(7, 3, false))
        assertEquals(9, CardScheduler.adaptiveIntervalDays(7, 3, true))
        assertEquals(11, CardScheduler.adaptiveIntervalDays(7, 5, true))
    }

    @Test
    fun `sm2 follows the published sequence and resets on again`() {
        val first = CardScheduler.sm2Review("", 3, now)
        assertEquals(1, first.reps)
        assertEquals(1, first.interval)
        assertEquals(2.5, first.ease, 0.000001)
        val second = CardScheduler.sm2Review(first.encoded, 3, now.plusDays(1))
        assertEquals(2, second.reps)
        assertEquals(6, second.interval)
        val third = CardScheduler.sm2Review(second.encoded, 3, now.plusDays(7))
        assertEquals(15, third.interval)
        val again = CardScheduler.sm2Review(third.encoded, 1, now.plusDays(22))
        assertEquals(0, again.reps)
        assertEquals(1, again.interval)
        assertEquals(1, again.lapses)
        assertEquals(2.3, again.ease, 0.000001)
    }

    @Test
    fun `fsrs reproduces the vendored scheduler's four grades`() {
        val settings = Flashcards.Settings(scheduler = "fsrs")
        val fresh = card("fresh")
        assertEquals(1, CardScheduler.review(fresh, "again", now, settings).intervalDays)
        assertEquals(2, CardScheduler.review(fresh, "hard", now, settings).intervalDays)
        assertEquals(3, CardScheduler.review(fresh, "good", now, settings).intervalDays)
        assertEquals(8, CardScheduler.review(fresh, "easy", now, settings).intervalDays)

        val seeded = CardScheduler.review(fresh, "good", now, settings).copy(fsrs = CardScheduler.review(fresh, "good", now, settings).fsrs)
        val reviewed = CardScheduler.review(
            fresh.copy(fsrs = seeded.fsrs, attempts = 1, streak = 1, nextReview = "2026-12-09"),
            "good",
            now.plusDays(3),
            settings
        )
        assertEquals(14, reviewed.intervalDays)
        val state = CardScheduler.decodeFsrs(reviewed.fsrs)
        assertNotNull(state)
        assertEquals(2, state!!.state)
        assertEquals(13.82690327, state.stability, 0.000001)
        assertEquals(2.11121424, state.difficulty, 0.000001)
    }

    @Test
    fun `switching a card to sm2 replays its local history`() {
        val history = org.json.JSONArray()
            .put(org.json.JSONObject().put("when", "2026-12-06T12:00:00").put("grade", "good"))
            .toString()
        val switched = card(attempts = 1).copy(historyJson = history, scheduler = "sm2")
        val result = CardScheduler.review(
            switched, "good", now,
            Flashcards.Settings()
        )
        assertEquals("sm2", result.scheduler)
        assertEquals(6, result.intervalDays)
    }

    @Test
    fun `cram and same day rules use exact due times`() {
        val settings = Flashcards.Settings(sameDayReviews = false)
        val card = card(attempts = 1, nextReview = "2026-12-01").copy(streak = 2)
        assertEquals(3, CardScheduler.cramDueAt(now, "again")!!.let { java.time.Duration.between(now, it).toMinutes() })
        assertEquals(1440, CardScheduler.cramDueAt(now, "easy")!!.let { java.time.Duration.between(now, it).toMinutes() })
        assertEquals("1d", CardScheduler.cramLabel("easy"))
        val cram = CardScheduler.review(card, "good", now, settings, cram = true)
        assertEquals("2026-12-06", cram.nextReview)
        assertEquals("2026-12-06T12:10:00", cram.nextReviewAt)
        assertEquals(0, cram.intervalDays)
        val same = CardScheduler.review(card, "hard", now, settings.copy(sameDayReviews = true))
        assertEquals("2026-12-06", same.nextReview)
        assertEquals(0, same.intervalDays)
    }

    @Test
    fun `typed grading handles exact variants numeric typos and partial answers`() {
        assertEquals("exact", CardGrading.gradeTypedAnswer("Paris", " paris ").matchedBy)
        assertEquals("variant", CardGrading.gradeTypedAnswer("color", "colour", variants = listOf("colour")).matchedBy)
        assertEquals("numeric", CardGrading.gradeTypedAnswer("6 m", "600 cm").matchedBy)
        assertEquals("typo", CardGrading.gradeTypedAnswer("photosynthesis", "photosyntesis").matchedBy)
        assertEquals("correct", CardGrading.gradeTypedAnswer("the capital of France", "capital of France").verdict)
        assertEquals("partial", CardGrading.gradeTypedAnswer("carbon dioxide and water", "carbon dioxide").verdict)
        assertEquals("incorrect", CardGrading.gradeTypedAnswer("Paris", "").verdict)
        assertFalse(CardGrading.gradeTypedAnswer("Paris", "London").verdict == "correct")
    }
}
