package com.mcq_tracker.domain

/**
 * Queue for a graded attempt whose Room write threw, a port of `offline.js`'s
 * attempt queue. The English error text stays on the stored row; the screen
 * shows a count from the table.
 *
 * The queue never re-applies the scheduler: a retry only inserts the attempt
 * row, so a question whose scheduler state was already saved is not counted
 * twice. `notes.js:hasAttemptId` is the same rule on the plugin side.
 */
object PendingAttempts {
    /** Stable code for a write that could not be stored. */
    const val WRITE_FAILED = "attempt_write_failed"

    /** The plugin caps its offline queue; 50 rows is the same order of size. */
    const val MAX = 50

    private const val SEPARATOR = "\t"
    private const val FIELD_COUNT = 7

    data class Pending(
        val questionId: String,
        val picked: String,
        val correct: Boolean,
        val confidence: Int,
        val seconds: Int,
        val createdAt: Long,
        val code: String = WRITE_FAILED
    ) {
        /** One graded answer is one row: the same question at the same time. */
        val key: String get() = "$questionId@$createdAt"
    }

    /** Adds one row unless the same answer is already waiting, newest last. */
    fun enqueue(rows: List<Pending>, row: Pending): List<Pending> {
        if (rows.any { it.key == row.key }) return rows
        val next = rows + row
        return if (next.size <= MAX) next else next.takeLast(MAX)
    }

    fun remove(rows: List<Pending>, key: String): List<Pending> = rows.filterNot { it.key == key }

    fun encode(rows: List<Pending>): String = rows.joinToString("\n") { row ->
        listOf(
            clean(row.questionId),
            clean(row.picked),
            if (row.correct) "1" else "0",
            row.confidence.toString(),
            row.seconds.toString(),
            row.createdAt.toString(),
            clean(row.code)
        ).joinToString(SEPARATOR)
    }

    /** Ignores a malformed line rather than dropping the whole queue. */
    fun decode(text: String?): List<Pending> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lineSequence().mapNotNull { line ->
            val parts = line.split(SEPARATOR)
            if (parts.size != FIELD_COUNT) return@mapNotNull null
            val confidence = parts[3].toIntOrNull() ?: return@mapNotNull null
            val seconds = parts[4].toIntOrNull() ?: return@mapNotNull null
            val createdAt = parts[5].toLongOrNull() ?: return@mapNotNull null
            if (parts[0].isBlank()) return@mapNotNull null
            Pending(
                questionId = parts[0],
                picked = parts[1],
                correct = parts[2] == "1",
                confidence = confidence.coerceIn(1, 3),
                seconds = seconds.coerceAtLeast(0),
                createdAt = createdAt,
                code = parts[6].ifBlank { WRITE_FAILED }
            )
        }.toList().takeLast(MAX)
    }

    /** Tabs and newlines would break the line format, so they become spaces. */
    private fun clean(value: String): String = value.replace(SEPARATOR, " ").replace("\n", " ").replace("\r", " ")
}
