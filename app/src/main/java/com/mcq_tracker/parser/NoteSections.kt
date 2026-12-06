package com.mcq_tracker.parser

import com.mcq_tracker.domain.Choice
import com.mcq_tracker.domain.Matching

/** The marked sections of a question note, under the plugin's heading aliases. */
data class Sections(
    val stimulus: String,
    val question: String,
    val hint: String,
    val choices: List<Choice>,
    val pairs: List<Pair<String, String>>,
    val answer: String,
    val notes: String,
    val body: String
)

/**
 * Port of the plugin's `parseSections` (`src/notes.js`): headings are matched
 * through aliases, choices are read from their lettered lines (wrapped lines
 * continue the previous choice), and matching pairs come from `## Pairs`.
 */
object NoteSections {
    val STIMULUS = listOf("stimulus", "passage", "source", "excerpt", "reading", "text", "figure")
    val QUESTION = listOf("question", "stem", "prompt")
    val HINT = listOf("hint", "clue")
    val CHOICES = listOf("answer choices", "choices", "options", "answers choices")
    val PAIRS = listOf("pairs", "match", "matching")
    val ANSWER = listOf("answer", "answer key", "correct answer", "answer and rationale", "solution")
    val NOTES = listOf("my notes", "notes")

    fun parse(text: String): Sections {
        val normalized = text.replace("\r\n", "\n")
            .replace(Regex("^---\\n[\\s\\S]*?\\n---\\n?"), "")
        val raw = LinkedHashMap<String, MutableList<String>>()
        var current: String? = null
        for (line in normalized.split("\n")) {
            val heading = Regex("^#{1,3}\\s+(.+?)\\s*#*\\s*$").find(line)
            if (heading != null) {
                current = heading.groupValues[1].lowercase().replace(Regex("[*_`]"), "").trim()
                raw.getOrPut(current) { ArrayList() }
                continue
            }
            if (current != null) raw.getValue(current).add(line)
        }
        val first = { names: List<String> ->
            var value = ""
            for (name in names) {
                val lines = raw[name]
                if (lines != null && lines.joinToString("\n").trim().isNotEmpty()) {
                    value = lines.joinToString("\n").trim()
                    break
                }
            }
            value
        }

        val choices = ArrayList<Choice>()
        for (line in first(CHOICES).split("\n")) {
            val match = Regex("^\\s*(?:[-*+]\\s*)?\\**\\(?([A-H])\\)?[.):]\\**\\s+(.*)$").find(line)
            if (match != null) {
                choices.add(Choice(match.groupValues[1], match.groupValues[2].trim()))
            } else if (choices.isNotEmpty() && Regex("^\\s{2,}\\S").containsMatchIn(line)) {
                val last = choices.removeAt(choices.size - 1)
                choices.add(last.copy(text = last.text + " " + line.trim()))
            }
        }

        return Sections(
            stimulus = tidyStimulus(first(STIMULUS)),
            question = first(QUESTION),
            hint = first(HINT),
            choices = choices,
            pairs = Matching.parsePairs(first(PAIRS)),
            answer = first(ANSWER),
            notes = first(NOTES),
            body = normalized
        )
    }

    /**
     * Hard-wrapped blockquotes (one line per paragraph) get re-joined into real
     * paragraphs, exactly as the plugin does.
     */
    fun tidyStimulus(text: String): String {
        val lines = text.split("\n")
        val nonEmpty = lines.filter { it.trim().isNotEmpty() }
        if (nonEmpty.isEmpty() || nonEmpty.any { !Regex("^\\s*>").containsMatchIn(it) }) return text
        val inner = lines.map { it.replace(Regex("^\\s*>\\s?"), "").trim() }
        val texts = inner.filter { it.isNotEmpty() }
        if (texts.size < 3) return text
        var separators = 0
        for (i in 1 until inner.size - 1) {
            if (inner[i].isEmpty() && inner[i - 1].isNotEmpty() && inner[i + 1].isNotEmpty()) separators++
        }
        if (separators < texts.size - 2) return text
        val maxLen = texts.maxOf { it.length }
        val paragraphs = ArrayList<String>()
        var last = ""
        for (t in texts) {
            val ended = Regex("[.!?:;\"”’)\\] *_]$").containsMatchIn(last) || last.startsWith("![[") || t.startsWith("![[")
            val lastShort = last.length < maxLen * 0.75
            if (paragraphs.isNotEmpty() && !(ended && lastShort)) {
                paragraphs[paragraphs.size - 1] = paragraphs.last() + " " + t
            } else {
                paragraphs.add(t)
            }
            last = t
        }
        return paragraphs.joinToString("\n>\n") { "> $it" }
    }
}
