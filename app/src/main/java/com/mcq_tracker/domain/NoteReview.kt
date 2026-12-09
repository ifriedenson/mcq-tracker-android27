package com.mcq_tracker.domain

import com.mcq_tracker.data.NoteReviewEntity
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Port of `src/review-sidebar-model.js` and the queue half of
 * `src/note-review.js`: which whole notes are due, how they are ordered and
 * grouped, the upcoming window, the estimate-based target, and the row actions
 * (grade, postpone one day, hide from review).
 */
object NoteReview {
    val SORTS = listOf("due", "title", "time", "priority")
    val FILTERS = listOf("all", "due", "upcoming", "overdue")
    val GRADES = listOf("again", "hard", "good", "easy")
    private val PRIORITY_RANK = mapOf("high" to 0, "normal" to 1, "low" to 2)
    private const val DEFAULT_KNOWN_DAYS = 14

    data class Settings(
        val enabled: Boolean = true,
        val sort: String = "due",
        val filter: String = "all",
        val upcomingDays: Int = 14,
        val showEstimates: Boolean = true,
        val overrideHours: Int = 0,
        val overrideMinutes: Int = 0,
        val overrideMode: String = "add",
        val noteMinutes: Double = 2.0
    ) {
        val overrideTotal: Int get() = overrideHours * 60 + overrideMinutes
    }

    fun settings(
        enabled: Boolean = true,
        sort: String? = null,
        filter: String? = null,
        upcomingDays: Int? = null,
        showEstimates: Boolean? = null,
        overrideHours: Int? = null,
        overrideMinutes: Int? = null,
        overrideMode: String? = null,
        noteMinutes: Double? = null
    ): Settings = Settings(
        enabled = enabled,
        sort = sort?.takeIf { it in SORTS } ?: "due",
        filter = filter?.takeIf { it in FILTERS } ?: "all",
        upcomingDays = (upcomingDays ?: 14).coerceIn(1, 90),
        showEstimates = showEstimates ?: true,
        overrideHours = (overrideHours ?: 0).coerceIn(0, 24),
        overrideMinutes = (overrideMinutes ?: 0).coerceIn(0, 59),
        overrideMode = if (overrideMode == "replace") "replace" else "add",
        noteMinutes = (noteMinutes ?: 2.0).coerceIn(0.0, 60.0)
    )

    data class Row(
        val path: String,
        val title: String,
        val set: String,
        val deck: String,
        val kind: String,
        val due: String,
        val status: String,
        val isNew: Boolean,
        val priority: String,
        val minutes: Double,
        val days: Long
    )

    data class Group(
        val label: String,
        val date: String,
        val rows: List<Row>,
        val minutes: Double,
        val kind: String = ""
    )

    data class Counts(val due: Int, val overdue: Int, val upcoming: Int, val total: Int)

    data class Board(
        val today: String,
        val rows: List<Row>,
        val groups: List<Group>,
        val counts: Counts,
        val minutes: Double,
        val targetMinutes: Double
    )

    /** `statusOf` for a note: suspended/excluded stay, Known and Bury expire. */
    fun effectiveStatus(note: NoteReviewEntity, today: String): String = when (note.studyStatus) {
        "excluded", "suspended" -> note.studyStatus
        "buried" -> if (!note.buriedUntil.isNullOrBlank() && note.buriedUntil > today) "buried" else "active"
        "known" -> if (!note.knownUntil.isNullOrBlank() && note.knownUntil > today) "known" else "active"
        else -> "active"
    }

    fun isStudyable(note: NoteReviewEntity, today: String): Boolean =
        effectiveStatus(note, today) == "active" && !note.excluded

    fun rowFromNote(note: NoteReviewEntity, today: String): Row {
        val due = note.due?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: today
        val isNew = note.attempts == 0
        val overdue = !isNew && due < today
        val status = when {
            overdue -> "overdue"
            due <= today -> "due"
            else -> "upcoming"
        }
        val days = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(due), LocalDate.parse(today)) }
            .getOrDefault(0L)
        return Row(
            path = note.path,
            title = note.title.ifBlank { note.path.substringAfterLast('/').removeSuffix(".md") },
            set = note.set.ifBlank { "Marked notes" },
            deck = "",
            kind = "note",
            due = due,
            status = status,
            isNew = isNew,
            priority = note.priority.takeIf { it in PRIORITY_RANK } ?: "normal",
            minutes = note.minutes.coerceAtLeast(0.0),
            days = days
        )
    }

    fun build(notes: List<NoteReviewEntity>, settings: Settings, today: String): Board {
        val limit = runCatching { LocalDate.parse(today).plusDays(settings.upcomingDays.toLong()).toString() }
            .getOrDefault(today)
        var rows = notes
            .filter { isStudyable(it, today) }
            .map { rowFromNote(it, today) }
        rows = when (settings.filter) {
            "due" -> rows.filter { it.status == "due" }
            "overdue" -> rows.filter { it.status == "overdue" }
            "upcoming" -> rows.filter { it.status == "upcoming" && it.due <= limit }
            else -> rows.filter { it.status != "upcoming" || it.due <= limit }
        }
        rows = rows.sortedWith(comparator(settings.sort))

        val groups = ArrayList<Group>()
        val index = HashMap<String, Int>()
        for (row in rows) {
            val label = when (row.status) {
                "overdue" -> "Overdue"
                "due" -> "Today"
                else -> row.due
            }
            val kind = if (row.status == "overdue" || row.status == "due") row.status else ""
            val at = index.getOrPut(label) {
                groups.add(Group(label, row.due, emptyList(), 0.0, kind))
                groups.size - 1
            }
            val group = groups[at]
            groups[at] = group.copy(rows = group.rows + row, minutes = group.minutes + row.minutes)
        }
        val totalMinutes = round1(rows.sumOf { it.minutes })
        return Board(
            today = today,
            rows = rows,
            groups = groups,
            counts = Counts(
                due = rows.count { it.status == "due" },
                overdue = rows.count { it.status == "overdue" },
                upcoming = rows.count { it.status == "upcoming" },
                total = rows.size
            ),
            minutes = totalMinutes,
            targetMinutes = timeTarget(totalMinutes, settings)
        )
    }

    private fun comparator(sort: String): Comparator<Row> = Comparator { a, b ->
        when (sort) {
            "title" -> a.title.lowercase().compareTo(b.title.lowercase())
            "time" -> {
                val byTime = b.minutes.compareTo(a.minutes)
                if (byTime != 0) byTime else a.title.lowercase().compareTo(b.title.lowercase())
            }
            "priority" -> {
                val rank = (PRIORITY_RANK[a.priority] ?: 1) - (PRIORITY_RANK[b.priority] ?: 1)
                if (rank != 0) rank else a.due.compareTo(b.due)
            }
            else -> {
                val due = a.due.compareTo(b.due)
                if (due != 0) due else {
                    val rank = (PRIORITY_RANK[a.priority] ?: 1) - (PRIORITY_RANK[b.priority] ?: 1)
                    if (rank != 0) rank else a.title.lowercase().compareTo(b.title.lowercase())
                }
            }
        }
    }

    fun timeTarget(baseMinutes: Double, settings: Settings): Double {
        val base = baseMinutes.coerceAtLeast(0.0)
        return round1(if (settings.overrideMode == "replace") settings.overrideTotal.toDouble() else base + settings.overrideTotal)
    }

    fun workloadLabel(minutes: Double): String {
        val value = minutes.coerceAtLeast(0.0)
        if (value == 0.0) return "no work"
        if (value < 60) return "${Math.round(value)} min"
        val hours = (value / 60).toInt()
        val rest = Math.round(value - hours * 60)
        return if (rest > 0) "$hours h $rest min" else "$hours h"
    }

    /** The same label as a code with its values, for translation on screen. */
    fun workloadData(minutes: Double): List<String> {
        val value = minutes.coerceAtLeast(0.0)
        if (value == 0.0) return listOf("none")
        if (value < 60) return listOf("min", Math.round(value).toString())
        val hours = (value / 60).toInt()
        val rest = Math.round(value - hours * 60)
        return if (rest > 0) {
            listOf("hour_min", hours.toString(), rest.toString())
        } else {
            listOf("hour", hours.toString())
        }
    }

    fun adjacentPath(rows: List<Row>, currentPath: String, direction: String): String {
        val list = rows.filter { it.path.isNotBlank() }
        if (list.isEmpty()) return ""
        val index = list.indexOfFirst { it.path == currentPath }
        if (index < 0) return if (direction == "previous") list.last().path else list.first().path
        val delta = if (direction == "previous") -1 else 1
        return list[(index + delta + list.size) % list.size].path
    }

    /** `noteReviewAttempt` + `applyAttempt`: grade maps to a confidence and a correct flag. */
    fun grade(
        note: NoteReviewEntity,
        grade: String,
        seconds: Int,
        today: String,
        intervals: List<Int>
    ): NoteReviewEntity {
        val value = grade.lowercase().takeIf { it in GRADES } ?: "good"
        val confidence = when (value) {
            "again" -> 0
            "hard" -> 1
            "easy" -> 3
            else -> 2
        }
        val correct = value != "again"
        val outcome = Scheduler.days(note.streak, correct, confidence, intervals)
        val next = runCatching { LocalDate.parse(today).plusDays(outcome.nextInDays.toLong()).toString() }
            .getOrDefault(today)
        val stamp = "${today}T12:00:00"
        return note.copy(
            attempts = note.attempts + 1,
            correctCount = note.correctCount + if (correct) 1 else 0,
            streak = outcome.streak,
            due = next,
            intervalDays = outcome.nextInDays,
            timeSpentTotal = note.timeSpentTotal + seconds.coerceAtLeast(0),
            lastConfidence = confidence,
            historyJson = History.append(note.historyJson, History.buildRow(stamp, correct, seconds, value, confidence)),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun postpone(note: NoteReviewEntity, today: String): NoteReviewEntity {
        val next = runCatching { LocalDate.parse(today).plusDays(1).toString() }.getOrDefault(today)
        return note.copy(due = next, streak = 0, updatedAt = System.currentTimeMillis())
    }

    fun remove(note: NoteReviewEntity): NoteReviewEntity =
        note.copy(excluded = true, updatedAt = System.currentTimeMillis())

    private fun round1(value: Double): Double = Math.round(value * 10.0) / 10.0

    /** `estimateMinutes`: the note's own average when it has attempts, else the default. */
    fun estimateMinutes(attempts: Int, timeSpentTotal: Int, fallback: Double = 2.0): Double {
        if (attempts > 0 && timeSpentTotal > 0) {
            return (timeSpentTotal.toDouble() / attempts / 60.0).coerceIn(0.25, 30.0)
        }
        return fallback
    }
}
