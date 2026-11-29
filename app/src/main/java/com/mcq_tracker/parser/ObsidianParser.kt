package com.mcq_tracker.parser

import com.mcq_tracker.data.QuestionEntity

/**
 * Obsidian parity parser (no dependency — testable as pure Kotlin).
 * Reads what mcq-tracker reads:
 *  - frontmatter props: course, skill, domain, difficulty, question_type (+ tf/sata aliases),
 *    choices, answer, stimulus_id
 *  - `## Stimulus` (optional; stimulus_id borrow resolved at query time)
 *  - `## Answer` fallback line like `Correct Answer: B`
 * Normalises question_type to mcq|spr|true_false|select_all|fill_in|matching.
 */
object ObsidianParser {
    fun normalizeType(raw: String): String {
        val t = raw.trim().lowercase()
        return when {
            t in setOf("tf", "true/false", "true_false") -> "true_false"
            t in setOf("sata", "select-all-that-apply", "select_all") -> "select_all"
            t.startsWith("multiple choice") || t == "mcq" -> "mcq"
            t in setOf("spr", "numeric", "student-produced") -> "spr"
            t in setOf("fill_in", "fill-in", "fill in") -> "fill_in"
            t == "matching" -> "matching"
            t.isBlank() -> "mcq"
            else -> "mcq"
        }
    }

    fun parseFrontmatter(md: String): Map<String, String> {
        if (!md.startsWith("---")) return emptyMap()
        val end = md.indexOf("\n---", 3)
        if (end < 0) return emptyMap()
        val block = md.substring(3, end)
        val out = mutableMapOf<String, String>()
        for (line in block.lines()) {
            val i = line.indexOf(':')
            if (i > 0) {
                val k = line.substring(0, i).trim()
                var v = line.substring(i + 1).trim()
                if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                    v = v.substring(1, v.length - 1)
                }
                if (k.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    fun section(md: String, name: String): String {
        val needle = "## $name"
        val i = md.indexOf(needle)
        if (i < 0) return ""
        val start = i + needle.length
        val next = md.indexOf("\n## ", start)
        return md.substring(start, if (next < 0) md.length else next).trim()
    }

    fun answerFromSection(md: String): String {
        val ans = section(md, "Answer")
        if (ans.isBlank()) return ""
        val m = Regex("""(?im)correct\s+answer\s*:\s*([A-Za-z0-9]+)""").find(ans)
        if (m != null) return m.groupValues[1].uppercase()
        val first = ans.lines().firstOrNull()?.trim() ?: ""
        return if (first.length <= 4) first.uppercase() else ""
    }

    fun parse(id: String, md: String): QuestionEntity {
        val fm = parseFrontmatter(md)
        val answer = fm["answer"]?.ifBlank { null } ?: answerFromSection(md)
        val choicesRaw = fm["choices"] ?: ""
        val choices = if (choicesRaw.startsWith("[")) {
            choicesRaw.removePrefix("[").removeSuffix("]")
                .split(",").map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
        } else emptyList()
        return QuestionEntity(
            id = id,
            course = fm["course"] ?: "",
            skill = fm["skill"] ?: "",
            domain = fm["domain"] ?: "",
            difficulty = fm["difficulty"] ?: "",
            questionType = normalizeType(fm["question_type"] ?: fm["questionType"] ?: ""),
            stimulusId = fm["stimulus_id"],
            stimulus = section(md, "Stimulus"),
            stem = section(md, "Question").ifBlank { section(md, "Stem") },
            choicesJson = choices.joinToString("|"),
            answer = answer.uppercase(),
            explanation = section(md, "Explanation")
        )
    }
}
