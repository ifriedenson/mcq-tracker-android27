package com.mcq_tracker

import com.mcq_tracker.domain.Pomodoro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroTest {
    private val settings = Pomodoro.settings()

    @Test
    fun `settings use the plugin defaults and clamp every length`() {
        assertEquals(25, settings.workMinutes)
        assertEquals(5, settings.shortBreakMinutes)
        assertEquals(15, settings.longBreakMinutes)
        assertEquals(4, settings.longBreakEvery)
        assertFalse(settings.autoStartBreaks)
        assertFalse(settings.autoStartWork)
        assertTrue(settings.enabled)

        val low = Pomodoro.settings(workMinutes = 0, shortBreakMinutes = 0, longBreakMinutes = 0, longBreakEvery = 1)
        assertEquals(1, low.workMinutes)
        assertEquals(1, low.shortBreakMinutes)
        assertEquals(1, low.longBreakMinutes)
        assertEquals(2, low.longBreakEvery)
        val high = Pomodoro.settings(workMinutes = 999, shortBreakMinutes = 999, longBreakMinutes = 999, longBreakEvery = 99)
        assertEquals(180, high.workMinutes)
        assertEquals(180, high.shortBreakMinutes)
        assertEquals(180, high.longBreakMinutes)
        assertEquals(12, high.longBreakEvery)
    }

    @Test
    fun `phase seconds and labels follow the settings`() {
        assertEquals(1500, Pomodoro.phaseSeconds(settings, "work"))
        assertEquals(300, Pomodoro.phaseSeconds(settings, "short"))
        assertEquals(900, Pomodoro.phaseSeconds(settings, "long"))
        assertEquals("Focus", Pomodoro.phaseLabel("work"))
        assertEquals("Short break", Pomodoro.phaseLabel("short"))
        assertEquals("Long break", Pomodoro.phaseLabel("long"))
    }

    @Test
    fun `a long break lands on every fourth work session`() {
        assertEquals("short", Pomodoro.nextPhase(settings, "work", 1))
        assertEquals("short", Pomodoro.nextPhase(settings, "work", 3))
        assertEquals("long", Pomodoro.nextPhase(settings, "work", 4))
        assertEquals("long", Pomodoro.nextPhase(settings, "work", 8))
        assertEquals("work", Pomodoro.nextPhase(settings, "short", 2))
        assertEquals("work", Pomodoro.nextPhase(settings, "long", 4))
    }

    @Test
    fun `pausing subtracts the real elapsed seconds and resuming keeps the rest`() {
        val running = Pomodoro.start(Pomodoro.State(remainingSec = 1500), 100_000)
        assertTrue(running.running)
        assertEquals(100_000, running.startedAt)
        val paused = Pomodoro.pause(running, 160_000)
        assertFalse(paused.running)
        assertEquals(0, paused.startedAt)
        assertEquals(1440, paused.remainingSec)
        val resumed = Pomodoro.start(paused, 200_000)
        assertTrue(resumed.running)
        assertEquals(1440, resumed.remainingSec)
    }

    @Test
    fun `a partial tick rebases the clock without losing seconds`() {
        val running = Pomodoro.start(Pomodoro.State(remainingSec = 1500), 1_000)
        val tick = Pomodoro.tick(settings, running, 11_000)
        assertEquals(1490, tick.state.remainingSec)
        assertEquals(11_000, tick.state.startedAt)
        assertEquals(null, tick.completedPhase)
    }

    @Test
    fun `a finished focus phase counts a work session and moves to the break`() {
        val running = Pomodoro.State(
            phase = "work",
            remainingSec = 1,
            running = true,
            startedAt = 0
        )
        val tick = Pomodoro.tick(settings, running, 2_000)
        assertEquals("work", tick.completedPhase)
        assertEquals("short", tick.state.phase)
        assertEquals(1, tick.state.workSessions)
        assertEquals(1, tick.state.completed)
        assertEquals(300, tick.state.remainingSec)
        assertFalse(tick.state.running)
        assertEquals("work", tick.state.lastCompleted)
    }

    @Test
    fun `auto-start follows the phase and the rules`() {
        val auto = Pomodoro.settings(autoStartBreaks = true, autoStartWork = false)
        val workDone = Pomodoro.tick(
            auto,
            Pomodoro.State(phase = "work", remainingSec = 0, running = true, startedAt = 0),
            1_000
        )
        assertEquals("short", workDone.state.phase)
        assertTrue(workDone.state.running)
        assertEquals(1_000, workDone.state.startedAt)

        val breakDone = Pomodoro.tick(
            auto,
            Pomodoro.State(phase = "short", remainingSec = 0, running = true, startedAt = 0),
            5_000
        )
        assertEquals("work", breakDone.state.phase)
        assertFalse(breakDone.state.running)
        assertEquals(0, breakDone.state.startedAt)
        assertEquals(1, breakDone.state.completed)
        assertEquals(0, breakDone.state.workSessions)
    }

    @Test
    fun `the fourth focus session earns the long break`() {
        val tick = Pomodoro.tick(
            settings,
            Pomodoro.State(phase = "work", remainingSec = 0, running = true, startedAt = 0, workSessions = 3),
            1_000
        )
        assertEquals("long", tick.state.phase)
        assertEquals(4, tick.state.workSessions)
        assertEquals(900, tick.state.remainingSec)
    }

    @Test
    fun `skipping focus does not count a session and keeps the run state`() {
        val running = Pomodoro.State(phase = "work", remainingSec = 120, running = true, startedAt = 5)
        val skip = Pomodoro.skip(settings, running, 10_000)
        assertEquals("work", skip.skippedPhase)
        assertEquals("short", skip.state.phase)
        assertEquals(0, skip.state.workSessions)
        assertEquals(1, skip.state.skipped)
        assertTrue(skip.state.running)
        assertEquals(300, skip.state.remainingSec)

        val again = Pomodoro.skip(settings, skip.state, 11_000)
        assertEquals("work", again.state.phase)
        assertEquals(2, again.state.skipped)
    }

    @Test
    fun `reset returns the whole cycle to a stopped focus phase`() {
        val reset = Pomodoro.reset(settings)
        assertEquals("work", reset.phase)
        assertEquals(1500, reset.remainingSec)
        assertFalse(reset.running)
        assertEquals(0, reset.workSessions)
        assertEquals(0, reset.completed)
        assertEquals(0, reset.skipped)
        assertEquals("", reset.lastCompleted)
    }

    @Test
    fun `the clock formats minutes and seconds like the plugin`() {
        assertEquals("00:00", Pomodoro.formatTime(0))
        assertEquals("25:00", Pomodoro.formatTime(1500))
        assertEquals("01:05", Pomodoro.formatTime(65))
        assertEquals("00:00", Pomodoro.formatTime(-5))
    }

    @Test
    fun `the snapshot counts down while running and freezes while paused`() {
        val running = Pomodoro.start(Pomodoro.State(remainingSec = 1500), 1_000)
        val live = Pomodoro.snapshot(settings, running, 61_000)
        assertEquals(1440, live.remaining)
        assertEquals("24:00", live.display)
        assertEquals(1500, live.phaseSeconds)
        assertEquals("Focus", live.label)

        val paused = Pomodoro.pause(running, 61_000)
        val frozen = Pomodoro.snapshot(settings, paused, 121_000)
        assertEquals(1440, frozen.remaining)
        assertFalse(frozen.running)
    }
}
