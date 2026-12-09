package com.mcq_tracker.domain

import com.mcq_tracker.data.NoteReviewEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * Port of `src/review-calendar.js`: the due-date forecast for whole-note review.
 * It only reads schedules and estimates time; it never writes. Cards are part of
 * the plugin's forecast, but the app has no card model, so there are no card
 * rows and the card count is always zero.
 */
object ReviewCalendar {
    val WEEK_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    data class Settings(
        val enabled: Boolean = true,
        val noteMinutes: Double = 2.0,
        val cardMinutes: Double = 1.0,
        val showCards: Boolean = true,
        val detectMainNote: Boolean = true,
        val weekStartsOn: String = "monday"
    )

    fun settings(
        enabled: Boolean = true,
        noteMinutes: Double? = null,
        cardMinutes: Double? = null,
        showCards: Boolean = true,
        detectMainNote: Boolean = true,
        weekStartsOn: String? = null
    ): Settings = Settings(
        enabled = enabled,
        noteMinutes = (noteMinutes ?: 2.0).coerceIn(0.25, 60.0),
        cardMinutes = (cardMinutes ?: 1.0).coerceIn(0.25, 60.0),
        showCards = showCards,
        detectMainNote = detectMainNote,
        weekStartsOn = if (weekStartsOn?.lowercase() == "sunday") "sunday" else "monday"
    )

    data class Entry(
        val kind: String,
        val path: String,
        val title: String,
        val set: String,
        val deck: String,
        val date: String,
        val due: String,
        val isNew: Boolean,
        val minutes: Double
    )

    data class Day(
        val date: String,
        val notes: List<Entry>,
        val cards: List<Entry>,
        val minutes: Double
    ) {
        val total: Int get() = notes.size + cards.size
    }

    data class Totals(val notes: Int, val cards: Int, val due: Int, val minutes: Double)

    data class Next7(val days: List<Day>, val total: Int, val minutes: Double)

    data class Forecast(
        val today: String,
        val days: List<Day>,
        val notes: List<Entry>,
        val cards: List<Entry>,
        val overdue: Int,
        val totals: Totals,
        val next7: Next7
    )

    data class Cell(
        val key: String,
        val day: Int,
        val inMonth: Boolean,
        val isToday: Boolean,
        val total: Int,
        val minutes: Double
    )

    fun validDay(value: String?): String? =
        value?.trim()?.take(10)?.takeIf { DAY.matches(it) }

    fun addDays(key: String, days: Int): String =
        runCatching { LocalDate.parse(key).plusDays(days.toLong()).toString() }.getOrDefault(key)

    fun startOfWeek(key: String, weekStartsOn: String): String {
        val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return key
        val offset = if (weekStartsOn == "sunday") date.dayOfWeek.value % 7 else (date.dayOfWeek.value + 6) % 7
        return date.minusDays(offset.toLong()).toString()
    }

    fun build(
        notes: List<NoteReviewEntity>,
        settings: Settings,
        today: String,
        days: Int = 45
    ): Forecast {
        val start = validDay(today) ?: LocalDate.now().toString()
        val span = days.coerceIn(1, 400)
        val noteRows = ArrayList<Entry>()
        for (note in notes) {
            if (!NoteReview.isStudyable(note, start)) continue
            val attempts = note.attempts
            val due = validDay(note.due) ?: start
            noteRows.add(
                Entry(
                    kind = "note",
                    path = note.path,
                    title = note.title.ifBlank { note.path.substringAfterLast('/').removeSuffix(".md") },
                    set = note.set.ifBlank { "Marked notes" },
                    deck = "",
                    date = if (attempts > 0) due else start,
                    due = due,
                    isNew = attempts == 0,
                    minutes = NoteReview.estimateMinutes(attempts, note.timeSpentTotal, settings.noteMinutes)
                )
            )
        }

        val buckets = LinkedHashMap<String, MutableList<Entry>>()
        val minutes = HashMap<String, Double>()
        for (index in 0 until span) {
            val key = addDays(start, index)
            buckets[key] = ArrayList()
            minutes[key] = 0.0
        }
        var overdue = 0
        for (row in noteRows) {
            var key = row.date
            if (key < start) {
                key = start
                overdue++
            }
            val bucket = buckets[key] ?: continue
            bucket.add(row)
            minutes[key] = (minutes[key] ?: 0.0) + row.minutes
        }
        val list = buckets.map { (key, rows) ->
            Day(date = key, notes = rows, cards = emptyList(), minutes = round1(minutes[key] ?: 0.0))
        }
        val next7Days = list.take(7)
        return Forecast(
            today = start,
            days = list,
            notes = noteRows,
            cards = emptyList(),
            overdue = overdue,
            totals = Totals(
                notes = noteRows.size,
                cards = 0,
                due = noteRows.size,
                minutes = round1(list.sumOf { it.minutes })
            ),
            next7 = Next7(
                days = next7Days,
                total = next7Days.sumOf { it.total },
                minutes = round1(next7Days.sumOf { it.minutes })
            )
        )
    }

    fun cells(forecast: Forecast, year: Int, month: Int, weekStartsOn: String, today: String): List<Cell> {
        val first = YearMonth.of(year, month)
        val offset = if (weekStartsOn == "sunday") first.atDay(1).dayOfWeek.value % 7 else (first.atDay(1).dayOfWeek.value + 6) % 7
        val startDate = first.atDay(1).minusDays(offset.toLong())
        val count = offset + first.lengthOfMonth()
        val padded = count + ((7 - count % 7) % 7)
        val byDate = forecast.days.associateBy { it.date }
        return (0 until padded).map { index ->
            val date = startDate.plusDays(index.toLong())
            val bucket = byDate[date.toString()]
            Cell(
                key = date.toString(),
                day = date.dayOfMonth,
                inMonth = YearMonth.from(date) == first,
                isToday = date.toString() == today,
                total = bucket?.total ?: 0,
                minutes = bucket?.minutes ?: 0.0
            )
        }
    }

    fun dayLabel(key: String, locale: Locale = Locale.ENGLISH): String {
        val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return key
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        val month = date.month.getDisplayName(TextStyle.FULL, locale)
        return "$weekday, $month ${date.dayOfMonth}"
    }

    fun monthLabel(year: Int, month: Int, locale: Locale = Locale.ENGLISH): String =
        YearMonth.of(year, month).month.getDisplayName(TextStyle.FULL, locale) + " $year"

    fun weekLabels(weekStartsOn: String, locale: Locale = Locale.ENGLISH): List<String> {
        val names = if (locale == Locale.ENGLISH) {
            WEEK_LABELS
        } else {
            val monday = LocalDate.of(2024, 1, 1)
            (0..6).map { monday.plusDays(it.toLong()).dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }
        }
        return if (weekStartsOn == "sunday") listOf(names.last()) + names.dropLast(1) else names
    }

    private fun round1(value: Double): Double = Math.round(value * 10.0) / 10.0
}
