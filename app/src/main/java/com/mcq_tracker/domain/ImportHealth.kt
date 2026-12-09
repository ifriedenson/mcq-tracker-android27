package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Read-only scan of the app's question rows, a port of `empty-state.js`
 * `scanQuestionNotes` and `importer.js` `cacheIssues`. It reports broken notes;
 * it never edits, repairs or deletes one.
 *
 * Row #55 adds the source-folder audit: the kept document URI of a question is
 * opened through a lookup the caller supplies, so a note whose file was moved,
 * deleted or lost its grant is reported next to the rows with missing fields.
 * The lookup stays a parameter, so the scan itself is plain Kotlin and testable.
 */
object ImportHealth {
    /** What the kept document URI answered. */
    enum class UriState(val code: String) {
        NO_URI("no_uri"),
        OK("ok"),
        MISSING("missing"),
        UNREADABLE("unreadable")
    }

    data class Broken(
        val path: String,
        val title: String,
        val problems: List<String>,
        val uriState: UriState = UriState.NO_URI
    ) {
        /** The English sentence for the file problem; the screen translates its own copy. */
        val fileProblem: String
            get() = when (uriState) {
                UriState.MISSING -> "The file for $path is missing."
                UriState.UNREADABLE -> "The file for $path cannot be opened."
                else -> ""
            }
    }

    data class Report(val valid: Int, val broken: List<Broken>, val unstamped: Int = 0) {
        val total: Int get() = valid + broken.size
        val problemCount: Int get() = broken.sumOf { it.problems.size }

        /** Rows whose kept file is gone or cannot be opened. */
        val missingFiles: Int
            get() = broken.count { it.uriState == UriState.MISSING || it.uriState == UriState.UNREADABLE }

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

    /**
     * [lookup] answers for the kept URI of one question. The default reports
     * `NO_URI`, which is the old behaviour: only the stored fields are checked.
     */
    fun scan(
        questions: List<QuestionEntity>,
        lookup: (String) -> UriState = { UriState.NO_URI }
    ): Report {
        var valid = 0
        val broken = ArrayList<Broken>()
        for (question in questions) {
            val problems = problemsFor(question)
            val state = if (question.sourceUri.isBlank()) UriState.NO_URI else lookup(question.sourceUri)
            val fileOk = state == UriState.OK || state == UriState.NO_URI
            if (problems.isEmpty() && fileOk) valid++ else broken.add(
                Broken(
                    path = question.path.ifBlank { question.id },
                    title = question.officialId.ifBlank { question.id },
                    problems = problems,
                    uriState = state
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
