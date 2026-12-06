package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.parser.ObsidianParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsTest {
    private fun question(
        id: String,
        source: String = "",
        attempts: Int = 0,
        correct: Int = 0,
        history: String = ""
    ) = QuestionEntity(
        id = id,
        sourcePath = source,
        attempts = attempts,
        correctCount = correct,
        historyJson = history
    )

    private fun row(date: String, result: String, confidence: String = "") =
        "$date|$result|10|A|$confidence||"

    @Test
    fun `concepts group by source note, count questions and sort weakest first`() {
        val rows = Analytics.concepts(
            listOf(
                question("a1", "Course/Note A.md", attempts = 3, correct = 1),
                question("a2", "Course/Note A.md", attempts = 1, correct = 1),
                question("b1", "Course/Note B.md", attempts = 2, correct = 2),
                question("c1", "Course/Note C.md"),
                question("plain", "", attempts = 9, correct = 9)
            )
        )
        assertEquals(3, rows.size)
        assertEquals("Note A", rows[0].label)
        assertEquals(2, rows[0].questions)
        assertEquals(4, rows[0].attempts)
        assertEquals(2, rows[0].correct)
        assertEquals(0.5, rows[0].accuracy!!, 0.0001)
        assertEquals("weak", rows[0].band)
        assertEquals("Note B", rows[1].label)
        assertEquals("strong", rows[1].band)
        assertEquals("Note C", rows[2].label)
        assertNull(rows[2].accuracy)
        assertEquals("untried", rows[2].band)
        assertEquals("Untitled note", Analytics.sourceLabel(""))
        assertEquals("Needs work", Analytics.bandLabel("weak"))
        assertEquals("Not tried", Analytics.bandLabel("untried"))
    }

    @Test
    fun `counters cover attempts that history no longer holds`() {
        val q = question(
            "a",
            "N.md",
            attempts = 5,
            correct = 3,
            history = row("2026-12-01", "correct") + "\n" + row("2026-12-02", "correct")
        )
        val concept = Analytics.concepts(listOf(q)).single()
        assertEquals(5, concept.attempts)
        assertEquals(3, concept.correct)
        assertEquals(0.6, concept.accuracy!!, 0.0001)
        assertEquals("developing", concept.band)
    }

    @Test
    fun `calibration buckets rated attempts and keeps explicit zero unrated`() {
        val history = listOf(
            row("2026-12-01", "correct", "2"),
            row("2026-12-02", "incorrect", "2"),
            row("2026-12-03", "correct", "0"),
            row("2026-12-04", "incorrect", ""),
            row("2026-12-05", "correct", "4"),
            row("2026-12-06", "correct", "1")
        ).joinToString("\n")
        val calibration = Analytics.calibration(listOf(question("q", history = history)), listOf("Low", "Mid", "High"))
        assertEquals(listOf("Low", "Mid", "High"), calibration.buckets.map { it.label })
        assertEquals(1, calibration.buckets[0].attempts)
        assertEquals(1.0, calibration.buckets[0].accuracy!!, 0.0001)
        assertEquals(2, calibration.buckets[1].attempts)
        assertEquals(0.5, calibration.buckets[1].accuracy!!, 0.0001)
        assertEquals(0, calibration.buckets[2].attempts)
        assertNull(calibration.buckets[2].accuracy)
        assertEquals(3, calibration.total)
        assertEquals(1, calibration.unrated.attempts)
        assertEquals(1.0, calibration.unrated.accuracy!!, 0.0001)
    }

    @Test
    fun `calibration falls back to the default labels and ignores blank ratings`() {
        val calibration = Analytics.calibration(
            listOf(question("q", history = row("2026-12-01", "correct", ""))),
            listOf("", "", "")
        )
        assertEquals(listOf("Guessing", "Unsure", "Confident"), calibration.buckets.map { it.label })
        assertEquals(0, calibration.total)
        assertEquals(0, calibration.unrated.attempts)
    }

    @Test
    fun `retention counts repeats in Monday weeks and skips the first try`() {
        val today = "2026-12-06" // Sunday
        val q1 = question(
            "a",
            history = listOf(
                row("2026-10-01", "incorrect"),
                row("2026-11-30", "correct"),
                row("2026-12-01", "incorrect"),
                row("2026-12-20", "correct")
            ).joinToString("\n")
        )
        val q2 = question(
            "b",
            history = listOf(
                row("2026-12-01", "incorrect"),
                row("2026-12-02", "correct")
            ).joinToString("\n")
        )
        val retention = Analytics.retention(listOf(q1, q2), today, 8)
        assertEquals(8, retention.weeks.size)
        assertEquals("2026-10-12", retention.weeks.first().start)
        assertEquals("2026-11-30", retention.weeks.last().start)
        assertEquals(3, retention.weeks.last().attempts)
        assertEquals(2, retention.weeks.last().correct)
        assertEquals(2.0 / 3.0, retention.weeks.last().accuracy!!, 0.0001)
        assertEquals(3, retention.attempts)
        assertEquals(2, retention.correct)
        assertEquals(2.0 / 3.0, retention.accuracy!!, 0.0001)
    }

    @Test
    fun `retention is empty before a second attempt`() {
        val one = question("a", history = row("2026-12-05", "correct"))
        val retention = Analytics.retention(listOf(one), "2026-12-06", 8)
        assertEquals(0, retention.attempts)
        assertNull(retention.accuracy)
        assertTrue(retention.weeks.all { it.accuracy == null })
    }

    @Test
    fun `the parser keeps the raw source note for grouping`() {
        val note = """
            ---
            course: Biology
            skill: cells
            difficulty: easy
            question_type: mcq
            choices: ["A · one", "B · two"]
            answer: B
            source_note: "Course/Cell biology.md"
            ---

            ## Question
            Which one?

            ## Answer
            Correct Answer: B
        """.trimIndent()
        val parsed = ObsidianParser.parse("q1", note)
        assertEquals("Course/Cell biology.md", parsed.sourcePath)
        assertEquals("Cell biology.md", parsed.sourceLabel)
        assertEquals("Cell biology", Analytics.concepts(listOf(parsed)).single().label)
    }
}
