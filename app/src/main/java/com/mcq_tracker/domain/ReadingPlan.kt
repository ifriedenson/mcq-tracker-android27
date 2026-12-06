package com.mcq_tracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Port of `src/reading.js`: the `reading-plan` block parser and the schedule
 * rebuilt from pages already read. Android stores plans locally because there
 * is no vault; no note or question scheduler is touched.
 */
object ReadingPlan {
    const val MAX_PAGES = 1_000_000
    const val MAX_SPAN_DAYS = 3650
    const val MAX_PROGRESS_ENTRIES = 1000

    private val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val MONTH_LABELS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val DAY_PREFIXES = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")

    data class Parsed(
        val title: String,
        val author: String,
        val course: String,
        val exam: String,
        val due: String,
        val pages: Int,
        val start: String,
        val target: String,
        val days: List<Int>,
        val off: List<String>,
        val read: Int,
        val id: String,
        val legacyId: String,
        val valid: Boolean,
        val issues: List<String>
    )

    data class Row(
        val id: String,
        val title: String,
        val author: String,
        val course: String,
        val pages: Int,
        val read: Int,
        val percent: Int,
        val todayChunk: Int,
        val behindPages: Int,
        val pagesRemaining: Int,
        val dueDate: String,
        val start: String,
        val target: String,
        val daysLeft: Int,
        val status: String,
        val issue: String,
        val parsed: Parsed
    )

    data class PlanResult(
        val ok: Boolean,
        val row: Row?,
        val issue: String,
        val parsed: Parsed?
    )

    fun parse(source: String): Parsed {
        val fields = LinkedHashMap<String, String>()
        val issues = ArrayList<String>()
        for (raw in source.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
            val match = Regex("^([A-Za-z][\\w-]*)\\s*:\\s*(.*)$").find(line)
            if (match == null) {
                issues += "Could not read \"$line\". Use key: value."
                continue
            }
            fields[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
        }

        val title = (fields["title"] ?: fields["book"]).orEmpty().trim()
        if (title.isEmpty()) issues += "Add a title: line with the book name."

        val pagesRaw = readPages(fields["pages"], 0)
        if (pagesRaw == null || pagesRaw <= 0 || pagesRaw > MAX_PAGES) {
            issues += "Add pages: with a whole number greater than zero."
        }
        val pages = pagesRaw ?: 0

        val start = fields["start"].orEmpty().trim()
        val target = fields["target"].orEmpty().trim()
        val startDate = parseDay(start)
        val targetDate = parseDay(target)
        if (startDate == null) issues += "Add start: as a date in YYYY-MM-DD form."
        if (targetDate == null) issues += "Add target: as a date in YYYY-MM-DD form."
        val due = fields["due"].orEmpty().trim()
        if (due.isNotEmpty() && parseDay(due) == null) issues += "Add due: as a date in YYYY-MM-DD form."
        if (startDate != null && targetDate != null) {
            if (startDate > targetDate) {
                issues += "The start date must be on or before the target date."
            } else if (ChronoUnit.DAYS.between(startDate, targetDate) > MAX_SPAN_DAYS) {
                issues += "This schedule is longer than ten years. Choose a nearer target date."
            }
        }

        val daysParsed = parseReadingDays(fields["days"].orEmpty())
        issues += daysParsed.second

        val off = ArrayList<String>()
        for (part in splitList(fields["off"].orEmpty())) {
            if (parseDay(part) == null) issues += "Off day \"$part\" is not a date in YYYY-MM-DD form."
            else if (part !in off) off += part
        }

        val readRaw = readPages(fields["read"], 0)
        val validPages = pagesRaw != null && pagesRaw > 0
        if (readRaw == null || readRaw < 0 || (validPages && readRaw > pages)) {
            issues += "Add read: as a whole number from 0 to the page count."
        }
        val read = (readRaw ?: 0).coerceAtLeast(0).let { if (validPages) minOf(pages, it) else it }

        val legacyId = "reading-${hashString("$title|$start|$target")}"
        val cleanId = fields["id"].orEmpty().trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "-")
            .take(80)
        val id = cleanId.ifEmpty { "reading-${hashString(title.trim().lowercase())}" }

        return Parsed(
            title = title,
            author = fields["author"].orEmpty().trim(),
            course = fields["course"].orEmpty().trim().take(200),
            exam = fields["exam"].orEmpty().trim().take(240),
            due = due.ifEmpty { target },
            pages = if (validPages) pages else 0,
            start = start,
            target = target,
            days = daysParsed.first,
            off = off,
            read = read,
            id = id,
            legacyId = legacyId,
            valid = issues.isEmpty(),
            issues = issues
        )
    }

    /** Parse `everyday`, `weekdays`, `weekends`, `mon-fri` or a list of day names. */
    fun parseReadingDays(value: String): Pair<List<Int>, List<String>> {
        val text = value.trim().lowercase()
        if (text.isEmpty() || Regex("^(every|daily|all|everyday|any)$").matches(text)) {
            return (0..6).toList() to emptyList()
        }
        if (Regex("^weekdays?$").matches(text) || Regex("^mon\\s*-\\s*fri$").matches(text)) {
            return listOf(0, 1, 2, 3, 4) to emptyList()
        }
        if (Regex("^weekends?$").matches(text)) return listOf(5, 6) to emptyList()

        val days = ArrayList<Int>()
        val issues = ArrayList<String>()
        for (group in text.split(Regex("[,;|]+")).map { it.trim() }.filter { it.isNotEmpty() }) {
            val range = Regex("^([a-z.]+)\\s*(?:-|–|—|to|\\.\\.)\\s*([a-z.]+)$").find(group)
            if (range != null) {
                val from = dayIndex(range.groupValues[1])
                val to = dayIndex(range.groupValues[2])
                if (from < 0 || to < 0 || from > to) {
                    issues += "Read day range \"$group\" is not valid. Use mon-fri."
                    continue
                }
                for (at in from..to) days += at
                continue
            }
            for (token in group.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
                val at = dayIndex(token)
                if (at < 0) issues += "Read day \"$token\" is not a weekday." else days += at
            }
        }
        val unique = days.distinct().sorted()
        if (unique.isEmpty()) issues += "Add at least one reading day, for example days: mon-fri."
        return unique to issues
    }

    fun plan(parsed: Parsed, today: String, readOverride: Int? = null): PlanResult {
        if (!parsed.valid) {
            return PlanResult(false, null, parsed.issues.joinToString(" ").ifEmpty { "The reading plan is not valid." }, parsed)
        }
        val todayDate = parseDay(today)
        if (todayDate == null) return PlanResult(false, null, "Today's date is not valid. Use YYYY-MM-DD.", parsed)

        val read = max(0, minOf(parsed.pages, readOverride ?: parsed.read))
        val pct = if (parsed.pages > 0) (read.toDouble() / parsed.pages * 100).roundToInt() else 0
        val allDays = readingDaysBetween(parsed.start, parsed.target, parsed.days, parsed.off)
        if (allDays.isEmpty()) {
            return PlanResult(
                false,
                null,
                "No reading days fall between start and target. Add a reading day or change the dates.",
                parsed
            )
        }

        val plannedPages = distributePages(parsed.pages, allDays.size)
        val planned = allDays.mapIndexed { index, date -> date to plannedPages[index] }
        val throughYesterday = planned.filter { it.first < today }.sumOf { it.second }
        val remainingDays = allDays.filter { it >= today }
        val complete = read >= parsed.pages
        val remainingPages = max(0, parsed.pages - read)
        val schedulePages = if (complete) emptyList() else distributePages(remainingPages, remainingDays.size)
        val schedule = if (complete) emptyList() else remainingDays.mapIndexed { index, date -> date to schedulePages[index] }
        val behindBy = max(0, throughYesterday - read)
        val aheadBy = max(0, read - throughYesterday)

        val status = when {
            complete -> "complete"
            today < parsed.start -> "not-started"
            today > parsed.target || remainingDays.isEmpty() -> "off-pace"
            behindBy > 0 -> "behind"
            aheadBy > 0 -> "ahead"
            else -> "on-track"
        }
        val todayChunk = schedule.firstOrNull { it.first == today }?.second ?: 0
        return PlanResult(
            true,
            Row(
                id = parsed.id,
                title = parsed.title,
                author = parsed.author,
                course = parsed.course,
                pages = parsed.pages,
                read = read,
                percent = pct,
                todayChunk = todayChunk,
                behindPages = behindBy,
                pagesRemaining = remainingPages,
                dueDate = parsed.due.ifEmpty { parsed.target },
                start = parsed.start,
                target = parsed.target,
                daysLeft = remainingDays.size,
                status = status,
                issue = "",
                parsed = parsed
            ),
            "",
            parsed
        )
    }

    fun readingDaysBetween(start: String, end: String, days: List<Int>, off: List<String>): List<String> {
        val from = parseDay(start) ?: return emptyList()
        val to = parseDay(end) ?: return emptyList()
        if (from > to) return emptyList()
        val wanted = days.toSet()
        val skipped = off.toSet()
        val out = ArrayList<String>()
        var cursor = from
        var guard = 0
        while (!cursor.isAfter(to) && guard <= MAX_SPAN_DAYS) {
            val day = weekdayIndex(cursor)
            if (day in wanted && cursor.toString() !in skipped) out += cursor.toString()
            cursor = cursor.plusDays(1)
            guard++
        }
        return out
    }

    fun distributePages(total: Int, count: Int): List<Int> {
        if (count <= 0) return emptyList()
        val pages = max(0, total)
        val base = pages / count
        val extra = pages % count
        return (0 until count).map { base + if (it < extra) 1 else 0 }
    }

    fun parseDay(value: String): LocalDate? = runCatching {
        val text = value.trim()
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(text)) null else LocalDate.parse(text)
    }.getOrNull()

    fun formatDay(key: String): String {
        val date = parseDay(key) ?: return key
        return "${WEEKDAY_LABELS[weekdayIndex(date)]}, ${MONTH_LABELS[date.monthValue - 1]} ${date.dayOfMonth}"
    }

    fun statusLabel(status: String): String = when (status) {
        "complete" -> "Complete"
        "not-started" -> "Not started"
        "off-pace" -> "Off pace"
        "behind" -> "Behind"
        "ahead" -> "Ahead"
        else -> "On track"
    }

    /** Picks the saved progress under the current id, then the legacy key. */
    fun progress(parsed: Parsed, saved: Map<String, Int>): Int =
        saved[parsed.id] ?: saved[parsed.legacyId] ?: parsed.read

    private fun readPages(value: String?, fallback: Int): Int? {
        val text = value.orEmpty().trim()
        if (text.isEmpty()) return fallback
        return text.toIntOrNull()
    }

    private fun splitList(value: String): List<String> =
        value.split(Regex("[,;|]+")).map { it.trim() }.filter { it.isNotEmpty() }

    private fun dayIndex(token: String): Int {
        val clean = token.trim().lowercase().removeSuffix(".").take(3)
        return DAY_PREFIXES.indexOf(clean)
    }

    private fun weekdayIndex(date: LocalDate): Int = date.dayOfWeek.value - DayOfWeek.MONDAY.value

    private fun hashString(text: String): String {
        var h = -2128831035 // 2166136261 as a signed 32-bit Int
        for (ch in text) {
            h = h xor ch.code
            h *= 16777619
        }
        return h.toUInt().toString(36)
    }
}
