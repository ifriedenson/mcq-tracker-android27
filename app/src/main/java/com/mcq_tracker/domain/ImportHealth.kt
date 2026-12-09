package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Read-only scan of the app's question rows, a port of `empty-state.js`
 * `scanQuestionNotes` and `importer.js` `cacheIssues`. It reports broken notes;
 * it never edits, repairs or deletes one.
 */
object ImportHealth {
    data class Broken(val path: String, val title: String, val problems: List<String>)

    data class Report(val valid: Int, val broken: List<Broken>, val unstamped: Int = 0) {
        val total: Int get() = valid + broken.size
        val problemCount: Int get() = broken.sumOf { it.problems.size }

        /** Stable code for the UI; the English sentence stays in [summary]. */
        val summaryCode: String
            get() = when {
                total == 0 -> "empty"
                broken.isEmpty() -> "all_ok"
                else -> "mixed"
            }

        val summary: String
            get() = when {
                total == 0 -> "No question notes have been imported yet."
                broken.isEmpty() -> "All $valid question note${if (valid == 1) "" else "s"} pass the import checks."
                else ->
                    "$valid question note${if (valid == 1) "" else "s"} pass · " +
                        "${broken.size} need${if (broken.size == 1) "s" else ""} a look"
            }
    }

    fun scan(questions: List<QuestionEntity>): Report {
        var valid = 0
        val broken = ArrayList<Broken>()
        for (question in questions) {
            val problems = problemsFor(question)
            if (problems.isEmpty()) valid++ else broken.add(
                Broken(
                    path = question.path.ifBlank { question.id },
                    title = question.officialId.ifBlank { question.id },
                    problems = problems
                )
            )
        }
        val unstamped = questions.count { it.sourcePath.isBlank() }
        return Report(valid, broken, unstamped)
    }

    /** The plugin's cache-level problem strings. */
    fun problemsFor(question: QuestionEntity): List<String> {
        val out = ArrayList<String>()
        if (question.id.isBlank()) out.add("No question ID")
        if (Regex("match|pair", RegexOption.IGNORE_CASE).containsMatchIn(question.questionType) && question.pairs.isNotEmpty()) {
            return out
        }
        if (question.answer.isBlank() && !(question.choices.isEmpty() && question.explanation.isNotBlank())) {
            out.add("No answer")
        }
        if (Regex("^[A-Ha-h]$").matches(question.answer.trim()) && question.choices.isEmpty()) {
            out.add("No answer choices")
        }
        return out
    }
}
