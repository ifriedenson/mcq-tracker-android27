package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate

/**
 * Port of `src/study-status.js`. These are note-level study controls, not
 * scheduler state:
 *
 *  - `known` hides the item until `known_until`, then it returns as due.
 *  - `buried` hides it until tomorrow.
 *  - `suspended` hides it until the learner restores it.
 *  - `excluded` removes it from every practice queue until restored.
 *
 * The plugin writes these as frontmatter properties; the app keeps the same
 * properties as columns (there is no note write-back yet).
 */
object StudyStatus {
    const val DEFAULT_KNOWN_DAYS = 14
    const val MAX_KNOWN_DAYS = 3650

    val STATUSES = listOf("active", "known", "excluded", "suspended", "buried")

    /** Manager grouping and row order, as `studyStatusItems` sorts them. */
    val HIDDEN_ORDER = listOf("excluded", "suspended", "buried", "known")

    fun normalizeStatus(value: String): String {
        val status = value.trim().lowercase()
        return if (status in STATUSES) status else "active"
    }

    /** `normalizeDays`: a missing or non-positive value uses the fallback, then 1..3650. */
    fun normalizeDays(value: Int?, fallback: Int = DEFAULT_KNOWN_DAYS): Int {
        if (value == null || value <= 0) return normalizeDays(fallback, DEFAULT_KNOWN_DAYS)
        return value.coerceIn(1, MAX_KNOWN_DAYS)
    }

    /** A valid `YYYY-MM-DD`, or empty when the value is not a day key. */
    fun dateKey(value: String?): String {
        val day = value.orEmpty().trim().take(10)
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(day)) day else ""
    }

    /** The effective status today: an expired Known or Bury entry is active again. */
    fun effective(question: QuestionEntity, today: String): String {
        val raw = normalizeStatus(question.studyStatus)
        val day = dateKey(today).ifEmpty { LocalDate.now().toString() }
        return when (raw) {
            "excluded" -> "excluded"
            "suspended" -> "suspended"
            "buried" -> {
                val until = dateKey(question.buriedUntil)
                if (until.isNotEmpty() && until > day) "buried" else "active"
            }
            "known" -> {
                val until = dateKey(question.knownUntil)
                if (until.isNotEmpty() && until > day) "known" else "active"
            }
            else -> "active"
        }
    }

    fun isStudyable(question: QuestionEntity, today: String): Boolean =
        effective(question, today) == "active"

    /**
     * Port of `setStudyStatus`: sets the new status, its date and its own
     * property, and clears every other status property. A missing Known day
     * count or Bury date falls back to the plugin's defaults.
     */
    fun set(
        question: QuestionEntity,
        status: String,
        today: LocalDate,
        days: Int = DEFAULT_KNOWN_DAYS,
        reason: String = "manual",
        until: String? = null
    ): QuestionEntity {
        val day = today.toString()
        val cleared = question.copy(
            knownDays = 0,
            knownUntil = null,
            excludedOn = null,
            excludedReason = "",
            suspendedOn = null,
            buriedUntil = null
        )
        return when (normalizeStatus(status)) {
            "known" -> {
                val snooze = normalizeDays(days)
                cleared.copy(
                    studyStatus = "known",
                    knownDays = snooze,
                    knownUntil = today.plusDays(snooze.toLong()).toString()
                )
            }
            "excluded" -> cleared.copy(
                studyStatus = "excluded",
                excludedOn = day,
                excludedReason = reason.trim().take(200).ifEmpty { "manual" }
            )
            "suspended" -> cleared.copy(studyStatus = "suspended", suspendedOn = day)
            "buried" -> cleared.copy(
                studyStatus = "buried",
                buriedUntil = dateKey(until).ifEmpty { today.plusDays(1).toString() }
            )
            else -> cleared.copy(studyStatus = "active")
        }
    }

    /** `studyStatusSummary`: what the manager and notices say about an item. */
    fun summary(question: QuestionEntity, today: String): String = when (effective(question, today)) {
        "excluded" -> dateKey(question.excludedOn).let { if (it.isEmpty()) "Excluded" else "Excluded on $it" }
        "suspended" -> dateKey(question.suspendedOn).let { if (it.isEmpty()) "Suspended" else "Suspended on $it" }
        "buried" -> dateKey(question.buriedUntil).let { if (it.isEmpty()) "Buried" else "Buried until $it" }
        "known" -> dateKey(question.knownUntil).let { if (it.isEmpty()) "Known" else "Known until $it" }
        else -> ""
    }

    fun label(status: String): String = when (normalizeStatus(status)) {
        "excluded" -> "Excluded"
        "suspended" -> "Suspended"
        "buried" -> "Buried"
        "known" -> "Known"
        else -> "Active"
    }

    /** The plugin's notice after a change (`plugin.js:13384-13390`). */
    fun notice(question: QuestionEntity, today: String): String = when (effective(question, today)) {
        "known" -> "Known for ${question.knownDays} days (until ${question.knownUntil})."
        "excluded" -> "Excluded from practice. Restore it from Hidden items."
        "suspended" -> "Suspended. Restore it from Hidden items."
        "buried" -> "Buried for today. It returns tomorrow (${question.buriedUntil})."
        else -> "Restored to practice."
    }
}
