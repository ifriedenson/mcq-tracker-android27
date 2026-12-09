package com.mcq_tracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The class calendar `study-plan.js` builds its plan from: a term with class
 * days and holidays. Android has no vault and no school feed, so the term is
 * the user's own: the days, the holiday list and the course label they typed.
 */
object ClassCalendar {
    const val MAX_SESSIONS = 120
    const val MAX_HOLIDAYS = 400

    data class Settings(
        val enabled: Boolean = false,
        val course: String = "",
        val termStart: String = "",
        val termEnd: String = "",
        /** ISO day names, for example `MONDAY`, `WEDNESDAY`. */
        val days: List<String> = emptyList(),
        val minutes: Int = 60,
        val holidays: List<String> = emptyList()
    )

    data class Session(
        val date: String,
        val day: String,
        val minutes: Int,
        val course: String
    )

    data class Overview(
        val course: String,
        val termStart: String,
        val termEnd: String,
        val total: Int,
        val remaining: Int,
        val next: Session?,
        val weeksLeft: Int,
        val holidayCount: Int
    )

    /** The session days, expanded from the term, holidays skipped, capped. */
    fun sessions(settings: Settings, today: String = ""): List<Session> {
        val start = parse(settings.termStart) ?: return emptyList()
        val end = parse(settings.termEnd) ?: return emptyList()
        if (end.isBefore(start)) return emptyList()
        val days = settings.days.mapNotNull { parseDay(it) }.toSet()
        if (days.isEmpty()) return emptyList()
        val holidays = settings.holidays.mapNotNull { parse(it) }.toSet()
        val minutes = settings.minutes.coerceIn(5, 600)
        val course = settings.course.trim()
        val out = ArrayList<Session>()
        var date = start
        while (!date.isAfter(end) && out.size < MAX_SESSIONS) {
            if (date.dayOfWeek in days && date !in holidays) {
                out += Session(
                    date = date.toString(),
                    day = date.dayOfWeek.name,
                    minutes = minutes,
                    course = course
                )
            }
            date = date.plusDays(1)
        }
        return out
    }

    /** The first session on or after [today]; nothing when the term is over. */
    fun next(settings: Settings, today: String): Session? {
        val day = today.take(10)
        return sessions(settings).firstOrNull { it.date >= day }
    }

    fun overview(settings: Settings, today: String): Overview {
        val day = today.take(10)
        val all = sessions(settings)
        val remaining = all.filter { it.date >= day }
        val weeks = if (settings.termEnd.isBlank() || day.isBlank()) 0 else {
            daysBetween(day, settings.termEnd.take(10))?.let { (it / 7).coerceAtLeast(0) } ?: 0
        }
        return Overview(
            course = settings.course.trim(),
            termStart = settings.termStart.take(10),
            termEnd = settings.termEnd.take(10),
            total = all.size,
            remaining = remaining.size,
            next = remaining.firstOrNull(),
            weeksLeft = weeks,
            holidayCount = settings.holidays.count { it.isNotBlank() }
        )
    }

    fun parseDays(text: String): List<String> =
        text.split(',', ' ', ';')
            .mapNotNull { parseDay(it)?.name }
            .distinct()

    fun encodeDays(days: List<String>): String = days.joinToString(",")

    fun parseHolidays(text: String): List<String> =
        text.lines()
            .mapNotNull { parse(it)?.toString() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_HOLIDAYS)

    fun encodeHolidays(holidays: List<String>): String = holidays.joinToString("\n")

    /** Accepts the full name or its first three letters, in any case. */
    fun parseDay(value: String): DayOfWeek? {
        val key = value.trim().uppercase().take(3)
        if (key.length < 2) return null
        return DayOfWeek.entries.firstOrNull { it.name.take(3) == key }
    }

    fun parse(value: String): LocalDate? = runCatching {
        if (value.trim().length < 10) null else LocalDate.parse(value.trim().take(10))
    }.getOrNull()

    fun daysBetween(from: String, to: String): Int? = runCatching {
        ChronoUnit.DAYS.between(LocalDate.parse(from.take(10)), LocalDate.parse(to.take(10))).toInt()
    }.getOrNull()
}
