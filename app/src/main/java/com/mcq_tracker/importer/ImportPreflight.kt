package com.mcq_tracker.importer

import com.mcq_tracker.parser.ObsidianParser

/**
 * The app's import gate. It checks every note before the repository is called,
 * so a source with a bad note, a duplicate id or a malformed JSON paste writes
 * nothing at all. The problem strings reuse the plugin's import checks
 * (`importer.js:cacheIssues`) and Quick add's own messages.
 */
object ImportPreflight {
    data class Problem(val path: String, val problem: String)

    data class Report(
        val label: String,
        val scanned: Int,
        val questions: Int,
        val skipped: Int,
        val problems: List<Problem>
    ) {
        val ok: Boolean get() = questions > 0 && problems.isEmpty()
        val failed: Boolean get() = !ok
        val duplicates: Int get() = problems.count { it.problem.startsWith("Duplicate id ") }

        /** One line for the import card. */
        val summary: String
            get() {
                val parts = ArrayList<String>()
                parts.add("$questions question${if (questions == 1) "" else "s"} ready")
                if (skipped > 0) parts.add("$skipped skipped")
                if (problems.isNotEmpty()) parts.add("${problems.size} problem${if (problems.size == 1) "" else "s"}")
                return parts.joinToString(" · ")
            }

        /** The plugin's wording when there is nothing it can import. */
        val message: String
            get() = when {
                scanned == 0 -> "No notes were found there."
                questions == 0 && problems.isEmpty() ->
                    "No question notes were found. Each note needs a question and answer, answer choices, or a question_type property."
                problems.isNotEmpty() -> "Nothing was imported. Fix the notes below and try again."
                else -> ""
            }

        /** Stable code for the summary line, so the screen can translate it. */
        val summaryCode: String
            get() = if (problems.isNotEmpty()) "problems" else if (skipped > 0) "skipped" else "ready"

        /** Stable code for the message line, so the screen can translate it. */
        val messageCode: String
            get() = when {
                scanned == 0 -> "no_notes"
                questions == 0 && problems.isEmpty() -> "no_questions"
                problems.isNotEmpty() -> "nothing"
                else -> ""
            }

        /** Problems grouped by their wording, the way the plugin's report groups them. */
        val grouped: List<Pair<String, List<Problem>>>
            get() = problems.groupBy { it.problem }.map { (problem, rows) -> problem to rows }
    }

    /** Maps a problem sentence to a stable code, or "" when it is free text. */
    fun problemCode(text: String): String = when {
        text == "No question ID" -> "no_id"
        text == "No answer" -> "no_answer"
        text == "No answer choices" -> "no_choices"
        text.startsWith("Duplicate id ") -> "duplicate"
        else -> ""
    }

    /** The value a problem code needs, such as a duplicate id. */
    fun problemArg(text: String): String = text.removePrefix("Duplicate id ")

    data class Gate<T>(val report: Report, val result: T?)

    /**
     * Runs [write] only when the whole source passes. A failed preflight returns
     * a null result, which is what makes "nothing partially written" testable.
     */
    fun <T> writeIfClean(entries: List<NoteImporter.Entry>, label: String, write: (List<NoteImporter.Entry>) -> T): Gate<T> {
        val report = check(entries, label)
        if (!report.ok) return Gate(report, null)
        return Gate(report, write(entries))
    }

    /** The same gate for a suspending writer such as the Room repository. */
    suspend fun <T> writeIfCleanSuspending(
        entries: List<NoteImporter.Entry>,
        label: String,
        write: suspend (List<NoteImporter.Entry>) -> T
    ): Gate<T> {
        val report = check(entries, label)
        if (!report.ok) return Gate(report, null)
        return Gate(report, write(entries))
    }

    fun check(entries: List<NoteImporter.Entry>, label: String = "Import"): Report {
        if (entries.isEmpty()) return Report(label, 0, 0, 0, emptyList())

        // A JSON paste is a real source error, not a note. Report it instead of
        // silently importing an empty question row.
        if (entries.size == 1) {
            val json = jsonProblem(entries[0].text)
            if (json != null) {
                return Report(label, 1, 0, 0, listOf(Problem(entries[0].path, json)))
            }
        }

        var questions = 0
        var skipped = 0
        val problems = ArrayList<Problem>()
        val seen = HashSet<String>()

        for (entry in entries) {
            val id = NoteImporter.idForPath(entry.path)
            if (id.isBlank()) {
                problems.add(Problem(entry.path, "No question ID"))
                continue
            }
            val note = ObsidianParser.parseNote(entry.text)
            if (!NoteImporter.looksLikeQuestion(note)) {
                skipped++
                continue
            }
            if (!seen.add(id)) {
                problems.add(Problem(entry.path, "Duplicate id $id"))
                continue
            }

            val issues = ArrayList(NoteImporter.issuesFor(note))
            val declared = note.text("choices").trim().toIntOrNull()
            val actual = note.sections.choices.size
            if (declared != null && declared != actual) {
                issues.add("Expected $declared answer choices, found $actual")
            }
            if (issues.isEmpty()) questions++
            else issues.forEach { problems.add(Problem(entry.path, it)) }
        }

        return Report(label, entries.size, questions, skipped, problems)
    }

    /**
     * Quick add blocks are checked with the parser's own messages. A block with
     * any problem blocks the whole paste, because the import is one transaction.
     */
    fun checkQuickAdd(result: QuickAdd.Result, label: String = "Pasted questions"): Report {
        val problems = result.issues.map { issue ->
            Problem("Block ${issue.index + 1}: ${issue.question}", issue.message)
        }
        val questions = if (problems.isEmpty()) result.items.size else 0
        return Report(label, result.items.size + result.issues.distinctBy { it.index }.size, questions, 0, problems)
    }

    /** Same gate for a Quick add paste; writes every block only when all parse. */
    fun <T> writeQuickAddIfClean(
        result: QuickAdd.Result,
        label: String,
        write: (List<NoteImporter.Entry>) -> T
    ): Gate<T> {
        val report = checkQuickAdd(result, label)
        if (!report.ok) return Gate(report, null)
        val entries = QuickAdd.entries(result.items)
        return Gate(report, write(entries))
    }

    /**
     * A malformed JSON object and a well-formed JSON object are both reported:
     * neither is a Markdown question note, but saying "bad JSON" is more useful
     * than importing a blank note.
     */
    private fun jsonProblem(text: String): String? {
        val body = text.trim()
        if (!(body.startsWith('{') || body.startsWith('['))) return null
        if (body.contains("## ") || body.startsWith("---")) return null
        return if (balancedJson(body)) {
            "This source is JSON. This import reads Markdown question notes; paste a note or Quick add blocks instead."
        } else {
            "This source is not valid JSON."
        }
    }

    private fun balancedJson(text: String): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in text) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            if (closerFor(c) != null) {
                depth++
                continue
            }
            if (c == '}' || c == ']') {
                depth--
                if (depth < 0) return false
            } else if (c == '"') inString = true
        }
        return !inString && depth == 0
    }

    private fun closerFor(open: Char): Char? = when (open) {
        '{' -> '}'
        '[' -> ']'
        else -> null
    }
}
