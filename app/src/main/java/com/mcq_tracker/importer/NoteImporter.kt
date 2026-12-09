package com.mcq_tracker.importer

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.CardFormats
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.parser.ObsidianParser
import com.mcq_tracker.parser.ParsedNote

/**
 * Turns a folder of notes into question rows.
 *
 * Parity comes from the plugin's importer rules: a note counts as a question
 * when it declares a question type, carries choices and an answer, or has both
 * a question heading and a choices heading. Notes that are not questions are
 * skipped silently; notes that are questions but cannot be graded are imported
 * with an issue, exactly as the plugin flags them.
 */
object NoteImporter {
    /**
     * One source note. [uri] is the document URI the app keeps, so a later
     * write-back can update the same file in place; pasted text and the bundled
     * samples have none.
     */
    data class Entry(val path: String, val text: String, val uri: String = "")

    data class Issue(val path: String, val reasons: List<String>)

    /** A card block that produced no card, with the note it came from and a stable code. */
    data class CardIssue(val path: String, val block: Int, val tag: String, val code: String)

    data class Result(
        val questions: List<QuestionEntity>,
        val notes: List<NoteReviewEntity>,
        val issues: List<Issue>,
        val duplicates: List<Issue>,
        val skipped: List<String>,
        val cards: List<Flashcards.Card> = emptyList(),
        val cardIssues: List<CardIssue> = emptyList()
    ) {
        val imported: Int get() = questions.size
    }

    fun idForPath(path: String): String =
        path.substringAfterLast('/')
            .substringAfterLast('\\')
            .removeSuffix(".md")
            .removeSuffix(".markdown")
            .trim()

    fun looksLikeQuestion(note: ParsedNote): Boolean {
        val declared = note.text("question_type").lowercase()
        if (Regex("mcq|multiple|true.?false|select.?all|sata|^tf$|match|pair|fill|spr|numeric").containsMatchIn(declared)) return true
        if (note.has("choices") && note.has("answer")) return true
        return note.sections.question.isNotBlank() && note.sections.choices.isNotEmpty()
    }

    /** What makes a question row hard to use, in the plugin's wording. */
    fun issuesFor(note: ParsedNote): List<String> {
        val out = ArrayList<String>()
        val key = ObsidianParser.findAnswerKey(note)
        val isMatching = Regex("match|pair", RegexOption.IGNORE_CASE)
            .containsMatchIn(note.text("question_type")) && note.sections.pairs.isNotEmpty()
        if (key.isBlank() && !isMatching && modelAnswer(note).isEmpty()) out.add("No answer")
        if (Regex("^[A-Ha-h]$").matches(key.trim()) && note.sections.choices.isEmpty()) out.add("No answer choices")
        return out
    }

    /** A free-response note has a model response, not a single key; the plugin treats that as answered. */
    private fun modelAnswer(note: ParsedNote): String =
        note.sections.answer
            .replace(Regex("^\\s*>\\s?\\[!answer\\][^\\n]*", RegexOption.MULTILINE), "")
            .replace(Regex("^\\s*>\\s?", RegexOption.MULTILINE), "")
            .trim()

    fun import(entries: List<Entry>): Result {
        val questions = ArrayList<QuestionEntity>()
        val issues = ArrayList<Issue>()
        val duplicates = ArrayList<Issue>()
        val skipped = ArrayList<String>()
        val notes = ArrayList<NoteReviewEntity>()
        val cards = ArrayList<Flashcards.Card>()
        val cardIssues = ArrayList<CardIssue>()
        val seen = HashSet<String>()
        val byId = HashMap<String, Int>()

        for (entry in entries) {
            val id = idForPath(entry.path)
            if (id.isBlank()) {
                skipped.add(entry.path)
                continue
            }
            // A card note is not a question note, so the fences are read first and
            // every block stands on its own: one bad block never hides the next one.
            val fenced = CardFormats.noteCards(entry.text, entry.path, id)
            cards += fenced.cards
            fenced.issues.forEach { issue ->
                cardIssues += CardIssue(entry.path, issue.block, issue.tag, issue.code)
            }
            NoteReviewParser.parse(entry.path, entry.text)?.let { notes.add(it) }
            val note = ObsidianParser.parseNote(entry.text)
            if (!looksLikeQuestion(note)) {
                skipped.add(entry.path)
                continue
            }
            if (!seen.add(id)) {
                duplicates.add(Issue(entry.path, listOf("Duplicate id $id")))
                continue
            }
            val entity = ObsidianParser.parse(id, entry.text).copy(path = entry.path, sourceUri = entry.uri.trim())
            val noteIssues = issuesFor(note)
            if (noteIssues.isNotEmpty()) issues.add(Issue(entry.path, noteIssues))
            byId[id] = questions.size
            questions.add(entity)
        }

        // A stimulus_id borrows the passage from another note with that id.
        val official = HashMap<String, QuestionEntity>()
        for (q in questions) {
            if (q.officialId.isNotBlank() && !official.containsKey(q.officialId)) official[q.officialId] = q
        }
        for (i in questions.indices) {
            val q = questions[i]
            if (q.stimulus.isNotBlank()) continue
            val stimulusId = q.stimulusId ?: continue
            val source = byId[stimulusId]?.let { questions[it] } ?: official[stimulusId] ?: continue
            if (source.stimulus.isNotBlank()) questions[i] = q.copy(stimulus = source.stimulus)
        }

        return Result(
            questions = questions,
            notes = notes,
            issues = issues,
            duplicates = duplicates,
            skipped = skipped,
            cards = cards,
            cardIssues = cardIssues
        )
    }
}
