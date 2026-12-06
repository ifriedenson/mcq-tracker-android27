package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Port of `src/results-export.js`: a plain CSV writer for results and attempt
 * history, plus the answer-free practice and review sheets.
 *
 * Questions only — the app has no card model yet, so the plugin's `card` rows
 * and `deck` column values have no counterpart here.
 */
object ResultsExport {
    val SUMMARY_COLUMNS = listOf(
        "kind", "id", "path", "deck", "course", "test", "section", "domain", "skill", "unit",
        "difficulty", "attempts", "correct_count", "accuracy", "accuracy_percent",
        "time_spent_seconds", "average_seconds", "streak", "last_result", "last_date",
        "next_review", "last_confidence", "last_error_type", "flagged", "study_status", "due",
        "source", "source_link"
    )

    val ATTEMPT_COLUMNS = listOf(
        "kind", "id", "path", "deck", "course", "attempt", "when", "result", "seconds",
        "answer", "confidence", "error_type"
    )

    data class Csv(val columns: List<String>, val rows: List<List<String>>, val text: String)
    data class Sheet(val count: Int, val text: String)

    /** A field that starts with a spreadsheet formula marker is neutralised, not executed. */
    fun csvCell(value: String): String {
        var text = value
        if (text.isNotEmpty() && (text[0] == '=' || text[0] == '+' || text[0] == '@' || text[0] == '\t' || text[0] == '\r')) {
            text = "'$text"
        }
        if (text.any { it == '"' || it == ',' || it == '\r' || it == '\n' }) {
            text = "\"" + text.replace("\"", "\"\"") + "\""
        }
        return text
    }

    fun csvLine(cells: List<String>): String = cells.joinToString(",") { csvCell(it) }

    fun csvText(columns: List<String>, rows: List<List<String>>): String =
        (listOf(csvLine(columns)) + rows.map { csvLine(it) }).joinToString("\n") + "\n"

    fun resultsCsv(questions: List<QuestionEntity>, today: String): Csv {
        val rows = questions
            .sortedWith(Comparator { a, b ->
                naturalCompare(a.path.ifBlank { a.id }, b.path.ifBlank { b.id })
            })
            .map { summaryRow(it, today) }
        return Csv(SUMMARY_COLUMNS, rows, csvText(SUMMARY_COLUMNS, rows))
    }

    fun attemptsCsv(questions: List<QuestionEntity>): Csv {
        val rows = ArrayList<List<String>>()
        val sorted = questions.sortedWith(
            Comparator { a, b -> naturalCompare(a.path.ifBlank { a.id }, b.path.ifBlank { b.id }) }
        )
        for (question in sorted) {
            val label = idOf(question)
            val path = question.path.ifBlank { question.id }
            History.parse(question.historyJson).forEachIndexed { index, entry ->
                rows.add(
                    listOf(
                        "question", label, path, "", question.course, (index + 1).toString(),
                        entry.whenText, entry.result, entry.seconds.toString(), entry.answer,
                        if (entry.confidence > 0) entry.confidence.toString() else "",
                        entry.error
                    )
                )
            }
        }
        return Csv(ATTEMPT_COLUMNS, rows, csvText(ATTEMPT_COLUMNS, rows))
    }

    private fun summaryRow(question: QuestionEntity, today: String): List<String> {
        val attempts = question.attempts.coerceAtLeast(0)
        val correct = question.correctCount.coerceIn(0, attempts)
        val seconds = question.timeSpentTotal.coerceAtLeast(0)
        val accuracy = if (attempts > 0) correct.toDouble() / attempts else null
        return listOf(
            "question",
            idOf(question),
            question.path.ifBlank { question.id },
            "",
            question.course,
            question.test,
            question.section,
            question.domain,
            question.skill,
            question.unit,
            question.difficulty,
            attempts.toString(),
            correct.toString(),
            accuracy?.let { number(round(it, 4)) } ?: "",
            accuracy?.let { number(round(it * 100, 1)) } ?: "",
            seconds.toString(),
            if (attempts > 0) number(round(seconds.toDouble() / attempts, 1)) else "",
            question.streak.toString(),
            question.result,
            lastAttemptDate(question),
            question.nextReview.orEmpty().take(10),
            question.lastConfidence?.toString() ?: "",
            question.lastErrorType,
            if (question.flagged) "true" else "false",
            question.studyStatus,
            if (QuestionQueue.isDue(question, today)) "true" else "false",
            question.sourceLabel,
            question.sourceLink
        )
    }

    /** `question_id` when the note has one, otherwise the app's note id. */
    private fun idOf(question: QuestionEntity): String =
        question.officialId.ifBlank { question.id }

    private fun lastAttemptDate(question: QuestionEntity): String {
        val history = History.parse(question.historyJson)
        return history.lastOrNull()?.whenText?.take(10)
            ?: question.firstAttempted?.take(10).orEmpty()
    }

    /** The most recent recorded miss, as `lastMistakeOf` computes it. */
    data class Mistake(val answer: String, val reason: String, val whenText: String)

    fun lastMistake(question: QuestionEntity): Mistake? {
        val misses = History.parse(question.historyJson).filter { it.result == "incorrect" }
        val latest = misses.maxByOrNull { it.whenText }
        val latestAttemptWasMiss = question.result == "incorrect"
        val answer = latest?.answer?.takeIf { it.isNotBlank() }
            ?: if (latestAttemptWasMiss) question.lastAnswer else ""
        val reason = latest?.error?.takeIf { it.isNotBlank() } ?: question.lastErrorType.trim()
        val whenText = latest?.whenText?.take(10)
            ?: if (latestAttemptWasMiss) lastAttemptDate(question) else ""
        if (answer.isBlank() && reason.isBlank() && whenText.isBlank()) return null
        return Mistake(inline(answer), inline(reason), whenText)
    }

    /**
     * A printable question sheet. Answer, rationale and notes are never copied:
     * the sheet is built from the stored stimulus, stem, pairs and choices.
     */
    fun practiceSheet(questions: List<QuestionEntity>, date: String, review: Boolean = false): Sheet {
        val day = safeDay(date)
        val lines = ArrayList<String>()
        lines.add(if (review) "# Error-log review sheet" else "# Answer-free practice sheet")
        lines.add("")
        lines.add(
            if (review) "Compiled $day from ${questions.size} question${plural(questions.size)} due for review."
            else "Generated $day from ${questions.size} question${plural(questions.size)} in the current filter."
        )
        lines.add("")
        lines.add(
            if (review) {
                "Each item keeps the last recorded mistake for context. The correct answer, rationale and source notes are omitted; write your answers below, then check the original notes."
            } else {
                "Answer keys, rationales and source notes are omitted. Write your answers below, then check the original notes."
            }
        )
        lines.add("")

        questions.forEachIndexed { index, question ->
            lines.add("## ${index + 1}. ${labelOf(question, index)}")
            lines.add("")
            val meta = listOf(question.course, question.skill, question.difficulty)
                .map { inline(it) }
                .filter { it.isNotEmpty() }
            if (meta.isNotEmpty()) {
                lines.add("_${meta.joinToString(" · ")}_")
                lines.add("")
            }
            if (review) {
                lastMistake(question)?.let { mistake ->
                    val bits = listOf(
                        if (mistake.answer.isNotEmpty()) "chose ${mistake.answer}" else "",
                        if (mistake.reason.isNotEmpty()) "reason: ${mistake.reason}" else "",
                        if (mistake.whenText.isNotEmpty()) "on ${mistake.whenText}" else ""
                    ).filter { it.isNotEmpty() }
                    lines.add("**Original mistake:** ${bits.joinToString(" · ")}")
                    lines.add("")
                }
            }
            if (question.stimulus.isNotBlank()) {
                lines.add("**Stimulus**")
                lines.add("")
                lines.add(question.stimulus)
                lines.add("")
            }
            if (question.stem.isNotBlank()) {
                lines.add("**Question**")
                lines.add("")
                lines.add(question.stem)
                lines.add("")
            } else {
                lines.add("**Question**")
                lines.add("")
                lines.add("_Question text was not found in this note._")
                lines.add("")
            }
            if (question.pairs.isNotEmpty()) {
                lines.add("**Match each item**")
                lines.add("")
                question.pairs.forEach { pair ->
                    lines.add("- ${inline(pair.first)} → ______________________________")
                }
                lines.add("")
            } else if (question.choices.isNotEmpty()) {
                lines.add("**Choices**")
                lines.add("")
                question.choices.forEach { choice ->
                    lines.add("- **${choice.letter}.** ${inline(choice.text)}")
                }
                lines.add("")
            }
            lines.add("**Your answer:** ______________________________")
            lines.add("")
            lines.add("---")
            lines.add("")
        }

        lines.add("## Answer sheet")
        lines.add("")
        if (questions.isEmpty()) {
            lines.add(if (review) "_No questions are due for review._" else "_No questions matched the current filter._")
            lines.add("")
        }
        questions.forEachIndexed { index, question ->
            lines.add("- **${index + 1}. ${labelOf(question, index)}:** ______________________________")
        }
        val text = lines.joinToString("\n").replace(Regex("\\n{3,}"), "\n\n").trimEnd() + "\n"
        return Sheet(questions.size, text)
    }

    fun resultFileNames(date: String): Pair<String, String> {
        val day = safeDay(date)
        return "mcq-results-$day.csv" to "mcq-attempts-$day.csv"
    }

    fun practiceSheetFileName(date: String): String = "mcq-practice-sheet-${safeDay(date)}.md"

    fun reviewSheetFileName(date: String): String = "mcq-review-sheet-${safeDay(date)}.md"

    fun safeDay(date: String): String {
        val value = date.trim()
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)) value else "export"
    }

    fun today(): String = LocalDate.now().toString()

    /** `inline`: collapse whitespace runs and trim, as the sheet writer does. */
    fun inline(value: String): String = value.replace(Regex("\\s+"), " ").trim()

    private fun labelOf(question: QuestionEntity, index: Int): String =
        inline(question.officialId).ifEmpty { inline(question.id) }.ifEmpty { "Question ${index + 1}" }

    private fun plural(count: Int): String = if (count == 1) "" else "s"

    /** `localeCompare(..., { numeric: true })`: digit runs compare by value. */
    fun naturalCompare(left: String, right: String): Int {
        var i = 0
        var j = 0
        while (i < left.length && j < right.length) {
            val a = left[i]
            val b = right[j]
            if (a.isDigit() && b.isDigit()) {
                val startA = i
                val startB = j
                while (i < left.length && left[i].isDigit()) i++
                while (j < right.length && right[j].isDigit()) j++
                val numberA = left.substring(startA, i).trimStart('0')
                val numberB = right.substring(startB, j).trimStart('0')
                val byLength = numberA.length.compareTo(numberB.length)
                if (byLength != 0) return byLength
                val byValue = numberA.compareTo(numberB)
                if (byValue != 0) return byValue
            } else {
                val byChar = a.lowercaseChar().compareTo(b.lowercaseChar())
                if (byChar != 0) return byChar
                i++
                j++
            }
        }
        return (left.length - i).compareTo(right.length - j)
    }

    private fun round(value: Double, digits: Int): Double {
        val factor = Math.pow(10.0, digits.toDouble())
        return Math.round(value * factor) / factor
    }

    /** JS `String(number)`: no trailing `.0`, plain decimal notation. */
    private fun number(value: Double): String =
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
