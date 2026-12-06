package com.mcq_tracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Port of `src/focus.js`: the study-time log, its streak and totals, and the
 * timestamp-derived focus clock. The plugin keeps both in settings/local
 * storage; here sessions live in Room and the active session is one row.
 */
object StudyLog {
    const val DEFAULT_GOAL_MINUTES = 60
    const val MAX_SESSIONS = 5000
    const val MAX_MINUTES = 1440
    const val MIN_GOAL_MINUTES = 5
    const val MAX_GOAL_MINUTES = 480

    data class Session(
        val id: String,
        val date: String,
        val minutes: Int,
        val seconds: Int = 0,
        val course: String = "",
        val note: String = "",
        val source: String = "manual",
        val startedAt: Long = 0,
        val endedAt: Long = 0
    )

    data class Summary(
        val todayMinutes: Int,
        val weekMinutes: Int,
        val goalMinutes: Int,
        val goalPct: Int,
        val streak: Int,
        val byCourse: Map<String, Int>,
        val sessionsToday: Int
    )

    fun clampGoal(value: Int): Int = value.coerceIn(MIN_GOAL_MINUTES, MAX_GOAL_MINUTES)

    fun clampMinutes(value: Int): Int = value.coerceIn(1, MAX_MINUTES)

    fun validDate(value: String): Boolean {
        val text = value.trim()
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(text)) return false
        return runCatching { LocalDate.parse(text) }.isSuccess
    }

    fun dayKey(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    fun addDays(key: String, days: Int): String =
        LocalDate.parse(key).plusDays(days.toLong()).toString()

    /** Drops undated rows, clamps minutes and keeps the last 5000 like the plugin. */
    fun normalize(sessions: List<Session>): List<Session> =
        sessions.filter { validDate(it.date) }
            .map {
                it.copy(
                    minutes = it.minutes.coerceIn(1, MAX_MINUTES),
                    course = it.course.trim(),
                    note = it.note.trim(),
                    source = if (it.source == "focus") "focus" else "manual"
                )
            }
            .takeLast(MAX_SESSIONS)

    fun manual(
        date: String,
        minutes: Int,
        course: String = "",
        note: String = "",
        now: Long = System.currentTimeMillis()
    ): Session = Session(
        id = "study-" + java.lang.Long.toString(now, 36),
        date = if (validDate(date)) date.trim() else dayKey(now),
        minutes = clampMinutes(minutes),
        course = course.trim(),
        note = note.trim(),
        source = "manual"
    )

    /** Streak anchored at today, or yesterday when today has no session yet. */
    fun streak(sessions: List<Session>, today: String): Int {
        if (!validDate(today)) return 0
        val dates = normalize(sessions).map { it.date }.toSet()
        var cursor = when {
            dates.contains(today) -> today
            dates.contains(addDays(today, -1)) -> addDays(today, -1)
            else -> return 0
        }
        var streak = 0
        while (dates.contains(cursor)) {
            streak++
            cursor = addDays(cursor, -1)
        }
        return streak
    }

    fun summary(sessions: List<Session>, today: String, goalMinutes: Int): Summary {
        val normalized = normalize(sessions)
        val day = if (validDate(today)) today.trim() else LocalDate.now().toString()
        val weekStart = addDays(day, -6)
        val todaySessions = normalized.filter { it.date == day }
        val todayMinutes = todaySessions.sumOf { it.minutes }
        val weekMinutes = normalized
            .filter { it.date >= weekStart && it.date <= day }
            .sumOf { it.minutes }
        val byCourse = LinkedHashMap<String, Int>()
        for (session in normalized) {
            val key = session.course.ifBlank { "No course" }
            byCourse[key] = (byCourse[key] ?: 0) + session.minutes
        }
        val goal = clampGoal(goalMinutes)
        val pct = if (goal > 0) ((todayMinutes.toDouble() / goal) * 100).roundToInt().coerceAtMost(100) else 0
        return Summary(
            todayMinutes = todayMinutes,
            weekMinutes = weekMinutes,
            goalMinutes = goal,
            goalPct = pct,
            streak = streak(normalized, day),
            byCourse = byCourse,
            sessionsToday = todaySessions.size
        )
    }
}

/** The in-flight focus session; elapsed time is always derived from the clock. */
object FocusTimer {
    const val MAX_FOCUS_MS = 4 * 3600 * 1000L
    const val DEFAULT_MINUTES = 25

    data class State(
        val sessionId: String,
        val course: String = "",
        val task: String = "",
        val targetMinutes: Int = DEFAULT_MINUTES,
        val startedAt: Long,
        val runningSince: Long? = startedAt,
        val accumulatedMs: Long = 0
    )

    fun start(
        minutes: Int,
        course: String = "",
        task: String = "",
        now: Long = System.currentTimeMillis()
    ): State = State(
        sessionId = "focus-" + java.lang.Long.toString(now, 36),
        course = course.trim(),
        task = task.trim(),
        targetMinutes = if (minutes == 0) DEFAULT_MINUTES else minutes.coerceIn(1, 480),
        startedAt = now,
        runningSince = now,
        accumulatedMs = 0
    )

    fun elapsedMs(state: State, now: Long): Long {
        val running = state.runningSince?.let { max(0L, now - it) } ?: 0L
        return (max(0L, state.accumulatedMs) + running).coerceIn(0L, MAX_FOCUS_MS)
    }

    fun pause(state: State, now: Long): State {
        if (state.runningSince == null) return state
        return state.copy(accumulatedMs = elapsedMs(state, now), runningSince = null)
    }

    fun resume(state: State, now: Long): State {
        if (state.runningSince != null) return state
        return state.copy(runningSince = now)
    }

    fun remainingMs(state: State, now: Long): Long {
        val target = state.targetMinutes.coerceAtLeast(1) * 60_000L
        return max(0L, target - elapsedMs(state, now))
    }

    fun formatClock(milliseconds: Long): String {
        val seconds = max(0L, milliseconds).toDouble().div(1000).roundToLong()
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        fun pad(value: Long) = value.toString().padStart(2, '0')
        return if (h > 0) "$h:${pad(m)}:${pad(s)}" else "$m:${pad(s)}"
    }

    /** Null when the session was under a second and must not be logged. */
    fun finish(state: State, now: Long = System.currentTimeMillis()): StudyLog.Session? {
        val elapsed = elapsedMs(state, now)
        if (elapsed < 1000L) return null
        return StudyLog.Session(
            id = state.sessionId.ifBlank { "study-" + java.lang.Long.toString(now, 36) },
            date = StudyLog.dayKey(now),
            minutes = max(1, (elapsed / 60_000.0).roundToInt()),
            seconds = (elapsed / 1000.0).roundToInt(),
            course = state.course.trim(),
            note = state.task.trim(),
            source = "focus",
            startedAt = state.startedAt,
            endedAt = now
        )
    }
}
