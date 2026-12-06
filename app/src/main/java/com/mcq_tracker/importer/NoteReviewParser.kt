package com.mcq_tracker.importer

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.domain.NoteReview
import com.mcq_tracker.parser.YamlFrontmatter

/**
 * Reads whole notes for the review sidebar: `src/note-review.js` counts a note
 * when it is Markdown, has no question or card identity, and is marked
 * `note_review: true`. Question and card notes are owned by their own queues.
 */
object NoteReviewParser {
    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val QUESTION_KEYS = listOf("question_id", "card_id", "card_type")

    fun parse(path: String, text: String): NoteReviewEntity? {
        if (!path.lowercase().endsWith(".md")) return null
        val fm = runCatching { YamlFrontmatter.parse(text) }.getOrDefault(emptyMap())
        if (QUESTION_KEYS.any { str(fm[it]).isNotBlank() }) return null
        if (str(fm["type"]).lowercase() in setOf("flashcard", "vocab", "vocabulary")) return null
        if (!isTrue(fm["note_review"])) return null

        val attempts = number(fm["attempts"])
        val seconds = number(fm["time_spent_total"])
        val fileName = path.substringAfterLast('/').removeSuffix(".md")
        return NoteReviewEntity(
            path = path,
            title = str(fm["title"]).ifBlank { fileName },
            set = "Marked notes",
            priority = when (str(fm["note_review_priority"]).lowercase()) {
                "high", "low" -> str(fm["note_review_priority"]).lowercase()
                else -> "normal"
            },
            due = day(fm["next_review"]),
            attempts = attempts,
            correctCount = number(fm["correct"]).coerceAtMost(attempts),
            streak = number(fm["streak"]),
            intervalDays = number(fm["interval"]),
            timeSpentTotal = seconds,
            lastConfidence = number(fm["last_confidence"]),
            historyJson = str(fm["review_history"]),
            studyStatus = str(fm["study_status"]).lowercase().takeIf {
                it in setOf("active", "known", "excluded", "suspended", "buried")
            } ?: "active",
            knownUntil = day(fm["known_until"]),
            buriedUntil = day(fm["buried_until"]),
            excluded = isTrue(fm["note_review_excluded"]),
            minutes = NoteReview.estimateMinutes(attempts, seconds),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun str(value: Any?): String = when (value) {
        null -> ""
        is String -> value.trim()
        else -> value.toString().trim()
    }

    private fun number(value: Any?): Int =
        (str(value).toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0).toInt()

    private fun day(value: Any?): String? =
        str(value).take(10).takeIf { DAY.matches(it) }

    private fun isTrue(value: Any?): Boolean =
        value == true || str(value).lowercase() == "true"
}
