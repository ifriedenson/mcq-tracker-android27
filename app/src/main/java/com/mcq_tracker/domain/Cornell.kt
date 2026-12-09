package com.mcq_tracker.domain

/** Port of `src/cornell.js`: the fenced Cornell block, its parser and its template. */
object Cornell {
    data class Row(val cue: String, val note: String, val margin: String)

    data class Parsed(
        val title: String,
        val course: String,
        val summary: String,
        val cues: List<Row>,
        val issues: List<String>,
        val valid: Boolean
    )

    fun clean(value: String): String = value.replace(Regex("\\s+"), " ").trim()

    fun parse(source: String): Parsed {
        val title = ArrayList<String>()
        val course = ArrayList<String>()
        val summary = ArrayList<String>()
        val cues = ArrayList<MutableRow>()
        val issues = ArrayList<String>()
        var current: MutableRow? = null
        var field = ""

        fun append(target: MutableList<String>, value: String) {
            val text = clean(value)
            if (text.isNotEmpty()) target += text
        }

        source.replace("\r\n", "\n").replace("\r", "\n").split("\n").forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            Regex("^title\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                append(title, match.groupValues[1])
                field = "title"
                return@forEach
            }
            Regex("^course\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                append(course, match.groupValues[1])
                field = "course"
                return@forEach
            }
            Regex("^cue\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                current = MutableRow()
                cues += current!!
                append(current!!.cue, match.groupValues[1])
                field = "cue"
                return@forEach
            }
            Regex("^(?:note|notes)\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                val row = current
                if (row == null) {
                    issues += "Add a Cue: line before each Note: line."
                    field = ""
                } else {
                    append(row.note, match.groupValues[1])
                    field = "note"
                }
                return@forEach
            }
            Regex("^(?:margin|margin-note|aside)\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                val row = current
                if (row == null) {
                    issues += "Add a Cue: line before each Margin: line."
                    field = ""
                } else {
                    append(row.margin, match.groupValues[1])
                    field = "margin"
                }
                return@forEach
            }
            Regex("^summary\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let { match ->
                append(summary, match.groupValues[1])
                field = "summary"
                return@forEach
            }
            when (field) {
                "title" -> append(title, line)
                "course" -> append(course, line)
                "summary" -> append(summary, line)
                "cue" -> current?.let { append(it.cue, line) }
                "note" -> current?.let { append(it.note, line) }
                "margin" -> current?.let { append(it.margin, line) }
                else -> issues += "Could not read \"${line.take(60)}\". Use Title, Course, Cue, Note, Margin or Summary."
            }
        }

        val rows = cues.mapIndexed { index, row ->
            val cue = clean(row.cue.joinToString(" "))
            val note = clean(row.note.joinToString(" "))
            val margin = clean(row.margin.joinToString(" "))
            if (cue.isEmpty()) issues += "Cue ${index + 1} is empty."
            if (note.isEmpty()) issues += "Cue ${index + 1} has no Note."
            Row(cue, note, margin)
        }
        if (rows.isEmpty()) issues += "Add at least one Cue: and Note: pair."
        if (title.isEmpty()) issues += "Add a Title: line."
        return Parsed(
            title = clean(title.joinToString(" ")),
            course = clean(course.joinToString(" ")),
            summary = clean(summary.joinToString(" ")),
            cues = rows,
            issues = issues,
            valid = rows.isNotEmpty() && rows.all { it.cue.isNotEmpty() && it.note.isNotEmpty() } &&
                title.isNotEmpty() && issues.isEmpty()
        )
    }

    fun buildBlockSource(title: String, course: String, cues: List<Row>, summary: String): String {
        val lines = ArrayList<String>()
        lines += "Title: ${clean(title).ifEmpty { "Untitled Cornell note" }}"
        if (clean(course).isNotEmpty()) lines += "Course: ${clean(course)}"
        cues.forEach { row ->
            if (clean(row.cue).isEmpty() && clean(row.note).isEmpty()) return@forEach
            lines += "Cue: ${clean(row.cue)}"
            lines += "Note: ${clean(row.note)}"
            if (clean(row.margin).isNotEmpty()) lines += "Margin: ${clean(row.margin)}"
        }
        if (clean(summary).isNotEmpty()) lines += "Summary: ${clean(summary)}"
        return lines.joinToString("\n")
    }

    fun template(title: String, course: String): String = buildBlockSource(
        clean(title).ifEmpty { "Untitled Cornell note" },
        clean(course),
        listOf(
            Row("What is the main idea?", "Write the answer here after class.", "Add a key term or page number."),
            Row("What detail is easy to confuse?", "Add the distinction or example.", "")
        ),
        "Summarise the note in two or three sentences."
    )

    /** One `Q:` / `A:` pair of the note's Recall block. */
    data class RecallItem(val question: String, val answer: String)

    data class RecallParsed(val items: List<RecallItem>, val issues: List<String>)

    const val RECALL_FENCE = "recall"
    const val MAX_RECALL = 100

    /**
     * The plugin's Markdown note, with its YAML header, its fenced Cornell block and
     * the Recall block that [parseRecall] reads back.
     */
    fun buildNote(
        title: String,
        course: String,
        date: String,
        recall: List<RecallItem> = emptyList()
    ): String {
        val heading = clean(title).ifEmpty { "Untitled Cornell note" }
        val lines = ArrayList(
            listOf(
                "---",
                "cornell: true",
                "title: ${jsonString(heading)}",
                "course: ${jsonString(clean(course))}",
                "created: $date",
                "---",
                "",
                "# $heading",
                "",
                "```cornell-note",
                template(heading, course),
                "```"
            )
        )
        if (recall.any { clean(it.question).isNotEmpty() }) {
            lines += ""
            lines += encodeRecall(recall)
        }
        lines += ""
        return lines.joinToString("\n")
    }

    /** The Recall block, the shape ```` ```recall ```` with `Q:` and `A:` lines. */
    fun encodeRecall(items: List<RecallItem>): String {
        val lines = ArrayList<String>()
        lines += "```$RECALL_FENCE"
        items.take(MAX_RECALL).forEach { item ->
            val question = clean(item.question)
            if (question.isEmpty()) return@forEach
            lines += "Q: $question"
            lines += "A: ${clean(item.answer)}"
        }
        lines += "```"
        return lines.joinToString("\n")
    }

    /**
     * Reads the Recall block back. A note without the block returns no items and no
     * issue; a block line that cannot belong to an item is reported, not dropped.
     */
    fun parseRecall(note: String): RecallParsed {
        val lines = note.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val start = lines.indexOfFirst { it.trim().equals("```$RECALL_FENCE", ignoreCase = true) }
        if (start < 0) return RecallParsed(emptyList(), emptyList())
        val items = ArrayList<RecallItem>()
        val issues = ArrayList<String>()
        var question: String? = null
        var answer = ArrayList<String>()

        fun flush() {
            val current = question ?: return
            val cleanQuestion = clean(current)
            val cleanAnswer = clean(answer.joinToString(" "))
            if (cleanQuestion.isEmpty()) {
                question = null
                answer = ArrayList()
                return
            }
            if (cleanAnswer.isEmpty()) issues += "Item ${items.size + 1} has no answer."
            items += RecallItem(cleanQuestion, cleanAnswer)
            question = null
            answer = ArrayList()
        }

        for (index in start + 1 until lines.size) {
            val line = lines[index].trim()
            if (line.startsWith("```")) break
            if (line.isEmpty()) continue
            val q = Regex("^(?:Q|Question)\\s*:\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)
            if (q != null) {
                flush()
                question = q.groupValues[1]
                continue
            }
            val a = Regex("^(?:A|Answer)\\s*:\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)
            if (a != null) {
                if (question == null) {
                    issues += "An answer line came before its question."
                } else {
                    answer += a.groupValues[1]
                }
                continue
            }
            if (question == null) {
                issues += "Could not read \"${clean(line).take(60)}\". Use Q: and A: lines."
            } else if (answer.isEmpty()) {
                // An answer written over more than one line, before any A: line.
                answer += line
            } else {
                issues += "Could not read \"${clean(line).take(60)}\". Use Q: and A: lines."
            }
        }
        flush()
        return RecallParsed(items.take(MAX_RECALL), issues)
    }

    /** One item per line, `question | answer`, for the note editor. */
    fun parseRecallLines(text: String): List<RecallItem> = text
        .replace("\r\n", "\n")
        .split("\n")
        .mapNotNull { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@mapNotNull null
            val at = line.indexOf('|')
            if (at < 0) RecallItem(clean(line), "")
            else RecallItem(clean(line.substring(0, at)), clean(line.substring(at + 1)))
        }
        .filter { it.question.isNotEmpty() }
        .take(MAX_RECALL)

    /**
     * The Recall items as the Quick add text the existing import path already reads.
     * `Answer:` is spelled out, because a bare `A:` reads as a choice letter.
     */
    fun practiceText(items: List<RecallItem>, course: String, skill: String): String {
        val lines = ArrayList<String>()
        items.take(MAX_RECALL).forEach { item ->
            val question = clean(item.question)
            if (question.isEmpty()) return@forEach
            lines += "Q: $question"
            if (clean(item.answer).isNotEmpty()) lines += "Answer: ${clean(item.answer)}"
            if (clean(course).isNotEmpty()) lines += "Course: ${clean(course)}"
            if (clean(skill).isNotEmpty()) lines += "Skill: ${clean(skill)}"
            lines += ""
        }
        return lines.joinToString("\n").trimEnd()
    }

    /** Explicit `Key term:`, `Term:`, `Concept:`, `Definition:` and `See:` margin notes. */
    fun highlightTerms(margin: String): List<String> {
        val text = clean(margin)
        if (text.isEmpty()) return emptyList()
        val pattern = Regex("(?:^|[;,])\\s*(?:key\\s*term|term|concept|definition|see)\\s*:\\s*([^;,]+)", RegexOption.IGNORE_CASE)
        val seen = HashSet<String>()
        return pattern.findAll(text).mapNotNull { match ->
            val term = clean(match.groupValues[1]).replace(Regex("[.!?]+$"), "")
            if (term.length !in 2..80 || !seen.add(term.lowercase())) null else term
        }.toList()
    }

    private fun jsonString(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private class MutableRow {
        val cue = ArrayList<String>()
        val note = ArrayList<String>()
        val margin = ArrayList<String>()
    }
}
