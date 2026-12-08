package com.mcq_tracker

import com.mcq_tracker.domain.Frq
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrqTest {
    private fun criterion(id: String, points: Double) = Frq.Criterion(id = id, label = id, points = points)
    private val rubric = Frq.Rubric(listOf(criterion("thesis", 2.0), criterion("evidence", 3.0)))

    private fun prompt(
        id: String = "p1",
        attempts: Int = 0,
        percent: Double? = null,
        missed: List<String> = emptyList(),
        gradedOn: String = "",
        nextReview: String = ""
    ) = Frq.Prompt(
        id = id,
        course = "AP Biology",
        title = "Prompt $id",
        rubric = rubric,
        attempts = attempts,
        lastPercent = percent,
        missed = missed,
        gradedOn = gradedOn,
        nextReview = nextReview
    )

    @Test
    fun reviewIntervalFollowsTheScoreBands() {
        assertEquals(14, Frq.reviewIntervalDays(95.0, 0))
        assertEquals(14, Frq.reviewIntervalDays(90.0, 0))
        assertEquals(7, Frq.reviewIntervalDays(85.0, 0))
        assertEquals(3, Frq.reviewIntervalDays(65.0, 0))
        assertEquals(1, Frq.reviewIntervalDays(40.0, 0))
        assertEquals(1, Frq.reviewIntervalDays(null, 0))
    }

    @Test
    fun oneMissedCriterionCapsTheIntervalAtThreeDays() {
        assertEquals(3, Frq.reviewIntervalDays(100.0, 1))
        assertEquals(3, Frq.reviewIntervalDays(85.0, 2))
        assertEquals(1, Frq.reviewIntervalDays(40.0, 1))
    }

    @Test
    fun addDaysClampsToAtLeastOneDay() {
        assertEquals("2026-12-22", Frq.addDays("2026-12-08", 14))
        assertEquals("2026-12-09", Frq.addDays("2026-12-08", 0))
        assertEquals("", Frq.addDays("nonsense", 3))
    }

    @Test
    fun scoringClampsEachCriterionAndRoundsThePercent() {
        val scored = Frq.score(rubric, mapOf("thesis" to 1.5, "evidence" to 9.0))
        assertEquals(4.5, scored.earned, 1e-9)
        assertEquals(5.0, scored.max, 1e-9)
        assertEquals(90.0, scored.percent, 1e-9)
        assertEquals("easy", scored.rating)
        assertEquals(listOf("thesis"), scored.missed)
        assertEquals(0.5, scored.criteria.first { it.id == "thesis" }.lost, 1e-9)
    }

    @Test
    fun aMissingCriterionScoresZeroAndStaysVisible() {
        val scored = Frq.score(rubric, mapOf("thesis" to 2.0))
        assertEquals(2.0, scored.earned, 1e-9)
        assertEquals(40.0, scored.percent, 1e-9)
        assertEquals("again", scored.rating)
        assertEquals(listOf("evidence"), scored.missed)
    }

    @Test
    fun anEmptyRubricScoresZeroRatherThanDividing() {
        val scored = Frq.score(Frq.Rubric(emptyList()), emptyMap())
        assertEquals(0.0, scored.max, 1e-9)
        assertEquals(0.0, scored.percent, 1e-9)
        // The plugin maps a zero percent onto the lowest band; saving is blocked before this point.
        assertEquals("again", scored.rating)
    }

    @Test
    fun ratingsUseThePluginBands() {
        assertEquals("again", Frq.percentToRating(49.9))
        assertEquals("hard", Frq.percentToRating(50.0))
        assertEquals("good", Frq.percentToRating(70.0))
        assertEquals("easy", Frq.percentToRating(85.0))
        assertNull(Frq.percentToRating(null).takeIf { it.isNotEmpty() })
        assertEquals("Again", Frq.ratingLabel("again"))
    }

    @Test
    fun clampPointsRoundsToOneDecimal() {
        assertEquals(3.0, Frq.clampPoints(9.0, 3.0), 1e-9)
        assertEquals(0.0, Frq.clampPoints(-1.0, 3.0), 1e-9)
        assertEquals(1.3, Frq.clampPoints(1.26, 3.0), 1e-9)
        assertEquals(0.0, Frq.clampPoints(Double.NaN, 3.0), 1e-9)
    }

    @Test
    fun anUntriedPromptIsNewAndNotDue() {
        val entry = Frq.entry(prompt(), "2026-12-08")
        assertEquals("new", entry.state)
        assertFalse(entry.due)
        assertEquals(0, entry.attempts)
    }

    @Test
    fun aStrongAttemptSchedulesTwoWeeksOut() {
        val entry = Frq.entry(prompt(attempts = 1, percent = 95.0, gradedOn = "2026-12-08"), "2026-12-08")
        assertEquals(14, entry.intervalDays)
        assertEquals("2026-12-22", entry.nextReview)
        assertEquals("scheduled", entry.state)
        assertFalse(entry.due)
    }

    @Test
    fun aPastNextReviewIsDue() {
        val entry = Frq.entry(
            prompt(attempts = 2, percent = 40.0, gradedOn = "2026-11-01", nextReview = "2026-11-02"),
            "2026-12-08"
        )
        assertTrue(entry.due)
        assertEquals("due", entry.state)
    }

    @Test
    fun aSavedNextReviewWinsOverRecomputation() {
        val entry = Frq.entry(
            prompt(attempts = 1, percent = 95.0, gradedOn = "2026-12-01", nextReview = "2026-12-04"),
            "2026-12-08"
        )
        assertEquals("2026-12-04", entry.nextReview)
        assertTrue(entry.due)
    }

    @Test
    fun theQueueRanksDueThenNewThenScheduled() {
        val rows = Frq.queue(
            listOf(
                prompt("scheduled", attempts = 1, percent = 95.0, gradedOn = "2026-12-08"),
                prompt("new"),
                prompt("due", attempts = 1, percent = 30.0, gradedOn = "2026-11-01", nextReview = "2026-11-02")
            ),
            "2026-12-08"
        )
        assertEquals(listOf("due", "new", "scheduled"), rows.map { it.promptId })
    }

    @Test
    fun theTodaySectionOnlyListsDuePrompts() {
        val prompts = listOf(
            prompt("due", attempts = 1, percent = 30.0, gradedOn = "2026-11-01", nextReview = "2026-11-02"),
            prompt("later", attempts = 1, percent = 95.0, gradedOn = "2026-12-08")
        )
        val section = Frq.section(prompts, "2026-12-08")
        assertEquals(1, section.dueCount)
        assertEquals("due", section.due.first().promptId)
        assertEquals(1, section.upcoming)
    }

    @Test
    fun applyAttemptStoresTheSummaryAndTheSchedule() {
        val scored = Frq.score(rubric, mapOf("thesis" to 2.0, "evidence" to 3.0))
        val updated = Frq.applyAttempt(prompt(), scored, "2026-12-08", now = 1L)
        assertEquals(1, updated.attempts)
        assertEquals(100.0, updated.lastPercent ?: 0.0, 1e-9)
        assertEquals("easy", updated.lastRating)
        assertEquals(14, updated.intervalDays)
        assertEquals("2026-12-22", updated.nextReview)
        assertEquals("2026-12-08", updated.gradedOn)
        assertTrue(updated.missed.isEmpty())
    }

    @Test
    fun applyAttemptCountsCumulatively() {
        val scored = Frq.score(rubric, mapOf("thesis" to 1.0))
        val updated = Frq.applyAttempt(prompt(attempts = 3), scored, "2026-12-08")
        assertEquals(4, updated.attempts)
        // A partly awarded criterion is still a miss: 1 of 2 points is not the full point.
        assertEquals(listOf("thesis", "evidence"), updated.missed)
        assertEquals(1, updated.intervalDays)
    }

    @Test
    fun parseRubricReadsTheBracketForm() {
        val parsed = Frq.parseRubric("- [2] Thesis: a clear claim\n- (3) Evidence (2 points)")
        assertEquals(2, parsed.rubric.criteria.size)
        assertEquals("Thesis", parsed.rubric.criteria[0].label)
        assertEquals(2.0, parsed.rubric.criteria[0].points, 1e-9)
        assertEquals("a clear claim", parsed.rubric.criteria[0].description)
        assertEquals(3.0, parsed.rubric.criteria[1].points, 1e-9)
    }

    @Test
    fun parseRubricReadsPointSuffixAndTableForms() {
        val suffix = Frq.parseRubric("- 2 points: Reasoning: because it explains")
        assertEquals(2.0, suffix.rubric.criteria.first().points, 1e-9)
        assertEquals("Reasoning", suffix.rubric.criteria.first().label)
        val table = Frq.parseRubric("| Criterion | Points | Description |\n| --- | --- | --- |\n| Thesis | 2 | clear claim |")
        assertEquals(1, table.rubric.criteria.size)
        assertEquals("Thesis", table.rubric.criteria.first().label)
        assertEquals(2.0, table.rubric.criteria.first().points, 1e-9)
        assertEquals("clear claim", table.rubric.criteria.first().description)
    }

    @Test
    fun aBareBulletDefaultsToOnePointWithAWarning() {
        val parsed = Frq.parseRubric("- Communication")
        assertEquals(1.0, parsed.rubric.criteria.first().points, 1e-9)
        assertEquals(1, parsed.warnings.size)
        assertEquals(1.0, parsed.rubric.maxPoints, 1e-9)
    }

    @Test
    fun percentLineFallsBackToNotScored() {
        val entry = Frq.entry(prompt(), "2026-12-08")
        assertEquals(Frq.NOT_SCORED, Frq.percentLine(entry))
        assertEquals("AP Biology · 90.0% · 1 missed rubric line", Frq.entry(
            prompt(attempts = 1, percent = 90.0, missed = listOf("thesis")), "2026-12-08"
        ).scoreLine)
    }
}
