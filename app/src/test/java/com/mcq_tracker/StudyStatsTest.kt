package com.mcq_tracker

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.StudyStats
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyStatsTest {
    private fun question(history: String, target: Int = 100) = QuestionEntity(
        id = "cell",
        officialId = "Q1",
        path = "Questions/cell.md",
        targetSeconds = target,
        historyJson = history
    )

    private fun note(history: String) = NoteReviewEntity(
        path = "Notes/cell.md",
        title = "Cell membrane",
        historyJson = history
    )

    private fun row(day: String, result: String, seconds: Int, answer: String = "B") =
        "${day}T10:00:00|$result|$seconds|$answer|2||"

    @Test
    fun `question and whole-note histories feed the same review counts and windows`() {
        val question = question(
            listOf(
                row("2026-12-01", "correct", 20),
                row("2026-12-02", "incorrect", 200, "C"),
                row("2026-12-06", "skipped", 0, "")
            ).joinToString("\n")
        )
        val note = note(
            listOf(
                row("2026-12-01", "correct", 40, "good"),
                row("2026-12-02", "incorrect", 50, "again")
            ).joinToString("\n")
        )

        val report = StudyStats.build(listOf(question), listOf(note), "2026-12-06")

        assertEquals(4, report.totals.reviews)
        assertEquals(4, report.rows.size)
        assertEquals(0, report.totals.cardReviews)
        assertEquals(1, report.totals.questions)
        assertEquals(2, report.totals.studyDays)
        assertEquals(2, report.days.size)
        assertEquals(2, report.weekday.first { it.label == "Wed" }.attempts)
        assertEquals(0.0, report.weekday.first { it.label == "Wed" }.accuracy!!, 0.001)
        assertEquals(2, report.heatmap.activeDays)
        assertEquals(2, report.heatmap.days.first { it.date == "2026-12-01" }.reviews)
        assertEquals(1.0, report.heatmap.days.first { it.date == "2026-12-01" }.minutes, 0.001)
    }

    @Test
    fun `timing keeps the plugin thresholds and target-relative fast and slow counts`() {
        val report = StudyStats.build(
            listOf(
                question(
                    listOf(
                        row("2026-12-01", "correct", 20),
                        row("2026-12-02", "incorrect", 200)
                    ).joinToString("\n"),
                    target = 100
                )
            ),
            emptyList(),
            "2026-12-06"
        )

        assertEquals(2, report.timing.seconds.total)
        assertEquals(110.0, report.timing.averageSeconds!!, 0.001)
        assertEquals(110.0, report.timing.medianSeconds!!, 0.001)
        assertEquals(2, report.timing.targeted)
        assertEquals(1, report.timing.slow.count)
        assertEquals(1, report.timing.fast)
        assertEquals(1.5, report.timing.slow.threshold, 0.001)
    }

    @Test
    fun `distribution boundaries match the plugin`() {
        val dist = StudyStats.distribution(
            listOf(5.0, 15.0, 30.0, 90.0, 200.0, 400.0),
            listOf(10.0, 30.0, 60.0, 120.0, 300.0),
            listOf("<10s", "10–30s", "30–60s", "60–120s", "2–5m", "5m+")
        )

        assertEquals(listOf(1, 1, 1, 1, 1, 1), dist.buckets.map { it.count })
        assertEquals(6, dist.total)
        assertEquals(60.0, dist.median!!, 0.001)
        assertEquals(5.0, dist.min!!, 0.001)
        assertEquals(400.0, dist.max!!, 0.001)
    }

    @Test
    fun `rated whole notes build the button mix but question answers do not`() {
        val notes = listOf(note(listOf(row("2026-12-01", "correct", 10, "good"), row("2026-12-02", "incorrect", 10, "again")).joinToString("\n")))
        val mix = StudyStats.buttonMix(notes)

        assertEquals(2, mix.total)
        assertEquals(1, mix.again)
        assertEquals(1, mix.good)
        assertEquals(0.5, mix.againRate!!, 0.001)
        assertEquals(0, mix.hard)
        assertEquals(0, mix.easy)
    }

    @Test
    fun `card-only panels stay empty instead of treating reviews as cards`() {
        val report = StudyStats.build(
            listOf(question(row("2026-12-01", "correct", 20))),
            listOf(note(row("2026-12-02", "correct", 20, "good"))),
            "2026-12-06"
        )

        assertEquals(0, report.retention.all.attempts)
        assertNull(report.retention.all.retention)
        assertEquals(0, report.retention.byMaturity.getValue("learning").attempts)
        assertNull(report.metrics.memoryNow)
        assertEquals(0, report.metrics.intervals.total)
        assertTrue(report.decks.isEmpty())
        assertEquals(0, report.durability.total)
        assertEquals(0, report.buttonMixByMaturity.all.total)
        assertEquals("All reviews", report.retention.all.label)
    }

    @Test
    fun `heatmap starts on Monday and ends on today`() {
        val map = StudyStats.heatmap(emptyList(), 4, "2026-12-06")

        assertEquals(4, map.weeks.size)
        assertEquals(28, map.days.size)
        assertEquals("2026-11-09", map.days.first().date)
        assertEquals("2026-12-06", map.days.last().date)
        assertTrue(map.days.last().future.not())
    }

    @Test
    fun `note leech streak uses the current consecutive again run`() {
        val again = listOf(
            row("2026-12-01", "incorrect", 10, "again"),
            row("2026-12-02", "incorrect", 10, "again"),
            row("2026-12-03", "incorrect", 10, "again"),
            row("2026-12-04", "incorrect", 10, "again"),
            row("2026-12-05", "incorrect", 10, "again")
        ).joinToString("\n")
        val recovered = (again + "\n" + row("2026-12-06", "correct", 10, "good"))

        assertEquals(5, StudyStats.leechList(listOf(note(again)), 5).single().lapses)
        assertTrue(StudyStats.leechList(listOf(note(recovered)), 5).isEmpty())
        assertEquals(5, StudyStats.leechList(listOf(note(again)), 5).single().lapses)
    }

    @Test
    fun `settings use the plugin bounds and defaults`() {
        val settings = StudyStats.normalizeSettings(maxRows = 999, heatmapWeeks = 1, leechThreshold = 0, durableDays = 99)
        assertEquals(500, settings.maxRows)
        assertEquals(4, settings.heatmapWeeks)
        assertEquals(1, settings.leechThreshold)
        assertEquals(10, settings.durableDays)
        assertEquals(200, StudyStats.normalizeSettings().maxRows)
        assertEquals(12, StudyStats.normalizeSettings().heatmapWeeks)
    }
}
