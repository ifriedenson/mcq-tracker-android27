package com.mcq_tracker

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.domain.ReviewCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewCalendarTest {
    private fun note(
        path: String,
        title: String = path,
        due: String? = null,
        attempts: Int = 0,
        seconds: Int = 0,
        set: String = "Marked notes",
        studyStatus: String = "active",
        knownUntil: String? = null,
        excluded: Boolean = false
    ) = NoteReviewEntity(
        path = path,
        title = title,
        due = due,
        attempts = attempts,
        timeSpentTotal = seconds,
        set = set,
        studyStatus = studyStatus,
        knownUntil = knownUntil,
        excluded = excluded
    )

    @Test
    fun `settings clamp the estimates and normalise the week start`() {
        val low = ReviewCalendar.settings(noteMinutes = 0.1, cardMinutes = 0.1)
        assertEquals(0.25, low.noteMinutes, 0.001)
        assertEquals(0.25, low.cardMinutes, 0.001)
        val high = ReviewCalendar.settings(noteMinutes = 99.0, cardMinutes = 99.0)
        assertEquals(60.0, high.noteMinutes, 0.001)
        assertEquals(60.0, high.cardMinutes, 0.001)
        assertEquals("sunday", ReviewCalendar.settings(weekStartsOn = "Sunday").weekStartsOn)
        assertEquals("monday", ReviewCalendar.settings(weekStartsOn = "funday").weekStartsOn)
        assertTrue(ReviewCalendar.settings().enabled)
    }

    @Test
    fun `new notes are due today and an overdue note folds into today`() {
        val forecast = ReviewCalendar.build(
            listOf(
                note("new.md", attempts = 0),
                note("late.md", due = "2026-12-04", attempts = 1),
                note("later.md", due = "2026-12-09", attempts = 1)
            ),
            ReviewCalendar.settings(),
            "2026-12-06"
        )
        assertEquals(45, forecast.days.size)
        assertEquals("2026-12-06", forecast.days.first().date)
        assertEquals(1, forecast.overdue)
        assertEquals(3, forecast.totals.notes)
        assertEquals(3, forecast.totals.due)
        assertEquals(0, forecast.totals.cards)

        val today = forecast.days.first()
        assertEquals(listOf("new.md", "late.md"), today.notes.map { it.path })
        assertEquals(2, today.total)
        assertEquals(1, forecast.days.first { it.date == "2026-12-09" }.total)
        assertEquals(3, forecast.next7.total)
    }

    @Test
    fun `workload uses the note's own average or the calendar fallback`() {
        val forecast = ReviewCalendar.build(
            listOf(
                note("fast.md", attempts = 2, seconds = 360),
                note("new.md", attempts = 0)
            ),
            ReviewCalendar.settings(noteMinutes = 5.0),
            "2026-12-06"
        )
        assertEquals(3.0, forecast.days.first().notes.first { it.path == "fast.md" }.minutes, 0.001)
        assertEquals(5.0, forecast.days.first().notes.first { it.path == "new.md" }.minutes, 0.001)
        assertEquals(8.0, forecast.days.first().minutes, 0.001)
    }

    @Test
    fun `a row beyond the forecast window counts as due but has no bucket`() {
        val forecast = ReviewCalendar.build(
            listOf(note("new.md"), note("far.md", due = "2026-12-20", attempts = 1)),
            ReviewCalendar.settings(),
            "2026-12-06",
            days = 3
        )
        assertEquals(3, forecast.days.size)
        assertEquals(2, forecast.totals.notes)
        assertEquals(2.0, forecast.totals.minutes, 0.001)
        assertEquals(1, forecast.next7.total)
    }

    @Test
    fun `excluded, Known and suspended notes leave the forecast`() {
        val forecast = ReviewCalendar.build(
            listOf(
                note("excluded.md", excluded = true),
                note("known.md", studyStatus = "known", knownUntil = "2026-12-20"),
                note("suspended.md", studyStatus = "suspended"),
                note("active.md")
            ),
            ReviewCalendar.settings(),
            "2026-12-06"
        )
        assertEquals(listOf("active.md"), forecast.notes.map { it.path })
    }

    @Test
    fun `the Monday month grid pads with the previous and next month`() {
        val forecast = ReviewCalendar.build(emptyList(), ReviewCalendar.settings(), "2026-12-06")
        val cells = ReviewCalendar.cells(forecast, 2026, 12, "monday", "2026-12-06")
        assertEquals(35, cells.size)
        assertEquals(0, cells.size % 7)
        assertEquals("2026-11-30", cells.first().key)
        assertEquals("2027-01-03", cells.last().key)
        assertFalse(cells.first().inMonth)
        assertTrue(cells.first { it.key == "2026-12-01" }.inMonth)
    }

    @Test
    fun `the Sunday grid starts a day earlier`() {
        val forecast = ReviewCalendar.build(emptyList(), ReviewCalendar.settings(), "2026-12-06")
        val cells = ReviewCalendar.cells(forecast, 2026, 12, "sunday", "2026-12-06")
        assertEquals("2026-11-29", cells.first().key)
        assertEquals(35, cells.size)
        assertEquals("2027-01-02", cells.last().key)
    }

    @Test
    fun `cells carry the day's count and minutes and mark today`() {
        val forecast = ReviewCalendar.build(
            listOf(note("new.md"), note("later.md", due = "2026-12-09", attempts = 1)),
            ReviewCalendar.settings(),
            "2026-12-06"
        )
        val cells = ReviewCalendar.cells(forecast, 2026, 12, "monday", "2026-12-06")
        val today = cells.first { it.key == "2026-12-06" }
        assertTrue(today.isToday)
        assertEquals(1, today.total)
        val later = cells.first { it.key == "2026-12-09" }
        assertEquals(1, later.total)
        assertEquals(2.0, later.minutes, 0.001)
        val january = cells.first { it.key == "2027-01-01" }
        assertEquals(0, january.total)
        assertFalse(january.isToday)
    }

    @Test
    fun `labels match the plugin wording`() {
        assertEquals("Sunday, December 6", ReviewCalendar.dayLabel("2026-12-06"))
        assertEquals("December 2026", ReviewCalendar.monthLabel(2026, 12))
        assertEquals(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), ReviewCalendar.weekLabels("monday"))
        assertEquals(listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"), ReviewCalendar.weekLabels("sunday"))
        assertEquals("not-a-date", ReviewCalendar.dayLabel("not-a-date"))
    }

    @Test
    fun `week start and day arithmetic use calendar days`() {
        assertEquals("2026-11-30", ReviewCalendar.startOfWeek("2026-12-06", "monday"))
        assertEquals("2026-12-06", ReviewCalendar.startOfWeek("2026-12-06", "sunday"))
        assertEquals("2026-12-07", ReviewCalendar.addDays("2026-12-06", 1))
        assertEquals("2026-12-05", ReviewCalendar.addDays("2026-12-06", -1))
        assertEquals("2026-12-06", ReviewCalendar.validDay("2026-12-06T10:00:00"))
        assertEquals(null, ReviewCalendar.validDay("December 6"))
    }
}
