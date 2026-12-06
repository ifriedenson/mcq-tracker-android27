package com.mcq_tracker.parser

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.SourceRef

/** A parsed note: its properties, its marked sections and its raw body. */
data class ParsedNote(
    val frontmatter: Map<String, Any>,
    val sections: Sections,
    val body: String
) {
    fun text(key: String): String = when (val value = frontmatter[key]) {
        null -> ""
        is List<*> -> value.mapNotNull { it?.toString() }.joinToString(",")
        else -> value.toString()
    }

    fun list(key: String): List<String> = when (val value = frontmatter[key]) {
        null -> emptyList()
        is List<*> -> value.mapNotNull { it?.toString() }.filter { it.isNotBlank() }
        else -> listOf(value.toString()).filter { it.isNotBlank() }
    }

    fun has(key: String): Boolean = frontmatter.containsKey(key)

    fun officialId(): String = listOf("official_question_id", "source_question_id", "pdf_question_id", "original_id")
        .map { text(it).trim() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
}

/**
 * Port of the plugin's note reading (`src/notes.js`, `src/importer.js`).
 *
 * Reads what MCQ Tracker writes: frontmatter properties, `## Stimulus`,
 * `## Question`, `## Answer Choices`, `## Pairs`, `## Answer`, `## My Notes`,
 * and answer keys written as "Correct Answer: B", "Answers: A, C" or
 * "Correct Answer: False".
 */
object ObsidianParser {
    private val KEY_PATTERNS = listOf(
        Regex(
            "correct\\s+(?:answer|choice|option|response)\\s*(?:is|:|=|-|–|—)?\\s*[*_`(\\[]*\\s*(?:choice|option)?\\s*\\(?([A-Ha-h])\\b",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            "(?:^|\\n)[>\\s*_-]*answer(?:\\s+key)?\\s*[*_]*\\s*(?:is|:|=|-|–|—)\\s*[*_`(\\[]*\\s*(?:choice|option)?\\s*\\(?([A-Ha-h])\\b",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        ),
        Regex(
            "\\bthe\\s+(?:right|correct)\\s+(?:answer|choice)\\s+is\\s*[*_`(\\[]*\\(?([A-H])\\b"
        )
    )

    fun parseNote(markdown: String): ParsedNote {
        val text = markdown.replace("\r\n", "\n")
        val match = Regex("^---\\n([\\s\\S]*?)\\n---\\n?([\\s\\S]*)$").find(text)
        val frontmatter = if (match != null) YamlFrontmatter.parse(match.groupValues[1]) else emptyMap()
        val body = match?.groupValues?.get(2) ?: text
        return ParsedNote(frontmatter, NoteSections.parse(body), body)
    }

    /** Pull a letter answer out of free text ("Correct Answer: A", "**Answer:** B"). */
    fun answerFrom(text: String): String {
        for (pattern in KEY_PATTERNS) {
            for (match in pattern.findAll(text)) {
                val letter = match.groupValues[1]
                // Lowercase single letters are usually the word "a".
                if (letter == letter.uppercase()) return letter
            }
        }
        return ""
    }

    /** A select-all key written in the Answer section, such as "Answers: A, C". */
    fun answerSetFrom(text: String): String {
        val match = Regex(
            "(?:correct\\s+)?answers?\\s*(?:is|are|:|=|-|–|—)\\s*[*_`(]*\\s*([A-H](?:\\s*(?:,|/|&|\\band\\b)\\s*[A-H])+)",
            RegexOption.IGNORE_CASE
        ).find(text) ?: return ""
        return AnswerTypes.formatChoiceSet(AnswerTypes.parseChoiceSet(match.groupValues[1]))
    }

    /** A true/false key written in the Answer section. */
    fun answerTrueFalseFrom(text: String): String {
        val match = Regex(
            "(?:correct\\s+)?answer\\s*(?:is|:|=|-|–|—)\\s*[*_`(]*\\s*(true|false|t|f|yes|no)\\b",
            RegexOption.IGNORE_CASE
        ).find(text) ?: return ""
        return AnswerTypes.normalizeTrueFalse(match.groupValues[1])
    }

    /** Properties first (several common names), then the note's own answer section. */
    fun findAnswerKey(note: ParsedNote): String {
        for (key in listOf("answer", "correct_answer", "correct", "answer_key", "key")) {
            val raw = note.text(key).trim()
            if (raw.isEmpty()) continue
            // A set stays whole; the single-letter reader below would cut "A, C" to "A".
            if (AnswerTypes.parseChoiceSet(raw).size > 1) {
                return AnswerTypes.formatChoiceSet(AnswerTypes.parseChoiceSet(raw))
            }
            val match = Regex("^\\(?(?:choice\\s+|option\\s+)?([A-Ha-h])\\)?(?:[.):\\s]|$)", RegexOption.IGNORE_CASE)
                .find(raw)
            if (match != null && note.sections.choices.isNotEmpty()) return match.groupValues[1].uppercase()
            if (match != null && raw.length <= 3) return match.groupValues[1].uppercase()
            return raw
        }
        val set = answerSetFrom(note.sections.answer).ifEmpty { answerSetFrom(note.sections.body) }
        if (set.isNotEmpty()) return set
        val trueFalse = answerTrueFalseFrom(note.sections.answer).ifEmpty { answerTrueFalseFrom(note.sections.body) }
        if (trueFalse.isNotEmpty()) return trueFalse
        return answerFrom(note.sections.answer).ifEmpty { answerFrom(note.sections.body) }
    }

    /** The rationale text without the `[!answer]` callout marker. */
    fun rationale(answerText: String): String =
        answerText.split("\n")
            .map { it.replace(Regex("^>\\s?"), "") }
            .filter { !Regex("^\\[!answer\\]", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            .joinToString("\n")
            .trim()

    /** The mode that decides how the question is displayed and graded. */
    fun modeOf(note: ParsedNote): String = QuestionMode.infer(
        declared = note.text("question_type").ifEmpty { note.text("questionType") },
        key = findAnswerKey(note),
        choices = note.sections.choices,
        pairs = note.sections.pairs
    )

    fun parse(id: String, markdown: String): QuestionEntity {
        val note = parseNote(markdown)
        val key = findAnswerKey(note)
        val mode = modeOf(note)
        val accepted = note.list("accepted_answers") + note.list("accepted_variants")
        val answerUnit = if (note.has("answer_unit")) note.text("answer_unit") else note.text("units")
        val provenancePath = listOf("source_pdf", "source_document", "source_note", "source_file", "source_path")
            .map { note.text(it) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val sourcePage = note.text("source_page").ifEmpty { note.text("pdf_page") }.ifEmpty { note.text("page") }
        val sourceHeading = note.text("source_heading").ifEmpty { note.text("source_heading_text") }
        return QuestionEntity(
            id = id,
            officialId = note.officialId(),
            course = note.text("course"),
            test = note.text("test"),
            section = note.text("section"),
            domain = note.text("domain"),
            skill = note.text("skill"),
            unit = note.text("unit"),
            topic = note.text("topic"),
            subtopic = note.text("subtopic"),
            exam = note.text("exam"),
            tagsJson = Codec.pack(note.list("tags").map { listOf(it) }),
            difficulty = note.text("difficulty"),
            questionType = mode,
            declaredType = note.text("question_type").ifEmpty { note.text("questionType") },
            stimulusId = note.text("stimulus_id").ifEmpty { null },
            stimulus = note.sections.stimulus,
            stem = note.sections.question,
            hint = note.sections.hint,
            choicesJson = Codec.pack(note.sections.choices.map { listOf(it.letter, it.text) }),
            pairsJson = Codec.pack(note.sections.pairs.map { listOf(it.first, it.second) }),
            answer = key,
            acceptedAnswers = accepted.joinToString("|"),
            tolerance = note.text("tolerance").toDoubleOrNull(),
            toleranceType = note.text("tolerance_type").ifEmpty { note.text("toleranceType") },
            units = answerUnit,
            targetSeconds = (note.text("target_seconds").ifEmpty { note.text("targetSeconds") })
                .toDoubleOrNull()?.toInt()?.coerceAtLeast(0) ?: 0,
            sigFigs = note.text("sig_figs").toDoubleOrNull()?.toInt(),
            sigFigsMode = note.text("sig_figs_mode").ifEmpty { note.text("sigFigsMode") },
            explanation = rationale(note.sections.answer).ifEmpty { note.sections.notes },
            notes = note.sections.notes,
            dateAttempted = note.text("date attempted").take(10)
                .takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) },
            sourcePath = note.text("source_note"),
            sourceNote = note.text("source_note"),
            sourceLabel = SourceRef.label(provenancePath),
            sourceLink = note.text("source_link").ifBlank {
                SourceRef.link(provenancePath, sourcePage, sourceHeading)
            },
            origin = "import"
        )
    }
}
