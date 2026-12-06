package com.mcq_tracker

import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.StudyLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class StudyLogTest {
    private val zone = ZoneId.systemDefault()

    private fun at(day: String, hour: Int, minute: Int): Long =
        LocalDateTime.of(LocalDate.parse(day), java.time.LocalTime.of(hour, minute))
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun session(
        id: String,
        date: String,
        minutes: Int,
        course: String = "",
        source: String = "manual",
        note: String = ""
    ) = StudyLog.Session(
        id = id,
        date = date,
        minutes = minutes,
        course = course,
        source = source,
        note = note
    )

    @Test
    fun `starting a focus session clamps its length and trims its course`() {
        val fallback = FocusTimer.start(0, "  Math  ", now = 1_000)
        assertEquals(25, fallback.targetMinutes)
        assertEquals("Math", fallback.course)
        assertEquals(1_000, fallback.startedAt)
        assertEquals("focus-rs", fallback.sessionId)

        assertEquals(1, FocusTimer.start(-5, now = 1_000).targetMinutes)
        assertEquals(480, FocusTimer.start(900, now = 1_000).targetMinutes)
    }

    @Test
    fun `elapsed time runs only while the clock is running`() {
        val started = FocusTimer.start(25, now = 1_000)
        assertEquals(60_000, FocusTimer.elapsedMs(started, 61_000))

        val paused = FocusTimer.pause(started, 61_000)
        assertNull(paused.runningSince)
        assertEquals(60_000, FocusTimer.elapsedMs(paused, 121_000))

        val resumed = FocusTimer.resume(paused, 121_000)
        assertEquals(90_000, FocusTimer.elapsedMs(resumed, 151_000))
    }

    @Test
    fun `a session left open is capped at four hours`() {
        val started = FocusTimer.start(25, now = 1_000)
        assertEquals(
            FocusTimer.MAX_FOCUS_MS,
            FocusTimer.elapsedMs(started, 1_000 + 5 * 3600 * 1000L)
        )
    }

    @Test
    fun `remaining time and the clock format match the plugin`() {
        val started = FocusTimer.start(25, now = 0)
        assertEquals(15 * 60_000L, FocusTimer.remainingMs(started, 10 * 60_000L))
        assertEquals(0L, FocusTimer.remainingMs(started, 30 * 60_000L))
        assertEquals("0:00", FocusTimer.formatClock(0))
        assertEquals("1:05", FocusTimer.formatClock(65_000))
        assertEquals("1:02:03", FocusTimer.formatClock(3_723_000))
        assertEquals("0:00", FocusTimer.formatClock(-5_000))
    }

    @Test
    fun `a session under a second is not logged`() {
        val started = FocusTimer.start(25, now = at("2026-12-06", 9, 0))
        assertNull(FocusTimer.finish(started, at("2026-12-06", 9, 0) + 999))
    }

    @Test
    fun `finishing records the date, rounded minutes, course and note`() {
        val start = at("2026-12-06", 9, 0)
        val end = start + 30 * 60_000L + 1_000L
        val state = FocusTimer.start(25, "Math", "Read chapter 4", start)
        val logged = FocusTimer.finish(state, end)!!
        assertEquals("2026-12-06", logged.date)
        assertEquals(30, logged.minutes)
        assertEquals(1801, logged.seconds)
        assertEquals("Math", logged.course)
        assertEquals("Read chapter 4", logged.note)
        assertEquals("focus", logged.source)
        assertEquals(start, logged.startedAt)
        assertEquals(end, logged.endedAt)
    }

    @Test
    fun `study summary totals today and the last seven days and caps the goal`() {
        val sessions = listOf(
            session("1", "2026-12-06", 30, "Math"),
            session("2", "2026-12-06", 15, "Biology"),
            session("3", "2026-12-05", 20, "Math"),
            session("4", "2026-11-30", 10, "Math"),
            session("5", "2026-11-28", 5, "Biology")
        )
        val summary = StudyLog.summary(sessions, "2026-12-06", 60)
        assertEquals(45, summary.todayMinutes)
        assertEquals(75, summary.weekMinutes)
        assertEquals(60, summary.goalMinutes)
        assertEquals(75, summary.goalPct)
        assertEquals(2, summary.streak)
        assertEquals(2, summary.sessionsToday)
        assertEquals(mapOf("Math" to 60, "Biology" to 20), summary.byCourse)

        val over = StudyLog.summary(sessions.take(2), "2026-12-06", 30)
        assertEquals(100, over.goalPct)
    }

    @Test
    fun `course totals include a blank course and a goal below five is clamped`() {
        val sessions = listOf(session("1", "2026-12-06", 20), session("2", "2026-12-06", 10, "Math"))
        val summary = StudyLog.summary(sessions, "2026-12-06", 1)
        assertEquals(5, summary.goalMinutes)
        assertEquals(100, summary.goalPct)
        assertEquals(mapOf("No course" to 20, "Math" to 10), summary.byCourse)
        assertEquals(30, summary.todayMinutes)
    }

    @Test
    fun `the streak continues from yesterday but stops at a real gap`() {
        val sessions = listOf(
            session("1", "2026-12-05", 20),
            session("2", "2026-12-04", 20),
            session("3", "2026-12-03", 20),
            session("4", "2026-12-01", 20)
        )
        assertEquals(3, StudyLog.streak(sessions, "2026-12-06"))
        assertEquals(3, StudyLog.streak(sessions, "2026-12-05"))
        assertEquals(0, StudyLog.streak(sessions, "2026-12-08"))
        assertEquals(0, StudyLog.streak(emptyList(), "2026-12-06"))
    }

    @Test
    fun `normalizing drops undated rows and clamps minutes`() {
        val rows = listOf(
            session("1", "not-a-date", 20),
            session("2", "2026-12-06", 0, "  Math  ", "focus", "  chapter  "),
            session("3", "2026-12-06", 5000)
        )
        val normalized = StudyLog.normalize(rows)
        assertEquals(2, normalized.size)
        assertEquals(1, normalized[0].minutes)
        assertEquals("Math", normalized[0].course)
        assertEquals("chapter", normalized[0].note)
        assertEquals("focus", normalized[0].source)
        assertEquals(StudyLog.MAX_MINUTES, normalized[1].minutes)
        assertTrue(normalized.all { StudyLog.validDate(it.date) })
    }

    @Test
    fun `a manual entry clamps minutes and falls back to today for a bad date`() {
        val now = at("2026-12-06", 9, 0)
        val entry = StudyLog.manual("2026-12-01", 5000, "  Math  ", "  chapter  ", now)
        assertEquals("2026-12-01", entry.date)
        assertEquals(StudyLog.MAX_MINUTES, entry.minutes)
        assertEquals("Math", entry.course)
        assertEquals("chapter", entry.note)
        assertEquals("manual", entry.source)

        assertEquals("2026-12-06", StudyLog.manual("12/01/2026", 30, now = now).date)
        assertEquals(1, StudyLog.manual("2026-12-01", 0, now = now).minutes)
    }
}
