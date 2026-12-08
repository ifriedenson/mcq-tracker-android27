package com.mcq_tracker.domain

import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Free-response questions, ported from `src/frq.js`.
 *
 * The plugin keeps a prompt in a note's frontmatter and its attempts in the
 * note body. Android keeps the same fields in Room rows because it has no
 * vault; the rubric, the score bands and the 1–14 day review rule are the
 * plugin's, and no AI is involved: self-grading is local.
 */
object Frq {
    const val NOTE_TYPE = "ap_frq"
    const val TITLE = "FRQ review"
    const val META = "Weak attempts and missed rubric lines return in 1–3 days; stronger attempts wait longer."
    const val OPEN_PRACTICE = "Open AP FRQ practice"
    const val NOT_SCORED = "not scored"
    const val NEW_PROMPT = "New AP free-response note"
    const val NEW_PROMPT_BODY =
        "Paste a prompt you are allowed to use and your own rubric. Presets are editable starting points " +
            "written for this plugin, not official College Board rubrics."
    const val RUBRIC_HELP = "One criterion per line: - [points] Name: what earns the point…"
    const val ANSWER_PLACEHOLDER = "Type your free-response answer…"
    const val NEED_ANSWER = "Write an answer before saving an attempt."
    const val NEED_RUBRIC = "Add a rubric with at least one point before saving an attempt."
    const val NO_ATTEMPTS = "No saved attempts for this prompt yet."

    val CATEGORIES = listOf("thesis", "evidence", "reasoning", "calculation", "units", "notation", "communication", "other")
    val RATINGS = listOf("again", "hard", "good", "easy")
    val RATING_LABELS = mapOf("again" to "Again", "hard" to "Hard", "good" to "Good", "easy" to "Easy")

    data class Criterion(
        val id: String,
        val label: String,
        val points: Double,
        val description: String = "",
        val category: String = "other"
    )

    data class Rubric(val criteria: List<Criterion>) {
        val maxPoints: Double get() = rubricTotal(criteria)
        val empty: Boolean get() = criteria.isEmpty()
    }

    data class ParsedRubric(val rubric: Rubric, val warnings: List<String> = emptyList())

    data class Prompt(
        val id: String,
        val courseId: String = "",
        val course: String = "",
        val title: String,
        val kind: String = "",
        val question: String = "",
        val stimulus: String = "",
        val rubric: Rubric = Rubric(emptyList()),
        val sampleAnswer: String = "",
        val rubricSource: String = "user",
        val attempts: Int = 0,
        val lastPercent: Double? = null,
        val missed: List<String> = emptyList(),
        val lastRating: String = "",
        val gradedBy: String = "",
        val gradedOn: String = "",
        val intervalDays: Int = 0,
        val nextReview: String = "",
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    )

    data class CriterionScore(
        val id: String,
        val label: String,
        val max: Double,
        val awarded: Double,
        val lost: Double,
        val missed: Boolean
    )

    data class Scored(
        val criteria: List<CriterionScore>,
        val earned: Double,
        val max: Double,
        val percent: Double,
        val rating: String,
        val missed: List<String>
    )

    /** One prompt's review state, derived from its saved summary. */
    data class Entry(
        val promptId: String,
        val course: String,
        val title: String,
        val attempts: Int,
        val percent: Double?,
        val missed: List<String>,
        val lastGradedOn: String,
        val nextReview: String,
        val intervalDays: Int,
        val due: Boolean,
        val state: String
    ) {
        val missedCount: Int get() = missed.size
        val scoreLine: String
            get() = listOf(
                course,
                percent?.let { "${round1(it)}%" } ?: NOT_SCORED,
                "$missedCount missed rubric line${if (missedCount == 1) "" else "s"}"
            ).filter { it.isNotBlank() }.joinToString(" · ")
    }

    data class Section(val total: Int, val due: List<Entry>, val upcoming: Int) {
        val dueCount: Int get() = due.size
        val empty: Boolean get() = total == 0
    }

    fun round1(value: Double): Double = (value * 10).roundToInt() / 10.0

    /** Short display form: `3` rather than `3.0`, otherwise one decimal. */
    fun number(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

    fun rubricTotal(criteria: List<Criterion>): Double = round1(criteria.sumOf { it.points })

    fun normalizeRubric(criteria: List<Criterion>): List<Criterion> {
        val used = HashSet<String>()
        return criteria.filter { it.label.isNotBlank() || it.points > 0 }.mapIndexed { index, criterion ->
            val label = criterion.label.trim().ifEmpty { "Criterion ${index + 1}" }
            Criterion(
                id = criterion.id.trim().ifEmpty { slugId(label, used) },
                label = label,
                points = round1(maxOf(0.0, criterion.points)),
                description = criterion.description.trim(),
                category = normalizeCategory(criterion.category, label, criterion.description)
            )
        }
    }

    /** `clampPoints`: 0…max, rounded to one decimal. */
    fun clampPoints(value: Double?, max: Double): Double {
        if (value == null || !value.isFinite()) return 0.0
        val limit = maxOf(0.0, max)
        return round1(minOf(limit, maxOf(0.0, value)))
    }

    /** `scoreAttempt`: every criterion is scored; a missed line stays visible. */
    fun score(rubric: Rubric, awards: Map<String, Double>): Scored {
        val criteria = normalizeRubric(rubric.criteria)
        val scored = criteria.map { criterion ->
            val awarded = clampPoints(awards[criterion.id], criterion.points)
            CriterionScore(
                id = criterion.id,
                label = criterion.label,
                max = criterion.points,
                awarded = awarded,
                lost = round1(criterion.points - awarded),
                missed = awarded < criterion.points
            )
        }
        val max = rubricTotal(criteria)
        val earned = round1(scored.sumOf { it.awarded })
        val percent = if (max > 0) round1(earned / max * 100) else 0.0
        return Scored(
            criteria = scored,
            earned = earned,
            max = max,
            percent = percent,
            rating = percentToRating(percent),
            missed = scored.filter { it.missed }.map { it.label }
        )
    }

    /** `<50 again, <70 hard, <85 good, else easy`; an unscored attempt has no band. */
    fun percentToRating(percent: Double?): String {
        if (percent == null || !percent.isFinite()) return ""
        return when {
            percent < 50 -> "again"
            percent < 70 -> "hard"
            percent < 85 -> "good"
            else -> "easy"
        }
    }

    fun ratingLabel(rating: String): String = RATING_LABELS[rating].orEmpty()

    /**
     * `frqReviewIntervalDays`: 90+ → 14 days, 80+ → 7, 60+ → 3, else 1.
     * Missing any rubric criterion caps the interval at three days even after a
     * high score, because the omission is what the next attempt should target.
     */
    fun reviewIntervalDays(percent: Double?, missed: Int): Int {
        val score = percent?.takeIf { it.isFinite() }
        val days = when {
            score == null -> 1
            score >= 90 -> 14
            score >= 80 -> 7
            score >= 60 -> 3
            else -> 1
        }
        return if (missed > 0) minOf(days, 3) else days
    }

    fun addDays(day: String, days: Int): String {
        val key = day.trim().take(10)
        if (key.length < 10) return ""
        return runCatching { LocalDate.parse(key).plusDays(maxOf(1, days).toLong()).toString() }.getOrDefault("")
    }

    fun entry(prompt: Prompt, today: String): Entry {
        val intervalDays = reviewIntervalDays(prompt.lastPercent, prompt.missed.size)
        val savedNext = normalizeDay(prompt.nextReview)
        val next = savedNext.ifEmpty {
            val gradedOn = normalizeDay(prompt.gradedOn)
            if (gradedOn.isEmpty()) "" else addDays(gradedOn, intervalDays)
        }
        val due = prompt.attempts > 0 && (next.isEmpty() || next <= today)
        val state = when {
            prompt.attempts <= 0 -> "new"
            due -> "due"
            next.isNotEmpty() -> "scheduled"
            else -> "due"
        }
        return Entry(
            promptId = prompt.id,
            course = prompt.course.ifBlank { prompt.courseId },
            title = prompt.title,
            attempts = prompt.attempts,
            percent = prompt.lastPercent?.takeIf { it.isFinite() }?.let { round1(it) },
            missed = prompt.missed,
            lastGradedOn = normalizeDay(prompt.gradedOn),
            nextReview = next,
            intervalDays = intervalDays,
            due = due,
            state = state
        )
    }

    /** `frqReviewQueue`: due first, then unpractised, then scheduled. */
    fun queue(prompts: List<Prompt>, today: String, limit: Int = 0): List<Entry> {
        val rank = mapOf("due" to 0, "new" to 1, "scheduled" to 2)
        val rows = prompts.map { entry(it, today) }
            .sortedWith(
                compareBy<Entry> { rank[it.state] ?: 3 }
                    .thenBy { it.nextReview }
                    .thenBy { it.course.lowercase() }
                    .thenBy { it.title.lowercase() }
            )
        return if (limit > 0) rows.take(limit) else rows
    }

    /** The Today card: due prompts only, three at most, plus the upcoming count. */
    fun section(prompts: List<Prompt>, today: String, limit: Int = 3): Section {
        val queue = queue(prompts, today)
        val due = queue.filter { it.due }
        return Section(
            total = prompts.size,
            due = due.take(limit.coerceAtLeast(0)),
            upcoming = queue.count { it.state == "scheduled" }
        )
    }

    fun applyAttempt(
        prompt: Prompt,
        scored: Scored,
        takenOn: String,
        gradedBy: String = "self",
        now: Long = System.currentTimeMillis()
    ): Prompt {
        val gradedOn = normalizeDay(takenOn).ifEmpty { LocalDate.now().toString() }
        val intervalDays = reviewIntervalDays(scored.percent, scored.missed.size)
        return prompt.copy(
            attempts = prompt.attempts + 1,
            lastPercent = scored.percent,
            missed = scored.missed,
            lastRating = scored.rating,
            gradedBy = gradedBy,
            gradedOn = gradedOn,
            intervalDays = intervalDays,
            nextReview = addDays(gradedOn, intervalDays),
            updatedAt = now
        )
    }

    fun percentLine(entry: Entry): String =
        entry.percent?.let { "${round1(it)}%" } ?: NOT_SCORED

    /** The plugin's rubric parser: bullet forms and a Markdown table. */
    fun parseRubric(text: String): ParsedRubric {
        val criteria = ArrayList<Criterion>()
        val warnings = ArrayList<String>()
        val used = HashSet<String>()
        for (raw in text.replace("\r\n", "\n").split("\n")) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("|")) {
                val cells = trimmed.removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
                if (cells.size < 2) continue
                if (cells.first().lowercase() in setOf("criterion", "criteria", "point", "points", "description", "item")) continue
                if (cells.all { Regex("^:?-{2,}:?$").matches(it) }) continue
                val pointIndex = cells.withIndex().indexOfFirst { (index, cell) ->
                    index > 0 && Regex("^\\d+(?:\\.\\d+)?$").matches(cell)
                }
                if (pointIndex < 1) continue
                val label = cells.take(pointIndex).joinToString(" ").trim().ifEmpty { "Criterion ${criteria.size + 1}" }
                val points = cells[pointIndex].toDoubleOrNull() ?: continue
                val description = cells.drop(pointIndex + 1).joinToString(" ").trim()
                criteria += Criterion(slugId(label, used), label, points, description, categoryOf(label, description))
                continue
            }
            val bullet = Regex("^[-*+]\\s+(.*)$").find(trimmed) ?: continue
            val body = bullet.groupValues[1].trim()
            var points: Double? = null
            var rest = body
            Regex("^\\[(\\d+(?:\\.\\d+)?)]\\s*(.+)$").find(body)?.let {
                points = it.groupValues[1].toDoubleOrNull(); rest = it.groupValues[2]
            }
            if (points == null) {
                Regex("^\\((\\d+(?:\\.\\d+)?)\\)\\s*(.+)$").find(body)?.let {
                    points = it.groupValues[1].toDoubleOrNull(); rest = it.groupValues[2]
                }
            }
            if (points == null) {
                Regex("^(\\d+(?:\\.\\d+)?)\\s*(?:points?|pts?)\\s*[:–—-]\\s*(.+)$", RegexOption.IGNORE_CASE).find(body)?.let {
                    points = it.groupValues[1].toDoubleOrNull(); rest = it.groupValues[2]
                }
            }
            if (points == null) {
                Regex("^(.+?)\\s*\\((\\d+(?:\\.\\d+)?)\\s*(?:points?|pts?)\\)\\s*$", RegexOption.IGNORE_CASE).find(body)?.let {
                    points = it.groupValues[2].toDoubleOrNull(); rest = it.groupValues[1]
                }
            }
            val split = splitCriterion(rest)
            val value = points ?: 1.0
            if (points == null) warnings += "\"${split.first}\" had no point value, so it starts at 1 point."
            criteria += Criterion(slugId(split.first, used), split.first, value, split.second, categoryOf(split.first, split.second))
        }
        return ParsedRubric(Rubric(criteria), warnings)
    }

    /** `splitCriterion`: an optional `[category]` prefix, then `Label: description`. */
    private fun splitCriterion(text: String): Pair<String, String> {
        var body = text.trim()
        Regex("^\\[([a-z][a-z -]{2,30})]\\s*(.+)$", RegexOption.IGNORE_CASE).find(body)?.let { match ->
            val category = match.groupValues[1].trim().lowercase().replace(' ', '-')
            if (category in CATEGORIES) body = match.groupValues[2].trim()
        }
        val colon = body.indexOf(':')
        return if (colon in 1..60) {
            body.substring(0, colon).trim() to body.substring(colon + 1).trim()
        } else {
            body.ifEmpty { "Criterion" } to ""
        }
    }

    private fun categoryOf(label: String, description: String): String {
        val text = "$label $description".lowercase(Locale.US)
        return when {
            text.contains("thesis") -> "thesis"
            text.contains("evidence") || text.contains("quote") || text.contains("document") -> "evidence"
            text.contains("reason") || text.contains("explain") || text.contains("argument") -> "reasoning"
            text.contains("calculation") || text.contains("compute") -> "calculation"
            text.contains("unit") -> "units"
            text.contains("notation") || text.contains("notation") -> "notation"
            text.contains("communicat") || text.contains("clarity") -> "communication"
            else -> "other"
        }
    }

    private fun normalizeCategory(value: String, label: String, description: String): String {
        val given = value.trim().lowercase()
        return if (given in CATEGORIES) given else categoryOf(label, description)
    }

    private fun slugId(label: String, used: MutableSet<String>): String {
        val base = label.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifEmpty { "criterion" }
        var id = base
        var n = 2
        while (used.contains(id)) {
            id = "$base-$n"
            n++
        }
        used += id
        return id
    }

    fun normalizeDay(value: String): String =
        Regex("\\d{4}-\\d{2}-\\d{2}").find(value.trim())?.value.orEmpty()

    fun newId(now: Long = System.currentTimeMillis()): String =
        "frq-${now.toString(36)}-${(0..46655).random().toString(36).padStart(3, '0')}"
}
