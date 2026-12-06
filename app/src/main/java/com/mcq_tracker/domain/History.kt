package com.mcq_tracker.domain

/**
 * Attempt history in the plugin's row format:
 * `date|result|seconds|answer|confidence|error_type|attempt_id`.
 *
 * The app stores the rows newline-separated. Answers are sanitised when the row
 * is written so a typed answer can never split the row.
 */
object History {
    const val LIMIT = 500

    data class Row(
        val whenText: String,
        val result: String,
        val seconds: Int,
        val answer: String,
        val confidence: Int,
        val error: String = "",
        val attemptId: String = ""
    )

    fun append(history: String, row: String, limit: Int = LIMIT): String {
        val rows = history.split("\n").filter { it.isNotBlank() }.toMutableList()
        rows.add(row)
        if (rows.size > limit) {
            return rows.takeLast(limit).joinToString("\n")
        }
        return rows.joinToString("\n")
    }

    fun buildRow(nowText: String, correct: Boolean, seconds: Int, answer: String, confidence: Int, attemptId: String = ""): String {
        val chosen = answer.replace(Regex("[|\\n\\r]"), "/")
        return "$nowText|${if (correct) "correct" else "incorrect"}|$seconds|$chosen|$confidence||$attemptId"
    }

    /** `applySkip`'s row: `when|skipped|0||||id` (`src/notes.js:456`). */
    fun buildSkipRow(nowText: String, attemptId: String = ""): String = "$nowText|skipped|0||||$attemptId"

    fun parse(history: String): List<Row> =
        history.split("\n").filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 5) return@mapNotNull null
            Row(
                whenText = parts[0],
                result = parts[1],
                seconds = parts[2].toIntOrNull() ?: 0,
                answer = parts[3],
                confidence = parts[4].toIntOrNull() ?: 0,
                error = parts.getOrElse(5) { "" },
                attemptId = parts.getOrElse(6) { "" }
            )
        }
}
