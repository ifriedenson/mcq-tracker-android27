package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Insights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private fun question(
        id: String,
        attempts: Int = 0,
        correct: Int = 0,
        course: String = "",
        skill: String = "",
        difficulty: String = "",
        nextReview: String? = null,
        result: String = "",
        lastErrorType: String = "",
        studyStatus: String = "active",
        dateAttempted: String? = null,
        history: List<String> = emptyList()
    ) = QuestionEntity(
        id = id,
        officialId = "Q-$id",
        course = course,
        skill = skill,
        difficulty = difficulty,
        attempts = attempts,
        correctCount = correct,
        nextReview = nextReview,
        result = result,
        lastErrorType = lastErrorType,
        studyStatus = studyStatus,
        dateAttempted = dateAttempted,
        historyJson = history.joinToString("\n")
    )

    private fun row(day: String, result: String, error: String = "") =
        "${day}T10:00:00|$result|10|A|2|$error|"

    @Test
    fun `all-time accuracy uses the counters and windowed accuracy uses dated history`() {
        val q = question("q", attempts = 4, correct = 3)
        assertEquals(0.75, Insights.accuracy(q, 0, "2026-12-06")!!, 0.001)
        assertNull(Insights.accuracy(question("new"), 0, "2026-12-06"))

        val windowed = question(
            "w",
            attempts = 3,
            correct = 1,
            history = listOf(
                row("2026-11-01", "correct"),
                row("2026-12-01", "incorrect"),
                row("2026-12-03", "correct"),
                "2026-12-04T10:00:00|skipped|0||||"
            )
        )
        assertEquals(0.5, Insights.accuracy(windowed, 7, "2026-12-06")!!, 0.001)
    }

    @Test
    fun `mastery bands follow the plugin thresholds`() {
        val today = "2026-12-06"
        assertEquals("mastered", Insights.bandOf(question("a", attempts = 2, correct = 2), 0, today))
        assertEquals("strong", Insights.bandOf(question("b", attempts = 5, correct = 4), 0, today))
        assertEquals("developing", Insights.bandOf(question("c", attempts = 5, correct = 3), 0, today))
        assertEquals("weak", Insights.bandOf(question("d", attempts = 4, correct = 1), 0, today))
        assertEquals("untried", Insights.bandOf(question("e"), 0, today))
        assertEquals("untried", Insights.bandOf(question("f", attempts = 1, correct = 0), 7, today))
    }

    @Test
    fun `mastery counts the bands, tries and window label`() {
        val today = "2026-12-06"
        val mastery = Insights.mastery(
            listOf(
                question("a", attempts = 2, correct = 2, history = listOf(row("2026-12-05", "correct"), row("2026-12-04", "correct"))),
                question("b", attempts = 5, correct = 3, history = listOf(row("2026-12-05", "incorrect"))),
                question("c", attempts = 4, correct = 1, history = listOf(row("2026-12-05", "incorrect"))),
                question("d", attempts = 1, correct = 0, history = listOf(row("2026-12-05", "incorrect"))),
                question("e")
            ),
            days = 7,
            today = today
        )
        assertEquals(5, mastery.total)
        assertEquals(4, mastery.tried)
        assertEquals(1, mastery.mastered)
        assertEquals("2026-11-30", mastery.since)
        assertEquals("Not tried recently", mastery.bands.first().label)
        assertEquals(1, mastery.bands.first().count)
        assertEquals(0.2, mastery.bands.first().pct, 0.001)
    }

    @Test
    fun `trend compares mastered in the window with the window before it`() {
        val today = "2026-12-06"
        val fresh = Insights.trend(
            listOf(question("a", history = listOf(row("2026-12-05", "correct")))),
            0,
            today
        )
        assertEquals(7, fresh.days)
        assertTrue(fresh.allTime)
        assertEquals(1, fresh.delta)
        assertEquals("up", fresh.direction)
        assertTrue(Insights.trendText(fresh).contains("No earlier attempts"))

        val flat = Insights.trend(
            listOf(question("a", history = listOf(row("2026-12-05", "correct"), row("2026-11-25", "correct")))),
            7,
            today
        )
        assertEquals(0, flat.delta)
        assertTrue(flat.hasComparison)
        assertEquals("No change in mastered questions vs the previous 7 days.", Insights.trendText(flat))

        val up = Insights.trend(
            listOf(question("a", history = listOf(row("2026-12-05", "correct"), row("2026-11-25", "incorrect")))),
            7,
            today
        )
        assertEquals("+1 mastered vs the previous 7 days.", Insights.trendText(up))
    }

    @Test
    fun `weekly activity is Monday-first and ignores future rows`() {
        val weeks = Insights.weeks(
            listOf(
                question(
                    "q",
                    history = listOf(
                        row("2026-12-01", "correct"),
                        row("2026-11-17", "incorrect"),
                        row("2026-12-10", "correct")
                    )
                )
            ),
            "2026-12-06",
            4
        )
        assertEquals(listOf("2026-11-09", "2026-11-16", "2026-11-23", "2026-11-30"), weeks.map { it.start })
        assertEquals(2, weeks.sumOf { it.attempts })
        assertEquals(1, weeks[1].attempts)
        assertEquals(0.0, weeks[1].accuracy!!, 0.001)
        assertEquals(1, weeks[3].attempts)
        assertEquals(1, weeks[3].activeDays)
    }

    @Test
    fun `momentum compares the last week with the one before`() {
        val weeks = listOf(
            Insights.Week("2026-11-23", 4, 1, 0.25, 2),
            Insights.Week("2026-11-30", 2, 1, 0.5, 1)
        )
        val momentum = Insights.momentum(weeks)!!
        assertEquals(-2, momentum.attemptsDelta)
        assertEquals(25, momentum.accuracyDelta)
        assertNull(Insights.momentum(listOf(weeks.first()))!!.attemptsDelta)
    }

    @Test
    fun `course scopes sort case-insensitively and filter by course key`() {
        val questions = listOf(
            question("a", course = "bio"),
            question("b", course = "Chem"),
            question("c", course = "BIO"),
            question("d", course = "  ")
        )
        assertEquals(listOf("bio", "Chem"), Insights.scopes(questions))
        assertEquals(listOf("a", "c"), Insights.inScope(questions, "Bio").map { it.id })
        assertEquals(4, Insights.inScope(questions, "").size)
    }

    @Test
    fun `next counts due, new and hidden and finds the weakest skill`() {
        val next = Insights.next(
            listOf(
                question("due", attempts = 2, correct = 1, nextReview = "2026-12-05", skill = "Cells"),
                question("new", skill = "Cells"),
                question("hidden", studyStatus = "excluded", attempts = 3, correct = 0)
            ),
            "2026-12-06"
        )
        assertEquals(1, next.due)
        assertEquals(1, next.fresh)
        assertEquals(1, next.hidden)
        assertEquals("Cells", next.weak!!.skill)
    }

    @Test
    fun `error log groups by reason, typed groups first, and counts every miss`() {
        val groups = Insights.errorLog(
            listOf(
                question(
                    "a",
                    result = "incorrect",
                    lastErrorType = "careless",
                    history = listOf(row("2026-12-01", "incorrect", "careless"), row("2026-12-02", "incorrect", "careless"))
                ),
                question("b", result = "incorrect", lastErrorType = "misread"),
                question("c", result = "incorrect")
            )
        )
        assertEquals(listOf("careless", "misread", ""), groups.map { it.type })
        assertEquals(2, groups[0].total)
        assertEquals(1, groups[0].notes.size)
        assertEquals(0, groups[1].total)
        assertEquals(1, groups[2].total)
    }

    @Test
    fun `error rows carry the label, skill, difficulty and attempted date, newest first`() {
        val groups = Insights.errorLog(
            listOf(
                question(
                    "old",
                    result = "incorrect",
                    lastErrorType = "careless",
                    skill = "Cells",
                    difficulty = "easy",
                    dateAttempted = "2026-12-01"
                ),
                question(
                    "new",
                    result = "incorrect",
                    lastErrorType = "careless",
                    skill = "Genetics",
                    difficulty = "hard",
                    dateAttempted = "2026-12-04"
                )
            )
        )
        val notes = groups.first().notes
        assertEquals(listOf("new", "old"), notes.map { it.questionId })
        assertEquals("Q-new", notes.first().label)
        assertEquals("Genetics", notes.first().skill)
        assertEquals("hard", notes.first().difficulty)
        assertEquals("2026-12-04", notes.first().dateAttempted)
    }

    @Test
    fun `band practice only starts studyable questions`() {
        val pool = Insights.bandQuestions(
            listOf(
                question("weak", attempts = 2, correct = 0),
                question("hidden", attempts = 2, correct = 0, studyStatus = "excluded")
            ),
            "weak",
            0,
            "2026-12-06"
        )
        assertEquals(listOf("weak"), pool.map { it.id })
    }
}
