package com.mcq_tracker.domain

/**
 * Row #35: an assignment note is a Markdown file whose tasks are checkbox lines.
 * The plugin reads and rewrites those notes in the vault; Android has no vault, so
 * the picked document is kept by URI and these two pure functions do the reading
 * and the single-line rewrite. Every other line of the note stays as the user wrote it.
 */
object AssignmentNotes {
    const val MAX_TASKS = 500

    /** `- [ ] Title`, `- [x] Title`, `* [X] Title` with optional indentation. */
    private val CHECKBOX = Regex("^(\\s*[-*+]\\s+\\[)([ xX])(]\\s*)(\\S.*)$")
    private val DUE_TAG = Regex("@due\\((\\d{4}-\\d{2}-\\d{2})\\)")
    private val DUE_DATE = Regex("(\\d{4}-\\d{2}-\\d{2})")
    private val TRAILING_TAG = Regex("\\s+#[^\\s#]+\\s*$")
    private val FM_COURSE = Regex("(?m)^course:\\s*[\"']?(.+?)[\"']?\\s*$")

    data class Task(val title: String, val done: Boolean, val due: String = "", val line: Int = -1)

    /** Every checkbox line in the note, in file order, with its due date when it has one. */
    fun parseTasks(text: String): List<Task> {
        val out = ArrayList<Task>()
        text.replace("\r\n", "\n").split("\n").forEachIndexed { index, line ->
            if (out.size >= MAX_TASKS) return@forEachIndexed
            val match = CHECKBOX.find(line) ?: return@forEachIndexed
            val title = titleOf(match.groupValues[4])
            if (title.isEmpty()) return@forEachIndexed
            out += Task(
                title = title,
                done = match.groupValues[2].trim().lowercase() == "x",
                due = dueOf(line),
                line = index
            )
        }
        return out
    }

    /** The note's `course:` property, or the first `course`-like frontmatter value. */
    fun noteCourse(text: String): String {
        val head = frontmatter(text) ?: return ""
        return FM_COURSE.find(head)?.groupValues?.get(1)?.trim().orEmpty()
    }

    /** The note's title property, used as a fallback label for the import. */
    fun noteTitle(text: String): String {
        val head = frontmatter(text) ?: return ""
        return Regex("(?m)^title:\\s*[\"']?(.+?)[\"']?\\s*$").find(head)?.groupValues?.get(1)?.trim().orEmpty()
    }

    /**
     * Flips one checkbox line: the first line whose title matches [title] becomes
     * [done], and every other byte of the note is returned unchanged. A note with no
     * matching line is not rewritten, so the caller keeps the local change only.
     */
    fun rewriteDone(original: String, title: String, done: Boolean): String? {
        val wanted = title.trim()
        if (wanted.isEmpty()) return null
        val lines = original.split("\n").toMutableList()
        for ((index, line) in lines.withIndex()) {
            val match = CHECKBOX.find(line) ?: continue
            if (!titleOf(match.groupValues[4]).equals(wanted, ignoreCase = true)) continue
            val box = match.groups[2] ?: continue
            val at = box.range.first
            val mark = if (done) "x" else " "
            lines[index] = line.substring(0, at) + mark + line.substring(at + 1)
            return lines.joinToString("\n")
        }
        return null
    }

    /** The task title with its due marker and trailing tags removed. */
    fun titleOf(raw: String): String {
        var value = raw.trim()
        value = value.replace("📅", " ").replace(DUE_TAG, " ").replace(DUE_DATE, " ")
        value = TRAILING_TAG.replace(value, "")
        return value.replace(Regex("\\s+"), " ").trim()
    }

    /** The date the line carries, from `@due(2026-01-02)` or a bare `2026-01-02`. */
    fun dueOf(line: String): String =
        DUE_TAG.find(line)?.groupValues?.get(1)
            ?: DUE_DATE.find(line)?.groupValues?.get(1)
            ?: ""

    private fun frontmatter(text: String): String? {
        val lines = text.replace("\r\n", "\n").split("\n")
        if (lines.firstOrNull()?.trim() != "---") return null
        val closing = (1 until lines.size).firstOrNull { lines[it].trim() == "---" } ?: return null
        return lines.subList(1, closing).joinToString("\n")
    }
}
