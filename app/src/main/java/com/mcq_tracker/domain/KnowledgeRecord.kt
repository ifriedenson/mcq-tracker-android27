package com.mcq_tracker.domain

import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The local half of `knowledge-record.js`. Android has no vault, but it does
 * keep the bodies of service-export notes in `imported_notes`, so those bodies
 * can be indexed with the plugin's deterministic headings, definitions, bold
 * terms, formulas and cloze markers. A question is linked only by its stored
 * source path, source-note label or a 60% label-token match; nothing is
 * guessed into a concept that the note does not contain.
 */
object KnowledgeRecord {
    const val CONCEPT_LIMIT = 48
    const val COVERAGE_TARGET = 8
    const val KNOWN_ACCURACY = 0.8

    private val GENERIC_HEADINGS = setOf(
        "overview", "notes", "note", "summary", "introduction", "intro", "contents",
        "references", "links", "todo", "index", "misc", "other", "see also",
        "conclusion", "conclusions", "recap", "key takeaways", "takeaways", "question",
        "questions", "answer", "answers", "answer choices", "my notes", "explanation",
        "rationale", "source", "sources", "tags", "frontmatter", "outline"
    )

    private val STOPWORDS = setOf(
        "the", "a", "an", "and", "or", "but", "of", "to", "in", "on", "is", "are",
        "was", "were", "it", "this", "that", "these", "those", "for", "with", "as",
        "by", "at", "be", "from", "how", "what", "why", "when", "which", "into",
        "using", "use", "can", "does", "do", "if", "then", "than", "also", "not"
    )

    private val TAG_LABELS = mapOf(
        "careless" to "Careless slip",
        "content_gap" to "Content gap",
        "concept_gap" to "Concept gap",
        "misread" to "Misread the question",
        "guessed" to "Guessed",
        "time" to "Ran out of time",
        "sign_error" to "Sign error",
        "unit_error" to "Unit error",
        "setup_error" to "Setup error",
        "algebra_slip" to "Algebra slip",
        "wrong_formula" to "Wrong formula",
        "arithmetic_slip" to "Arithmetic slip"
    )

    data class Concept(
        val label: String,
        val kind: String,
        val note: String,
        val attempts: Int,
        val correct: Int,
        val incorrect: Int,
        val due: Boolean,
        val lastError: String,
        /** "note" for a service export, "question" for the note kept with a question. */
        val source: String = "note"
    )

    data class NoteRow(
        val path: String,
        val label: String,
        val total: Int,
        val known: Int,
        val tested: Int,
        val due: Int,
        val coverage: Double,
        val band: String
    )

    data class Misconception(
        val tag: String,
        val label: String,
        val count: Int,
        val notes: Int,
        val concepts: List<String>,
        val open: Boolean
    )

    data class Record(
        val notes: Int,
        val concepts: Int,
        val known: Int,
        val due: Int,
        val noteRows: List<NoteRow>,
        val misconceptions: List<Misconception>,
        val weak: List<Concept>
    ) {
        val hasConcepts: Boolean get() = concepts > 0
    }

    data class Extracted(val label: String, val kind: String)

    fun build(
        notes: List<ImportedNoteStore.Note>,
        questions: List<QuestionEntity>,
        today: String
    ): Record {
        val noteRows = ArrayList<NoteRow>()
        val all = ArrayList<Concept>()
        val misconceptionTags = HashMap<String, Int>()
        val misconceptionNotes = HashMap<String, MutableSet<String>>()
        val misconceptionConcepts = HashMap<String, MutableSet<String>>()
        val seenLabels = HashSet<String>()
        var totalConcepts = 0
        var known = 0
        var due = 0
        for (note in notes) {
            val extracted = extract(note.body, note.title, note.path)
            if (extracted.isEmpty()) continue
            totalConcepts += extracted.size
            val linked = questions.filter { question -> linked(question, note) }
            val concepts = extracted.map { item -> evidence(item, note.path, linked, today) }
            concepts.forEach { concept ->
                seenLabels += concept.label.lowercase()
                all += concept
                if (concept.attempts >= 2 && concept.correct.toDouble() / max(1, concept.attempts) >= KNOWN_ACCURACY) known++
                if (concept.due) due++
            }
            for (question in linked) {
                val tag = normalizeTag(question.lastErrorType)
                if (tag.isEmpty() || question.result != "incorrect") continue
                val count = runCatching {
                    History.parse(question.historyJson).count { row -> row.result == "incorrect" && normalizeTag(row.error) == tag }
                }.getOrDefault(0).coerceAtLeast(1)
                misconceptionTags[tag] = (misconceptionTags[tag] ?: 0) + count
                misconceptionNotes.getOrPut(tag) { mutableSetOf() }.add(note.path)
                val matched = matchLabel(concepts.map { it.label }, question) ?: concepts.firstOrNull()?.label
                if (matched != null) misconceptionConcepts.getOrPut(tag) { mutableSetOf() }.add(matched)
            }
            val rowKnown = concepts.count { it.attempts >= 2 && it.correct.toDouble() / max(1, it.attempts) >= KNOWN_ACCURACY }
            val rowTested = concepts.count { it.attempts > 0 }
            val rowDue = concepts.count { it.due }
            val coverage = (rowKnown.toDouble() / max(1, minOf(concepts.size, COVERAGE_TARGET))).coerceIn(0.0, 1.0)
            val band = when {
                rowKnown > 0 && coverage >= KNOWN_ACCURACY -> "strong"
                rowTested > 0 || rowKnown > 0 -> "developing"
                else -> "untried"
            }
            noteRows += NoteRow(note.path, note.title.ifBlank { noteLabel(note.path) }, concepts.size, rowKnown, rowTested, rowDue, coverage, band)
        }
        // The note text kept with an imported question, so the record also reaches
        // notes that were never imported as a service export. A label that a note
        // already produced is not added a second time.
        for (question in questions) {
            if (question.noteBody.isBlank()) continue
            val bodyPath = question.path.ifBlank { question.sourcePath }.ifBlank { question.id }
            for (item in extract(question.noteBody, question.officialId.ifBlank { question.id }, bodyPath)) {
                if (!seenLabels.add(item.label.lowercase())) continue
                totalConcepts += 1
                val concept = evidence(item, bodyPath, listOf(question), today, "question")
                all += concept
                if (concept.attempts >= 2 && concept.correct.toDouble() / max(1, concept.attempts) >= KNOWN_ACCURACY) known++
                if (concept.due) due++
            }
        }
        val misconceptions = misconceptionTags.map { (tag, count) ->
            val conceptLabels = misconceptionConcepts[tag].orEmpty().toList().take(3)
            Misconception(
                tag = tag,
                label = tagLabel(tag),
                count = count,
                notes = misconceptionNotes[tag].orEmpty().size,
                concepts = conceptLabels,
                open = true
            )
        }.sortedWith(compareByDescending<Misconception> { it.count }.thenBy { it.label.lowercase() })
        val weak = all.filter { it.attempts > 0 }
            .sortedWith(compareByDescending<Concept> { it.incorrect }.thenByDescending { it.attempts }.thenBy { it.label.lowercase() })
            .take(6)
        return Record(
            notes = noteRows.size,
            concepts = totalConcepts,
            known = known,
            due = due,
            noteRows = noteRows.sortedWith(compareBy<NoteRow> { it.band == "untried" }.thenBy { it.coverage }.thenBy { it.label.lowercase() }),
            misconceptions = misconceptions.take(6),
            weak = weak
        )
    }

    fun extract(body: String, title: String, path: String): List<Extracted> {
        val out = ArrayList<Extracted>()
        val seen = HashSet<String>()
        fun add(label: String, kind: String) {
            val clean = cleanLabel(label)
            if (clean.isEmpty()) return
            val key = clean.lowercase()
            if (seen.add(key)) out += Extracted(clean, kind)
        }
        var heading = ""
        for (raw in scrub(body)) {
            val line = raw.trim()
            val h1 = Regex("^#\\s+(.+?)\\s*#*$").find(line)
            if (h1 != null) {
                heading = cleanLabel(h1.groupValues[1])
                continue
            }
            val h = Regex("^#{2,5}\\s+(.+?)\\s*#*$").find(line)
            if (h != null) {
                heading = cleanLabel(h.groupValues[1])
                if (goodHeading(heading)) add(heading, "heading")
                continue
            }
            val boldDef = Regex("^\\s*(?:[-*]\\s+)?\\*\\*([^*]{2,80}?)\\*\\*\\s*[:\\u2013\\u2014-]\\s*(.{3,})$").find(line)
            if (boldDef != null) add(boldDef.groupValues[1], "definition")
            val verbDef = Regex("^(.{3,70}?)\\s+(?:refers to|means|is defined as|are defined as|denotes|stands for)\\s+(.{6,})$", RegexOption.IGNORE_CASE).find(line)
            if (verbDef != null && goodTerm(verbDef.groupValues[1])) add(verbDef.groupValues[1], "definition")
            for (match in Regex("\\*\\*([^*]{2,60})\\*\\*").findAll(line)) {
                if (goodTerm(match.groupValues[1])) add(match.groupValues[1], "term")
            }
            Regex("==([^=\\n]{2,100})==").find(line)?.let { add(it.groupValues[1], "card") }
            Regex("\\{\\{c\\d+::([^\\n]{2,100})(?:::[^\\n]*)?\\}\\}").find(line)?.let { add(it.groupValues[1], "card") }
            Regex("^\\s*([^:\\n]{3,100}?)::([^:\\n]{2,100})\\s*$").find(line)?.let {
                if (goodTerm(it.groupValues[1])) add(it.groupValues[1], "card")
            }
            // A display formula on its own line, or one inline formula per line.
            Regex("^\\s*\\$\\$?([^$\\n]{2,120})\\$\\$?\\s*$").find(line)?.let {
                // Subscript braces are LaTeX, not part of the name the reader sees.
                val formula = it.groupValues[1].trim().replace(Regex("[{}]"), "")
                if (formula.any { char -> char.isLetter() }) add(formula, "formula")
            }
        }
        if (out.isEmpty() && wordCount(cleanContext(body)) >= 25) add(title.ifBlank { noteLabel(path) }, "note")
        return out.take(CONCEPT_LIMIT)
    }

    private fun evidence(
        item: Extracted,
        notePath: String,
        questions: List<QuestionEntity>,
        today: String,
        source: String = "note"
    ): Concept {
        var attempts = 0
        var correct = 0
        var due = false
        var lastError = ""
        for (question in questions) {
            if (matchLabel(listOf(item.label), question) == null) continue
            attempts += question.attempts.coerceAtLeast(0)
            correct += question.correctCount.coerceIn(0, question.attempts.coerceAtLeast(0))
            if (question.nextReview.orEmpty().take(10).let { it.isNotEmpty() && it <= today }) due = true
            if (question.lastErrorType.isNotBlank()) lastError = normalizeTag(question.lastErrorType)
        }
        return Concept(
            label = item.label,
            kind = item.kind,
            note = notePath,
            attempts = attempts,
            correct = correct,
            incorrect = max(0, attempts - correct),
            due = due,
            lastError = lastError,
            source = source
        )
    }

    private fun linked(question: QuestionEntity, note: ImportedNoteStore.Note): Boolean {
        val path = normalizePath(question.sourcePath)
        if (path.isNotEmpty() && path == normalizePath(note.path)) return true
        val source = normalizePath(question.sourceNote)
        if (source.isNotEmpty() && (source == normalizePath(note.path) || source == normalizePath(note.title))) return true
        val base = normalizePath(note.path).substringAfterLast('/')
        return path.isNotEmpty() && path.substringAfterLast('/') == base
    }

    private fun matchLabel(labels: List<String>, question: QuestionEntity): String? {
        if (labels.isEmpty()) return null
        val haystack = tokens(listOf(question.sourceNote, question.skill, question.stem).joinToString(" "))
        if (haystack.isEmpty()) return null
        var best: String? = null
        var bestScore = 0.0
        for (label in labels) {
            val words = tokens(label)
            if (words.isEmpty()) continue
            val hits = words.count { it in haystack }
            val score = hits.toDouble() / words.size
            if (score > bestScore) {
                best = label
                bestScore = score
            }
        }
        return if (bestScore >= 0.6) best else null
    }

    private fun scrub(text: String): List<String> {
        val raw = text.replace("\r\n", "\n")
        val out = ArrayList<String>()
        var fenced = false
        var comment = false
        for (line in raw.split("\n")) {
            if (Regex("^\\s*```").containsMatchIn(line)) {
                fenced = !fenced
                continue
            }
            if (fenced) continue
            if (Regex("^\\s*<!--").containsMatchIn(line)) comment = true
            if (comment) {
                if (Regex("-->\\s*$").containsMatchIn(line)) comment = false
                continue
            }
            if (Regex("^\\s*\\|.*\\|\\s*$").containsMatchIn(line)) continue
            out += line
        }
        return out
    }

    fun cleanLabel(value: String): String = value
        .replace(Regex("!?\\[\\[([^\\]|]+)(?:\\|([^\\]]+))?]]")) { match -> match.groupValues[2].ifBlank { match.groupValues[1] } }
        .replace(Regex("[*_`~#]+"), "")
        .replace(Regex("\\s+"), " ")
        .replace(Regex("^[\\s:;,.!?\\u2013\\u2014-]+|[\\s:;,.!?\\u2013\\u2014-]+$"), "")
        .trim()

    private fun cleanContext(value: String): String = cleanLabel(
        value.replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("<[^>]+>"), " ")
    )

    private fun goodHeading(value: String): Boolean =
        value.length in 3..80 && wordCount(value) <= 12 && value.lowercase() !in GENERIC_HEADINGS && !Regex("^\\d+[.)]?$").matches(value)

    private fun goodTerm(value: String): Boolean {
        val text = cleanLabel(value)
        return text.length in 3..60 && wordCount(text) <= 6 &&
            text.lowercase() !in STOPWORDS && !Regex("^[\\d\\s.,%\\$+\\u00d7\\u00b7/()-]+$").matches(text)
    }

    private fun wordCount(value: String): Int = value.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    fun normalizeTag(value: String): String = value.trim().lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(40)

    /** Stable id for a miss tag, so the UI can show a translated label. */
    fun tagKey(tag: String): String = normalizeTag(tag).ifEmpty { "unnamed" }

    fun tagLabel(tag: String): String {
        val key = normalizeTag(tag)
        if (key.isEmpty()) return "Unnamed confusion"
        TAG_LABELS[key]?.let { return it }
        val words = key.replace('_', ' ')
        return words.replaceFirstChar { it.uppercase() }
    }

    fun noteLabel(path: String): String = normalizePath(path).substringAfterLast('/')
        .replace(Regex("\\.md$", RegexOption.IGNORE_CASE), "").ifBlank { "Untitled note" }

    private fun normalizePath(value: String): String =
        value.trim().replace('\\', '/').replace(Regex("^\\.?/"), "").trim()

    private fun tokens(value: String): List<String> = cleanLabel(value).lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 3 && it !in STOPWORDS }

    fun percent(value: Double): Int = (value * 100).roundToInt()
}
