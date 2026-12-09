package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Ports `src/concept-mastery.js`, `buildCalibration` and `buildRetention`
 * from `src/analytics.js`. History here is binary (the plugin's `score` field
 * is not written by the app), so credit is one for a correct attempt and zero
 * otherwise, which is exactly `creditOf` for unscored rows.
 */
object Analytics {
    data class Concept(
        val path: String,
        val label: String,
        val questions: Int,
        val attempts: Int,
        val correct: Int,
        val accuracy: Double?,
        val band: String
    )

    data class CalibrationBucket(
        val confidence: Int,
        val label: String,
        val attempts: Int,
        val correct: Int,
        val accuracy: Double?,
        val id: String = ""
    )

    data class Calibration(
        val buckets: List<CalibrationBucket>,
        val total: Int,
        val unrated: CalibrationBucket
    )

    data class RetentionWeek(val start: String, val attempts: Int, val correct: Int, val accuracy: Double?)

    data class Retention(
        val weeks: List<RetentionWeek>,
        val attempts: Int,
        val correct: Int,
        val accuracy: Double?
    )

    fun masteryBand(accuracy: Double?): String = when {
        accuracy == null -> "untried"
        accuracy < 0.6 -> "weak"
        accuracy < 0.8 -> "developing"
        else -> "strong"
    }

    fun bandLabel(band: String): String = when (band) {
        "weak" -> "Needs work"
        "developing" -> "Developing"
        "strong" -> "Strong"
        else -> "Not tried"
    }

    fun sourceLabel(path: String): String {
        val clean = path.trim()
        val base: String = clean.split('/').lastOrNull() ?: ""
        return base.replace(Regex("\\.md$", RegexOption.IGNORE_CASE), "").ifBlank { "Untitled note" }
    }

    /** One row per source note, weakest first; untried notes stay but sort last. */
    fun concepts(questions: List<QuestionEntity>): List<Concept> {
        val rows = LinkedHashMap<String, Concept>()
        for (q in questions) {
            val path = q.sourcePath.trim()
            if (path.isEmpty()) continue
            val existing = rows[path]
            val credit = credit(q)
            rows[path] = if (existing == null) {
                Concept(
                    path = path,
                    label = sourceLabel(path),
                    questions = 1,
                    attempts = credit.first,
                    correct = credit.second,
                    accuracy = null,
                    band = "untried"
                )
            } else {
                existing.copy(
                    questions = existing.questions + 1,
                    attempts = existing.attempts + credit.first,
                    correct = existing.correct + credit.second
                )
            }
        }
        return rows.values.map { row ->
            val accuracy = if (row.attempts > 0) row.correct.toDouble() / row.attempts else null
            row.copy(accuracy = accuracy, band = masteryBand(accuracy))
        }.sortedWith(
            compareBy<Concept> { it.accuracy == null }
                .thenBy { it.accuracy ?: 0.0 }
                .thenByDescending { it.attempts }
                .thenBy { it.path.lowercase() }
        )
    }

    /**
     * The plugin's `creditSummary`: counters cover attempts trimmed out of
     * history, history gives the rest. No row carries a score in this app.
     */
    private fun credit(q: QuestionEntity): Pair<Int, Int> {
        val rows = History.parse(q.historyJson).filter { it.result == "correct" || it.result == "incorrect" }
        val counterAttempts = q.attempts.coerceAtLeast(0)
        val counterCorrect = q.correctCount.coerceIn(0, counterAttempts)
        if (rows.isEmpty()) return counterAttempts to counterCorrect
        val historyCorrect = rows.count { it.result == "correct" }
        val attempts = maxOf(counterAttempts, rows.size)
        val extraAttempts = (attempts - rows.size).coerceAtLeast(0)
        val extraCorrect = (counterCorrect - historyCorrect).coerceIn(0, extraAttempts)
        return attempts to (historyCorrect + extraCorrect)
    }

    /** Accuracy at each confidence level; explicit 0 is unrated, a blank confidence is ignored. */
    fun calibration(questions: List<QuestionEntity>, labels: List<String>): Calibration {
        val names = (0 until 3).map { index -> labels.getOrNull(index)?.trim().orEmpty().ifBlank { DEFAULT_LABELS[index] } }
        val attempts = IntArray(3)
        val correct = IntArray(3)
        var unratedAttempts = 0
        var unratedCorrect = 0
        var total = 0
        for (q in questions) {
            for (line in q.historyJson.split("\n")) {
                if (line.isBlank()) continue
                val parts = line.split("|")
                if (parts.size < 5) continue
                val result = parts[1]
                val raw = parts[4].trim()
                if (raw.isEmpty()) continue
                val confidence = raw.toDoubleOrNull()?.let { Math.round(it).toInt() } ?: continue
                val isCorrect = result == "correct"
                if (confidence == 0) {
                    unratedAttempts++
                    if (isCorrect) unratedCorrect++
                    continue
                }
                if (confidence !in 1..3) continue
                val at = confidence - 1
                attempts[at]++
                total++
                if (isCorrect) correct[at]++
            }
        }
        val buckets = names.mapIndexed { index, label ->
            val custom = labels.getOrNull(index)?.trim().orEmpty().isNotEmpty()
            CalibrationBucket(
                confidence = index + 1,
                label = label,
                attempts = attempts[index],
                correct = correct[index],
                accuracy = if (attempts[index] > 0) correct[index].toDouble() / attempts[index] else null,
                id = if (custom) "custom" else DEFAULT_IDS[index]
            )
        }
        return Calibration(
            buckets = buckets,
            total = total,
            unrated = CalibrationBucket(
                confidence = 0,
                label = "Unrated",
                attempts = unratedAttempts,
                correct = unratedCorrect,
                accuracy = if (unratedAttempts > 0) unratedCorrect.toDouble() / unratedAttempts else null,
                id = "unrated"
            )
        )
    }

    /**
     * Repeat attempts only, bucketed by the Monday-first week of the attempt,
     * over the last [weeks] weeks ending today. Future rows are ignored.
     */
    fun retention(questions: List<QuestionEntity>, today: String, weeks: Int = 8): Retention {
        val count = weeks.coerceIn(1, 26)
        val todayDate = LocalDate.parse(today)
        val first = todayDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((count - 1).toLong())
        val rows = (0 until count).map { index -> RetentionWeek(first.plusWeeks(index.toLong()).toString(), 0, 0, null) }
            .toMutableList()
        for (q in questions) {
            val entries = History.parse(q.historyJson)
                .filter { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it.whenText.take(10)) && it.whenText.take(10) <= today }
                .sortedBy { it.whenText }
            for (index in 1 until entries.size) {
                val day = entries[index].whenText.take(10)
                val week = ChronoUnit.WEEKS.between(first, LocalDate.parse(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))).toInt()
                if (week !in 0 until count) continue
                val row = rows[week]
                rows[week] = row.copy(
                    attempts = row.attempts + 1,
                    correct = row.correct + if (entries[index].result == "correct") 1 else 0
                )
            }
        }
        var attempts = 0
        var correct = 0
        val withAccuracy = rows.map { row ->
            val accuracy = if (row.attempts > 0) row.correct.toDouble() / row.attempts else null
            attempts += row.attempts
            correct += row.correct
            row.copy(accuracy = accuracy)
        }
        return Retention(
            weeks = withAccuracy,
            attempts = attempts,
            correct = correct,
            accuracy = if (attempts > 0) correct.toDouble() / attempts else null
        )
    }

    private val DEFAULT_LABELS = listOf("Guessing", "Unsure", "Confident")
    private val DEFAULT_IDS = listOf("guessing", "unsure", "confident")
}
