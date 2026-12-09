package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Port of the miss-reason half of `src/constants.js:314-350` and
 * `setAttemptErrorType` in `src/history.js:90-107`.
 *
 * The ten reasons are the default settings list; a non-quantitative subject is
 * narrowed to the five universal ones. A note tagged before the list narrowed
 * keeps its tag so it can still be seen and cleared.
 */
object MissReasons {
    val BASE = listOf("careless", "content gap", "misread", "ran out of time", "guessed")

    val ALL = BASE + listOf(
        "setup error",
        "algebra/arithmetic slip",
        "unit error",
        "sign error",
        "wrong formula"
    )

    private val QUANT = Regex(
        "math|calcul|algebr|geometr|trigonometr|statist|physic|chem|econ|engineer|biolog|account",
        RegexOption.IGNORE_CASE
    )

    /** `isQuantSubject`: no subject metadata at all counts as quantitative. */
    fun isQuantSubject(question: QuestionEntity): Boolean {
        val hay = listOf(question.test, question.course, question.skill, question.domain)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (hay.isBlank()) return true
        return QUANT.containsMatchIn(hay)
    }

    /**
     * A string key for one stored reason id. The ids are saved in history, so
     * they stay as they are; only the words on screen come from the table.
     */
    fun labelKey(id: String): String =
        "miss_" + id.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    fun forQuestion(question: QuestionEntity): List<String> {
        val types = if (isQuantSubject(question)) ALL.toList() else BASE.toList()
        val current = question.lastErrorType
        return if (current.isNotBlank() && !types.contains(current)) types + current else types
    }

    /**
     * Sets field 6 of one history row — the last row when `attemptId` is empty,
     * otherwise the last row carrying that id. Rows shorter than six fields are
     * padded first, as the plugin does.
     */
    fun tag(history: String, attemptId: String, type: String): String {
        val rows = history.split("\n").filter { it.isNotBlank() }.toMutableList()
        if (rows.isEmpty()) return history
        val wanted = attemptId.trim()
        var index = -1
        if (wanted.isNotEmpty()) {
            for (i in rows.indices.reversed()) {
                if (rows[i].split("|").getOrNull(6)?.trim() == wanted) {
                    index = i
                    break
                }
            }
        }
        if (index < 0 && wanted.isEmpty()) index = rows.lastIndex
        if (index < 0) return history
        val parts = rows[index].split("|").toMutableList()
        while (parts.size < 6) parts.add("")
        parts[5] = type
        rows[index] = parts.joinToString("|")
        return rows.joinToString("\n")
    }
}
