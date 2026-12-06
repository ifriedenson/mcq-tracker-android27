package com.mcq_tracker.domain

/**
 * Port of `src/pomodoro.js`: a standalone work/break clock.
 *
 * It is independent of notes and practice: completing a phase increments the
 * phase counters only. It does not record an attempt, time spent or a streak,
 * and it does not write a study session (that is the separate focus log in the
 * plugin, which the app has not ported).
 */
object Pomodoro {
    val PHASES = listOf("work", "short", "long")
    const val MAX_MINUTES = 180

    data class Settings(
        val enabled: Boolean = true,
        val workMinutes: Int = 25,
        val shortBreakMinutes: Int = 5,
        val longBreakMinutes: Int = 15,
        val longBreakEvery: Int = 4,
        val autoStartBreaks: Boolean = false,
        val autoStartWork: Boolean = false,
        val soundEnabled: Boolean = true
    )

    data class State(
        val phase: String = "work",
        val remainingSec: Int = 25 * 60,
        val running: Boolean = false,
        val startedAt: Long = 0L,
        val workSessions: Int = 0,
        val completed: Int = 0,
        val skipped: Int = 0,
        val lastCompleted: String = ""
    )

    data class Snapshot(
        val label: String,
        val phaseSeconds: Int,
        val remaining: Int,
        val display: String,
        val running: Boolean,
        val completed: Int,
        val workSessions: Int
    )

    data class Tick(val state: State, val completedPhase: String?)
    data class Skip(val state: State, val skippedPhase: String)

    private fun clampMinutes(value: Int?, fallback: Int): Int =
        (value ?: fallback).coerceIn(1, MAX_MINUTES)

    fun settings(
        enabled: Boolean = true,
        workMinutes: Int? = null,
        shortBreakMinutes: Int? = null,
        longBreakMinutes: Int? = null,
        longBreakEvery: Int? = null,
        autoStartBreaks: Boolean = false,
        autoStartWork: Boolean = false,
        soundEnabled: Boolean = true
    ): Settings = Settings(
        enabled = enabled,
        workMinutes = clampMinutes(workMinutes, 25),
        shortBreakMinutes = clampMinutes(shortBreakMinutes, 5),
        longBreakMinutes = clampMinutes(longBreakMinutes, 15),
        longBreakEvery = (longBreakEvery ?: 4).coerceIn(2, 12),
        autoStartBreaks = autoStartBreaks,
        autoStartWork = autoStartWork,
        soundEnabled = soundEnabled
    )

    fun settingsFrom(
        enabled: Boolean,
        work: Int,
        short: Int,
        long: Int,
        every: Int,
        autoBreaks: Boolean,
        autoWork: Boolean,
        sound: Boolean
    ): Settings = settings(enabled, work, short, long, every, autoBreaks, autoWork, sound)

    fun normalizeState(
        phase: String?,
        remainingSec: Int,
        running: Boolean,
        startedAt: Long,
        workSessions: Int,
        completed: Int,
        skipped: Int,
        lastCompleted: String?
    ): State = State(
        phase = phase?.takeIf { it in PHASES } ?: "work",
        remainingSec = remainingSec.coerceAtLeast(0),
        running = running,
        startedAt = startedAt.coerceAtLeast(0),
        workSessions = workSessions.coerceAtLeast(0),
        completed = completed.coerceAtLeast(0),
        skipped = skipped.coerceAtLeast(0),
        lastCompleted = lastCompleted.orEmpty()
    )

    /** A saved state with no remaining time starts at its phase length, like `normalizePomodoroSettings`. */
    fun normalizeSettingsState(settings: Settings, state: State): State =
        if (state.remainingSec == 0) state.copy(remainingSec = phaseSeconds(settings, state.phase)) else state

    fun phaseSeconds(settings: Settings, phase: String): Int = when (phase) {
        "short" -> clampMinutes(settings.shortBreakMinutes, 5) * 60
        "long" -> clampMinutes(settings.longBreakMinutes, 15) * 60
        else -> clampMinutes(settings.workMinutes, 25) * 60
    }

    fun phaseLabel(phase: String): String = when (phase) {
        "short" -> "Short break"
        "long" -> "Long break"
        else -> "Focus"
    }

    fun nextPhase(settings: Settings, phase: String, workSessions: Int): String {
        if (phase != "work") return "work"
        val every = settings.longBreakEvery.coerceIn(2, 12)
        return if (workSessions > 0 && workSessions % every == 0) "long" else "short"
    }

    fun autoStartFor(settings: Settings, phase: String): Boolean =
        if (phase == "work") settings.autoStartWork else settings.autoStartBreaks

    fun start(state: State, nowMillis: Long): State =
        if (state.running) state
        else state.copy(running = true, startedAt = nowMillis, remainingSec = state.remainingSec.coerceAtLeast(0))

    fun pause(state: State, nowMillis: Long): State {
        if (!state.running) return state
        val elapsed = ((nowMillis - state.startedAt).coerceAtLeast(0L) / 1000).toInt()
        return state.copy(running = false, startedAt = 0, remainingSec = (state.remainingSec - elapsed).coerceAtLeast(0))
    }

    fun reset(settings: Settings): State = State(
        phase = "work",
        remainingSec = phaseSeconds(settings, "work"),
        running = false,
        startedAt = 0,
        workSessions = 0,
        completed = 0,
        skipped = 0,
        lastCompleted = ""
    )

    /** Advance exactly one phase when the clock reaches zero, using the wall clock. */
    fun tick(settings: Settings, state: State, nowMillis: Long): Tick {
        if (!state.running) return Tick(state, null)
        val elapsed = ((nowMillis - state.startedAt).coerceAtLeast(0L) / 1000).toInt()
        val left = state.remainingSec - elapsed
        if (left > 0) return Tick(state.copy(remainingSec = left, startedAt = nowMillis), null)

        val finished = state.phase
        val workSessions = state.workSessions + if (finished == "work") 1 else 0
        val next = nextPhase(settings, finished, workSessions)
        val running = autoStartFor(settings, next)
        return Tick(
            state.copy(
                phase = next,
                remainingSec = phaseSeconds(settings, next),
                running = running,
                startedAt = if (running) nowMillis else 0L,
                workSessions = workSessions,
                completed = state.completed + 1,
                lastCompleted = finished
            ),
            finished
        )
    }

    /** Skipping focus does not count a work session. */
    fun skip(settings: Settings, state: State, nowMillis: Long): Skip {
        val next = nextPhase(settings, state.phase, state.workSessions)
        val running = state.running || autoStartFor(settings, next)
        return Skip(
            state.copy(
                phase = next,
                remainingSec = phaseSeconds(settings, next),
                running = running,
                startedAt = if (running) nowMillis else 0L,
                skipped = state.skipped + 1
            ),
            state.phase
        )
    }

    fun formatTime(seconds: Int): String {
        val total = seconds.coerceAtLeast(0)
        return "%02d:%02d".format(total / 60, total % 60)
    }

    fun snapshot(settings: Settings, state: State, nowMillis: Long): Snapshot {
        val total = phaseSeconds(settings, state.phase)
        val elapsed = if (state.running && state.startedAt > 0) {
            ((nowMillis - state.startedAt).coerceAtLeast(0L) / 1000).toInt()
        } else 0
        val remaining = (state.remainingSec - elapsed).coerceAtLeast(0)
        return Snapshot(
            label = phaseLabel(state.phase),
            phaseSeconds = total,
            remaining = remaining,
            display = formatTime(remaining),
            running = state.running,
            completed = state.completed,
            workSessions = state.workSessions
        )
    }
}
