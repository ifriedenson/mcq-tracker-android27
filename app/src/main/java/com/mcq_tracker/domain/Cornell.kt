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

    /** The plugin's Markdown note, with its YAML header and fenced block. */
    fun buildNote(title: String, course: String, date: String): String {
        val heading = clean(title).ifEmpty { "Untitled Cornell note" }
        return listOf(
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
            "```",
            ""
        ).joinToString("\n")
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
