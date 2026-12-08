package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.Reminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ReminderTest {
    private val day = "2026-12-06"
    private val now = LocalDateTime.of(2026, 12, 6, 9, 0)

    private fun q(id: String, attempts: Int = 0, next: String? = null, status: String = "active") =
        QuestionEntity(id = id, attempts = attempts, nextReview = next, studyStatus = status)

    private fun daily(enabled: Boolean = false, lastCompleted: String = "") =
        DailyQuiz.Model(enabled = enabled, lastCompleted = lastCompleted)

    @Test
    fun `defaults are off at nine and invalid dates fall back`() {
        val model = Reminder.normalize(
            Reminder.Model(hour = 99, lastShown = "yesterday", dismissed = "2026-12-06T09:00")
        )
        assertFalse(model.enabled)
        assertFalse(model.osNotifications)
        assertEquals(23, model.hour)
        assertEquals("", model.lastShown)
        assertEquals("2026-12-06", model.dismissed)
        assertEquals(0, Reminder.normalize(Reminder.Model(hour = -3)).hour)
    }

    @Test
    fun `the text prefers due then new then the daily quiz with the plugin wording`() {
        assertEquals("1 question due today", Reminder.text(Reminder.Counts(due = 1, fresh = 4, daily = true)))
        assertEquals("3 questions due today", Reminder.text(Reminder.Counts(due = 3, fresh = 4, daily = true)))
        assertEquals("1 new question ready", Reminder.text(Reminder.Counts(due = 0, fresh = 1, daily = true)))
        assertEquals("2 new questions ready", Reminder.text(Reminder.Counts(due = 0, fresh = 2, daily = true)))
        assertEquals("Today's daily quiz is ready", Reminder.text(Reminder.Counts(daily = true)))
        assertEquals("", Reminder.text(Reminder.Counts()))
    }

    @Test
    fun `the card waits for the hour and stays visible after it was shown`() {
        val counts = Reminder.Counts(due = 2)
        val early = Reminder.info(Reminder.Model(enabled = true, hour = 9), counts, LocalDateTime.of(2026, 12, 6, 8, 59))
        assertFalse(early.visible)
        assertFalse(early.freshNudge)

        val due = Reminder.info(Reminder.Model(enabled = true, hour = 9), counts, now)
        assertTrue(due.visible)
        assertTrue(due.freshNudge)
        assertEquals("2 questions due today", due.text)

        val shown = Reminder.info(Reminder.Model(enabled = true, hour = 9, lastShown = day), counts, now)
        assertTrue(shown.visible)
        assertFalse(shown.freshNudge)
    }

    @Test
    fun `disabled and dismissed days hide the card but later days return`() {
        val counts = Reminder.Counts(fresh = 2)
        assertFalse(Reminder.info(Reminder.Model(enabled = false), counts, now).visible)
        assertFalse(
            Reminder.info(Reminder.Model(enabled = true, hour = 9, dismissed = day), counts, now).visible
        )
        assertTrue(
            Reminder.info(Reminder.Model(enabled = true, hour = 9, dismissed = "2026-12-05"), counts, now).visible
        )
    }

    @Test
    fun `mark shown and dismiss write the local day`() {
        val shown = Reminder.markShown(Reminder.Model(enabled = true), now)
        assertEquals(day, shown.lastShown)
        assertEquals("", shown.dismissed)
        val dismissed = Reminder.dismiss(Reminder.Model(enabled = true), now)
        assertEquals(day, dismissed.lastShown)
        assertEquals(day, dismissed.dismissed)
    }

    @Test
    fun `counts use studyable due and new rows and today's daily quiz`() {
        val questions = listOf(
            q("due", attempts = 2, next = "2026-12-05"),
            q("future", attempts = 2, next = "2026-12-07"),
            q("fresh"),
            q("fresh-hidden", status = "suspended"),
            q("due-hidden", attempts = 1, next = "2026-12-05", status = "suspended")
        )
        val counts = Reminder.counts(questions, daily(enabled = true), day)
        assertEquals(1, counts.due)
        assertEquals(1, counts.fresh)
        assertTrue(counts.daily)

        val done = Reminder.counts(questions, daily(enabled = true, lastCompleted = day), day)
        assertFalse(done.daily)
        assertFalse(Reminder.counts(questions, daily(enabled = false), day).daily)
    }

    @Test
    fun `the next trigger is the coming hour or tomorrow`() {
        assertEquals(
            LocalDateTime.of(2026, 12, 6, 9, 0),
            Reminder.nextTrigger(9, LocalDateTime.of(2026, 12, 6, 8, 59))
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 7, 9, 0),
            Reminder.nextTrigger(9, LocalDateTime.of(2026, 12, 6, 9, 0))
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 7, 9, 0),
            Reminder.nextTrigger(9, LocalDateTime.of(2026, 12, 6, 9, 1))
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 7, 0, 0),
            Reminder.nextTrigger(0, LocalDateTime.of(2026, 12, 6, 23, 0))
        )
    }

    @Test
    fun `the notification body is capped at the plugin limit`() {
        assertEquals("short", Reminder.clampBody("  short  "))
        val long = "x".repeat(Reminder.MAX_BODY + 20)
        val capped = Reminder.clampBody(long)
        assertEquals(Reminder.MAX_BODY, capped.length)
        assertTrue(capped.endsWith("…"))
    }
}
