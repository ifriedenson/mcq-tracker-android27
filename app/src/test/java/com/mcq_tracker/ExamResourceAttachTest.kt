package com.mcq_tracker

import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.TodayDashboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamResourceAttachTest {
    private fun resource(title: String, url: String = "") = TodayDashboard.ExamResource(title, url)

    private fun card(id: String, attempts: Int = 0, lastRating: String = "", status: String = "active") =
        Flashcards.Card(
            id = id,
            title = id,
            front = "Front",
            back = "Back",
            attempts = attempts,
            lastRating = lastRating,
            studyStatus = status
        )

    @Test
    fun `the attach key is the course and the exam day`() {
        assertEquals(
            TodayDashboard.ExamResources.key(" AP Biology ", "2026-05-12T08:00"),
            TodayDashboard.ExamResources.key("ap biology", "2026-05-12")
        )
    }

    @Test
    fun `an attach lands on the exam and a second one is kept`() {
        var map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("Unit 3 review"))
        map = TodayDashboard.ExamResources.add(map, "Biology", "2026-05-12", resource("Released FRQ", "https://x"))
        assertEquals(2, TodayDashboard.ExamResources.forExam(map, "Biology", "2026-05-12").size)
        assertTrue(TodayDashboard.ExamResources.forExam(map, "Chemistry", "2026-05-12").isEmpty())
    }

    @Test
    fun `the same link is not attached twice`() {
        var map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("A", "https://x"))
        map = TodayDashboard.ExamResources.add(map, "Biology", "2026-05-12", resource("A again", "https://x"))
        assertEquals(1, TodayDashboard.ExamResources.forExam(map, "Biology", "2026-05-12").size)
    }

    @Test
    fun `an empty attach changes nothing`() {
        val map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("  ", "  "))
        assertTrue(map.isEmpty())
    }

    @Test
    fun `the attach list is capped`() {
        var map = emptyMap<String, List<TodayDashboard.ExamResource>>()
        repeat(TodayDashboard.ExamResources.MAX_PER_EXAM + 3) { index ->
            map = TodayDashboard.ExamResources.add(map, "Biology", "2026-05-12", resource("R$index"))
        }
        assertEquals(
            TodayDashboard.ExamResources.MAX_PER_EXAM,
            TodayDashboard.ExamResources.forExam(map, "Biology", "2026-05-12").size
        )
    }

    @Test
    fun `remove drops one row and then the empty exam`() {
        var map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("A", "https://a"))
        map = TodayDashboard.ExamResources.add(map, "Biology", "2026-05-12", resource("B", "https://b"))
        map = TodayDashboard.ExamResources.remove(map, "Biology", "2026-05-12", "https://a")
        assertEquals(
            listOf("B"),
            TodayDashboard.ExamResources.forExam(map, "Biology", "2026-05-12").map { it.title }
        )
        map = TodayDashboard.ExamResources.remove(map, "Biology", "2026-05-12", "https://b")
        assertTrue(map.isEmpty())
    }

    @Test
    fun `a stored list round-trips and a tab cannot break it`() {
        var map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("Unit 3", "https://a"))
        map = TodayDashboard.ExamResources.add(map, "Chemistry", "2026-05-13", resource("Rate law", "https://b"))
        val decoded = TodayDashboard.ExamResources.decode(TodayDashboard.ExamResources.encode(map))
        assertEquals(map, decoded)
        // A tab or a newline inside a title or a link becomes a space, so the line format survives.
        val messy = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("Line\tone", "https://a"))
        val cleaned = TodayDashboard.ExamResources.decode(TodayDashboard.ExamResources.encode(messy))
        assertEquals(
            listOf("Line one"),
            TodayDashboard.ExamResources.forExam(cleaned, "Biology", "2026-05-12").map { it.title }
        )
    }

    @Test
    fun `a malformed stored line is skipped`() {
        val decoded = TodayDashboard.ExamResources.decode(
            "biology|2026-05-12\tOnly a title\n" +
                "biology|2026-05-12\tGood\thttps://a\n" +
                "no separator"
        )
        assertEquals(1, decoded.size)
        assertEquals(
            listOf("Good"),
            TodayDashboard.ExamResources.forExam(decoded, "Biology", "2026-05-12").map { it.title }
        )
    }

    @Test
    fun `suggestions come from other exams only`() {
        var map = TodayDashboard.ExamResources.add(emptyMap(), "Biology", "2026-05-12", resource("Mine", "https://a"))
        map = TodayDashboard.ExamResources.add(map, "Chemistry", "2026-05-13", resource("Theirs", "https://b"))
        map = TodayDashboard.ExamResources.add(map, "Physics", "2026-05-14", resource("Theirs", "https://b"))
        val suggestions = TodayDashboard.ExamResources.suggestions(map, "Biology", "2026-05-12")
        assertEquals(listOf("Theirs"), suggestions.map { it.title })
    }

    @Test
    fun `only an answered card without a rating is waiting for a grade`() {
        val cards = listOf(
            card("a", attempts = 2, lastRating = ""),
            card("b", attempts = 2, lastRating = "good"),
            card("c", attempts = 0),
            card("d", attempts = 1, lastRating = "", status = "suspended")
        )
        assertEquals(listOf("a"), TodayDashboard.pendingGrades(cards).map { it.id })
    }
}
