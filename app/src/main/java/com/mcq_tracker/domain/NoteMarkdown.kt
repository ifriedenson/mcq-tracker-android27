package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.parser.ObsidianParser
import com.mcq_tracker.parser.ParsedNote

/**
 * The note text used by the local study bundle and the manual write-back
 * action. The plugin's bundle preserves the vault note byte for byte; Android
 * has no vault, so this writer rebuilds the same properties and headings from
 * the stored row. [parseQuestion] and [parseCard] are the inverse, which lets
 * a bundle round-trip the fields the app owns without a second format.
 */
object NoteMarkdown {
    fun question(question: QuestionEntity, path: String = ""): String {
        val lines = ArrayList<String>()
        lines += "---"
        lines += "question_id: ${yaml(question.id)}"
        if (question.officialId.isNotBlank()) lines += "official_question_id: ${yaml(question.officialId)}"
        if (question.course.isNotBlank()) lines += "course: ${yaml(question.course)}"
        if (question.test.isNotBlank()) lines += "test: ${yaml(question.test)}"
        if (question.section.isNotBlank()) lines += "section: ${yaml(question.section)}"
        if (question.domain.isNotBlank()) lines += "domain: ${yaml(question.domain)}"
        if (question.skill.isNotBlank()) lines += "skill: ${yaml(question.skill)}"
        if (question.unit.isNotBlank()) lines += "unit: ${yaml(question.unit)}"
        if (question.topic.isNotBlank()) lines += "topic: ${yaml(question.topic)}"
        if (question.subtopic.isNotBlank()) lines += "subtopic: ${yaml(question.subtopic)}"
        if (question.exam.isNotBlank()) lines += "exam: ${yaml(question.exam)}"
        if (question.tags.isNotEmpty()) lines += "tags: ${question.tags.joinToString(", ", "[", "]") { yaml(it) }}"
        if (question.difficulty.isNotBlank()) lines += "difficulty: ${yaml(question.difficulty)}"
        lines += "question_type: ${yaml(question.declaredType.ifBlank { question.questionType })}"
        if (question.stimulusId.orEmpty().isNotBlank()) lines += "stimulus_id: ${yaml(question.stimulusId.orEmpty())}"
        if (question.answer.isNotBlank()) lines += "answer: ${yaml(question.answer)}"
        if (question.acceptedAnswers.isNotBlank()) {
            lines += "accepted_answers:"
            for (value in question.acceptedAnswers.split("|").filter { it.isNotBlank() }) lines += "  - ${yaml(value)}"
        }
        if (question.tolerance != null) lines += "tolerance: ${question.tolerance}"
        if (question.toleranceType.isNotBlank()) lines += "tolerance_type: ${yaml(question.toleranceType)}"
        if (question.units.isNotBlank()) lines += "units: ${yaml(question.units)}"
        if (question.targetSeconds > 0) lines += "target_seconds: ${question.targetSeconds}"
        if (question.sigFigs != null) lines += "sig_figs: ${question.sigFigs}"
        if (question.sigFigsMode.isNotBlank()) lines += "sig_figs_mode: ${yaml(question.sigFigsMode)}"
        if (question.sourcePath.isNotBlank()) lines += "source_note: ${yaml(question.sourcePath)}"
        if (question.sourceLink.isNotBlank()) lines += "source_link: ${yaml(question.sourceLink)}"

        lines += "result: ${yaml(question.result)}"
        lines += "attempts: ${question.attempts}"
        lines += "correct_count: ${question.correctCount}"
        lines += "streak: ${question.streak}"
        lines += "next_review: ${yaml(question.nextReview.orEmpty())}"
        lines += "interval: ${question.intervalDays}"
        lines += "time_spent_total: ${question.timeSpentTotal}"
        lines += "last_answer: ${yaml(question.lastAnswer)}"
        lines += "last_confidence: ${yaml(question.lastConfidence?.toString().orEmpty())}"
        lines += "last_error_type: ${yaml(question.lastErrorType)}"
        lines += "skip_count: ${question.skipCount}"
        lines += "last_skipped: ${yaml(question.lastSkipped.orEmpty())}"
        lines += "date attempted: ${yaml(question.dateAttempted.orEmpty())}"
        lines += "first_attempted: ${yaml(question.firstAttempted.orEmpty())}"
        lines += "flagged: ${question.flagged}"
        lines += "needs_fixing: ${question.needsFixing}"
        lines += "study_status: ${yaml(question.studyStatus)}"
        lines += "known_days: ${question.knownDays}"
        lines += "known_until: ${yaml(question.knownUntil.orEmpty())}"
        lines += "excluded_on: ${yaml(question.excludedOn.orEmpty())}"
        lines += "excluded_reason: ${yaml(question.excludedReason)}"
        lines += "suspended_on: ${yaml(question.suspendedOn.orEmpty())}"
        lines += "buried_until: ${yaml(question.buriedUntil.orEmpty())}"
        if (question.historyJson.isNotBlank()) {
            lines += "history:"
            for (row in question.historyJson.split("\n").filter { it.isNotBlank() }) lines += "  - ${yaml(row)}"
        } else {
            lines += "history: []"
        }
        lines += "---"
        lines += ""
        if (question.stimulus.isNotBlank()) {
            lines += "## Stimulus"
            lines += ""
            for (row in question.stimulus.split("\n")) lines += if (row.isBlank()) ">" else "> $row"
            lines += ""
        }
        if (question.hint.isNotBlank()) {
            lines += "## Hint"
            lines += ""
            lines += question.hint
            lines += ""
        }
        lines += "## Question"
        lines += ""
        lines += question.stem
        lines += ""
        if (question.pairs.isNotEmpty()) {
            lines += "## Pairs"
            lines += ""
            for (pair in question.pairs) lines += "- ${pair.first} :: ${pair.second}"
            lines += ""
        } else if (question.choices.isNotEmpty()) {
            lines += "## Answer Choices"
            lines += ""
            for (choice in question.choices) lines += "- ${choice.letter}. ${choice.text}"
            lines += ""
        }
        lines += "## Answer"
        lines += ""
        lines += "> [!answer]- Reveal answer"
        if (question.answer.isNotBlank()) {
            lines += "> **Correct Answer: ${question.answer}**"
        } else {
            lines += "> **Answer:**"
        }
        lines += ">"
        if (question.explanation.isNotBlank()) {
            for (row in question.explanation.split("\n")) lines += if (row.isBlank()) ">" else "> $row"
        }
        lines += ""
        lines += "## My Notes"
        lines += ""
        if (question.notes.isNotBlank()) lines += question.notes
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    /**
     * The properties the plugin rewrites on every attempt (`src/notes.js`
     * frontmatter writes). Content the user typed is never touched.
     */
    private val TRACKING_KEYS = listOf(
        "result", "attempts", "correct_count", "streak", "next_review", "interval",
        "time_spent_total", "last_answer", "last_confidence", "last_error_type", "skip_count",
        "last_skipped", "date attempted", "first_attempted", "flagged", "needs_fixing",
        "study_status", "known_days", "known_until", "excluded_on", "excluded_reason",
        "suspended_on", "buried_until", "history"
    )

    /**
     * Write-back into a kept source note: the tracked properties are replaced in
     * the note's own frontmatter and every other line stays as the user wrote it.
     * A note without frontmatter gets a block with only the tracked properties.
     * The original text is never thrown away.
     */
    fun writeBack(original: String, question: QuestionEntity): String {
        val text = original.replace("\r\n", "\n")
        val tracking = trackingLines(question)
        val lines = text.split("\n")
        val closing = if (lines.firstOrNull()?.trim() == "---") {
            (1 until lines.size).firstOrNull { lines[it].trim() == "---" }
        } else null
        if (closing == null) {
            val prefix = listOf("---") + tracking + listOf("---", "")
            return (prefix + lines).joinToString("\n")
        }
        val head = lines.subList(1, closing)
        val kept = ArrayList<String>()
        var index = 0
        while (index < head.size) {
            val line = head[index]
            val key = if (line.contains(":")) line.substringBefore(":").trim() else ""
            if (key in TRACKING_KEYS) {
                index++
                // Drop the block-list children of a stored key, such as `history:`.
                while (index < head.size && (head[index].startsWith("  - ") || head[index].startsWith("- ") || head[index].startsWith("  "))) index++
                continue
            }
            kept += line
            index++
        }
        val out = ArrayList<String>()
        out += "---"
        out += kept
        out += tracking
        out += "---"
        out += lines.subList(closing + 1, lines.size)
        return out.joinToString("\n")
    }

    private fun trackingLines(question: QuestionEntity): List<String> {
        val lines = ArrayList<String>()
        lines += "result: ${yaml(question.result)}"
        lines += "attempts: ${question.attempts}"
        lines += "correct_count: ${question.correctCount}"
        lines += "streak: ${question.streak}"
        lines += "next_review: ${yaml(question.nextReview.orEmpty())}"
        lines += "interval: ${question.intervalDays}"
        lines += "time_spent_total: ${question.timeSpentTotal}"
        lines += "last_answer: ${yaml(question.lastAnswer)}"
        lines += "last_confidence: ${yaml(question.lastConfidence?.toString().orEmpty())}"
        lines += "last_error_type: ${yaml(question.lastErrorType)}"
        lines += "skip_count: ${question.skipCount}"
        lines += "last_skipped: ${yaml(question.lastSkipped.orEmpty())}"
        lines += "date attempted: ${yaml(question.dateAttempted.orEmpty())}"
        lines += "first_attempted: ${yaml(question.firstAttempted.orEmpty())}"
        lines += "flagged: ${question.flagged}"
        lines += "needs_fixing: ${question.needsFixing}"
        lines += "study_status: ${yaml(question.studyStatus)}"
        lines += "known_days: ${question.knownDays}"
        lines += "known_until: ${yaml(question.knownUntil.orEmpty())}"
        lines += "excluded_on: ${yaml(question.excludedOn.orEmpty())}"
        lines += "excluded_reason: ${yaml(question.excludedReason)}"
        lines += "suspended_on: ${yaml(question.suspendedOn.orEmpty())}"
        lines += "buried_until: ${yaml(question.buriedUntil.orEmpty())}"
        if (question.historyJson.isNotBlank()) {
            lines += "history:"
            for (row in question.historyJson.split("\n").filter { it.isNotBlank() }) lines += "  - ${yaml(row)}"
        } else {
            lines += "history: []"
        }
        return lines
    }

    fun card(card: Flashcards.Card): String {
        val lines = ArrayList<String>()
        lines += "---"
        lines += "card_id: ${yaml(card.id)}"
        lines += "item_type: ${if (card.isVocab) "vocab" else "card"}"
        lines += "deck: ${yaml(card.deck)}"
        if (card.course.isNotBlank()) lines += "course: ${yaml(card.course)}"
        if (card.cardType != "basic" && !card.isVocab) lines += "card_type: ${card.cardType}"
        if (card.sourceNote.isNotBlank()) lines += "source_note: ${yaml(card.sourceNote)}"
        if (card.sourcePath.isNotBlank()) lines += "source_path: ${yaml(card.sourcePath)}"
        if (card.sourceQuestionId.isNotBlank()) lines += "source_question_id: ${yaml(card.sourceQuestionId)}"
        if (card.acceptedVariants.isNotEmpty()) {
            lines += "accepted_variants:"
            for (value in card.acceptedVariants) lines += "  - ${yaml(value)}"
        }
        if (card.answerMode.isNotBlank()) lines += "answer_mode: ${yaml(card.answerMode)}"
        if (card.gradingStrictness.isNotBlank()) lines += "grading_strictness: ${yaml(card.gradingStrictness)}"
        if (card.scheduler.isNotBlank()) lines += "scheduler: ${yaml(card.scheduler)}"
        if (card.tags.isNotEmpty()) lines += "tags: ${card.tags.joinToString(", ", "[", "]") { yaml(it) }}"
        if (card.image.isNotBlank()) lines += "image: ${yaml(card.image)}"
        if (card.cardType == "image-occlusion") {
            lines += "mask_x: ${card.maskX}"
            lines += "mask_y: ${card.maskY}"
            lines += "mask_w: ${card.maskW}"
            lines += "mask_h: ${card.maskH}"
            if (card.maskLabel.isNotBlank()) lines += "mask_label: ${yaml(card.maskLabel)}"
        }
        lines += "attempts: ${card.attempts}"
        lines += "correct_count: ${card.correctCount}"
        lines += "streak: ${card.streak}"
        lines += "next_review: ${yaml(card.nextReview)}"
        lines += "next_review_at: ${yaml(card.nextReviewAt)}"
        lines += "interval: ${card.intervalDays}"
        lines += "study_status: ${yaml(card.studyStatus)}"
        if (card.sm2.isNotBlank()) lines += "sm2: ${yaml(card.sm2)}"
        if (card.fsrs.isNotBlank()) lines += "srs: ${yaml(card.fsrs)}"
        if (card.historyJson.isNotBlank() && card.historyJson != "[]") {
            lines += "history:"
            for (row in card.historyJson.split("\n").filter { it.isNotBlank() }) lines += "  - ${yaml(row)}"
        } else {
            lines += "history: []"
        }
        lines += "---"
        lines += ""
        if (card.isVocab) {
            lines += "## Term"
            lines += ""
            lines += card.front
            lines += ""
            lines += "## Definition"
            lines += ""
            lines += card.back
        } else {
            lines += "## Front"
            lines += ""
            lines += card.displayFront
            lines += ""
            lines += "## Back"
            lines += ""
            lines += card.displayBack
        }
        if (card.example.isNotBlank()) {
            lines += ""
            lines += "## Example"
            lines += ""
            lines += card.example
        }
        if (card.notes.isNotBlank()) {
            lines += ""
            lines += "## Notes"
            lines += ""
            lines += card.notes
        }
        if (card.image.isNotBlank() && card.cardType == "image-occlusion") {
            lines += ""
            lines += "## Image"
            lines += ""
            lines += "![[${card.image}]]"
        }
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    fun parseQuestion(path: String, text: String): QuestionEntity? {
        val note = ObsidianParser.parseNote(text)
        if (!note.has("question_id") && note.sections.question.isBlank()) return null
        val id = path.substringAfterLast('/').substringAfterLast('\\')
            .removeSuffix(".md").removeSuffix(".markdown").trim()
        if (id.isBlank()) return null
        val base = ObsidianParser.parse(id, text).copy(path = path)
        return base.copy(
            attempts = int(note, "attempts"),
            correctCount = int(note, "correct_count"),
            streak = int(note, "streak"),
            nextReview = textOrNull(note, "next_review"),
            intervalDays = int(note, "interval"),
            timeSpentTotal = int(note, "time_spent_total"),
            lastAnswer = note.text("last_answer"),
            lastConfidence = intOrNull(note, "last_confidence"),
            lastErrorType = note.text("last_error_type"),
            skipCount = int(note, "skip_count"),
            lastSkipped = textOrNull(note, "last_skipped"),
            dateAttempted = textOrNull(note, "date attempted"),
            result = note.text("result"),
            flagged = bool(note, "flagged"),
            needsFixing = bool(note, "needs_fixing"),
            studyStatus = note.text("study_status").ifBlank { "active" },
            knownDays = int(note, "known_days"),
            knownUntil = textOrNull(note, "known_until"),
            excludedOn = textOrNull(note, "excluded_on"),
            excludedReason = note.text("excluded_reason"),
            suspendedOn = textOrNull(note, "suspended_on"),
            buriedUntil = textOrNull(note, "buried_until"),
            historyJson = note.list("history").joinToString("\n"),
            firstAttempted = textOrNull(note, "first_attempted"),
            sourcePath = note.text("source_note"),
            sourceNote = note.text("source_note"),
            origin = "import"
        )
    }

    fun parseCard(path: String, text: String): Flashcards.Card? {
        val note = ObsidianParser.parseNote(text)
        val body = note.body
        val kind = if (note.text("item_type").lowercase() == "vocab" || note.text("type").lowercase() == "vocab") "vocab" else "card"
        val id = note.text("card_id").trim().ifEmpty {
            path.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".md").trim()
        }
        if (id.isBlank()) return null
        val type = Flashcards.normalizeCardType(note.text("card_type"), kind)
        val front = section(body, listOf("front", "prompt", "question", "term"))
        val back = section(body, if (kind == "vocab") listOf("definition", "meaning", "back", "answer") else listOf("back", "answer", "definition", "explanation"))
        if (front.isBlank() || back.isBlank()) return null
        val image = note.text("image").ifBlank {
            Regex("!\\[\\[(.+?)]]").find(section(body, listOf("image", "diagram")))?.groupValues?.get(1).orEmpty()
        }
        return Flashcards.normalizeCard(
            Flashcards.Card(
                id = id,
                title = note.text("title").ifBlank { Flashcards.slugify(if (type == "image-occlusion") back else front, if (kind == "vocab") "Vocabulary" else "Card") },
                deck = note.text("deck").ifBlank { "Unsorted" },
                course = note.text("course"),
                kind = kind,
                cardType = type,
                front = front,
                back = back,
                rawFront = if (type == "cloze") front else "",
                rawBack = if (type == "cloze") back else "",
                example = section(body, listOf("example", "example sentence", "usage")),
                partOfSpeech = note.text("part_of_speech"),
                language = note.text("language"),
                notes = section(body, listOf("notes")),
                image = image,
                maskX = note.text("mask_x").toDoubleOrNull() ?: 0.0,
                maskY = note.text("mask_y").toDoubleOrNull() ?: 0.0,
                maskW = note.text("mask_w").toDoubleOrNull() ?: 100.0,
                maskH = note.text("mask_h").toDoubleOrNull() ?: 100.0,
                maskLabel = note.text("mask_label"),
                acceptedVariants = note.list("accepted_variants"),
                answerMode = note.text("answer_mode"),
                gradingStrictness = note.text("grading_strictness"),
                scheduler = note.text("scheduler"),
                tags = note.list("tags"),
                sourceNote = note.text("source_note"),
                sourcePath = note.text("source_path"),
                sourceQuestionId = note.text("source_question_id"),
                studyStatus = note.text("study_status").ifBlank { "active" },
                attempts = int(note, "attempts"),
                correctCount = int(note, "correct_count"),
                streak = int(note, "streak"),
                nextReview = note.text("next_review"),
                nextReviewAt = note.text("next_review_at"),
                intervalDays = int(note, "interval"),
                sm2 = note.text("sm2"),
                fsrs = note.text("srs"),
                historyJson = note.list("history").joinToString("\n").ifBlank { "[]" },
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun yaml(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""

    private fun int(note: ParsedNote, key: String): Int = note.text(key).toDoubleOrNull()?.toInt()?.coerceAtLeast(0) ?: 0

    private fun intOrNull(note: ParsedNote, key: String): Int? = note.text(key).toDoubleOrNull()?.toInt()

    private fun bool(note: ParsedNote, key: String): Boolean = note.text(key).trim().lowercase() in setOf("true", "1", "yes")

    private fun textOrNull(note: ParsedNote, key: String): String? = note.text(key).trim().ifBlank { null }

    /** Read one heading section from the body, with the plugin's heading aliases. */
    private fun section(body: String, names: List<String>): String {
        val wanted = names.toSet()
        val lines = body.replace("\r\n", "\n").split("\n")
        val out = ArrayList<String>()
        var current = ""
        for (line in lines) {
            val match = Regex("^#{1,3}\\s+(.+?)\\s*#*\\s*$").find(line)
            if (match != null) {
                current = match.groupValues[1].lowercase().replace(Regex("[*_`]"), "").trim()
                continue
            }
            if (current in wanted) out += line
        }
        return out.joinToString("\n").trim()
    }

}
