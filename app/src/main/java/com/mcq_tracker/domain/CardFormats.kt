package com.mcq_tracker.domain

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local ports of `cards-import.js`, `card-archive.js`, `plain-cards.js` and
 * `sfc-cards.js` that can be represented by Android's Room cards. Formats that
 * need a vault, a binary APKG reader or a PDF text engine are named by the
 * caller instead of being approximated here.
 */
object CardFormats {
    const val MAX_ARCHIVE_CARDS = 5000
    const val MAX_ARCHIVE_TEXT = 400000
    const val ARCHIVE_SCHEMA = 1

    val IMPORT_FORMATS = listOf(
        "spaced", "anki", "quizlet", "csv", "mdtable", "plain", "sfc",
        "gift", "moodle", "json", "zip", "archive"
    )
    val EXPORT_FORMATS = listOf("quizlet", "anki", "csv", "mdtable", "gift", "moodle", "mochi", "archive")

    /** The one sentence the APKG route always answers with; there is no reader for it. */
    const val APKG_BOUNDARY =
        "An APKG file is a SQLite database inside a ZIP, and this app has no SQLite reader for imports. Export an Anki text file instead."

    const val MAX_ZIP_ENTRIES = 400
    const val MAX_ZIP_ENTRY_CHARS = 400000

    data class Parsed(
        val cards: List<Flashcards.Card>,
        val skipped: Int = 0,
        val errors: List<String> = emptyList(),
        val source: String = "",
        val format: String = ""
    )

    data class ArchiveEntry(val path: String, val deck: String, val course: String, val text: String)
    data class Archive(val schema: Int, val exportedAt: String, val cards: List<ArchiveEntry>, val issues: List<String> = emptyList())
    data class ArchivePlan(
        val create: List<ArchiveEntry>,
        val update: List<ArchiveEntry>,
        val skip: List<ArchiveEntry>,
        val invalid: List<String>
    ) {
        val cardsToSave: List<ArchiveEntry> get() = create + update
    }

    private data class SfcCard(
        val type: String,
        val front: String,
        val back: String,
        val cloze: String,
        val prompt: String,
        val problem: String,
        val answer: String,
        val why: String,
        val source: String,
        val model: String,
        val criteria: List<String>,
        val steps: List<String>,
        val choices: List<Pair<String, String>>,
        val valid: Boolean,
        val issues: List<String>
    )

    fun detect(text: String, source: String = ""): String {
        val body = text.replace("\r\n", "\n")
        when {
            Regex("```\\s*sfc-cards", RegexOption.IGNORE_CASE).containsMatchIn(body) -> return "sfc"
            body.trimStart().startsWith("\u007b") && body.contains("\"cards\"") -> return "archive"
            Regex("(?m)^#separator:").containsMatchIn(body) -> return "anki"
            body.contains("#flashcards", ignoreCase = true) -> return "spaced"
            body.lines().zipWithNext().any { (line, next) -> line.contains("|") && markdownSeparator(next) } -> return "mdtable"
            body.lines().firstOrNull { it.isNotBlank() }?.contains("\t") == true -> return "quizlet"
            body.lines().firstOrNull { it.isNotBlank() }?.contains(",") == true -> return "csv"
            else -> return "plain"
        }
    }

    /** Maps one of the plugin's card errors to a stable code for the UI. */
    fun codeFor(message: String): String = when {
        message.startsWith("Unsupported card format") -> "format"
        message.startsWith("Only the first") -> "archive_limit"
        message.startsWith("That is not JSON") -> "json"
        message.startsWith("The archive needs a cards array") -> "cards_array"
        message.startsWith("Unsupported archive schema") -> "schema"
        message.startsWith("Skipped an archive entry without a safe") -> "path"
        message.contains("no note text") -> "no_text"
        message.contains("separator") || message.contains("cloze~~ marker") -> "separator"
        message.contains("plain card needs both") -> "plain"
        message.contains("needs a prompt and an answer") -> "prompt_answer"
        message.contains("Add a Type") -> "type"
        message.contains("Add a Front") -> "front"
        message.contains("Add a Back") -> "back"
        message.contains("Cloze cards need a Text") -> "cloze_text"
        message.contains("Cloze cards need at least one") -> "cloze_blank"
        message.contains("Essay cards need a Prompt") -> "essay_prompt"
        message.contains("Essay cards need at least one") -> "essay_criterion"
        message.contains("Worked solutions need a Problem") -> "worked_problem"
        message.contains("Worked solutions need at least one") -> "worked_step"
        message.contains("Sprint cards need a Question") -> "sprint_question"
        message.contains("Sprint cards need at least two") -> "sprint_choices"
        message.contains("Sprint answers need the letter") -> "sprint_answer"
        message.contains("Source cards need a Prompt") -> "source_prompt"
        message.contains("Source cards need an Answer") -> "source_answer"
        else -> ""
    }

    /** The value an error sentence carries: the card number or the format name. */
    fun valueFor(message: String): String = when {
        message.startsWith("Unsupported card format: ") ->
            message.removePrefix("Unsupported card format: ").removeSuffix(".").trim()
        message.startsWith("Card ") && message.contains(": ") ->
            message.removePrefix("Card ").substringBefore(":").trim()
        else -> ""
    }

    fun parse(format: String, text: String, source: String = "Pasted cards", deck: String = "Imported", today: String = LocalDate.now().toString()): Parsed {
        val kind = format.trim().lowercase()
        return when (kind) {
            "archive" -> parseArchiveCards(text, source, today)
            "spaced" -> parseSpaced(text, source, deck, today)
            "anki" -> parseAnki(text, source, deck, today)
            "quizlet" -> parseQuizlet(text, source, deck, today)
            "csv" -> parseCsv(text, source, deck, today, "csv")
            "mdtable" -> parseCsv(text, source, deck, today, "mdtable")
            "plain" -> parsePlain(text, source, deck, today)
            "sfc" -> parseSfc(text, source, deck, today)
            "gift" -> parseGift(text, source, deck, today)
            "moodle" -> parseMoodle(text, source, deck, today)
            "json" -> parseJsonCards(text, source, deck, today)
            "zip" -> parseZip(text, source, deck, today)
            else -> Parsed(emptyList(), 0, listOf("Unsupported card format: ${format.ifBlank { "none" }}."), source, kind)
        }
    }

    fun export(format: String, cards: List<Flashcards.Card>, today: String = LocalDate.now().toString()): String =
        when (format.trim().lowercase()) {
            "quizlet" -> cards.mapNotNull { card ->
                val front = oneLine(card.displayFront)
                val back = oneLine(card.displayBack)
                if (front.isBlank() || back.isBlank()) null else "$front\t$back"
            }.joinToString("\n").let { if (it.isBlank()) "" else it + "\n" }
            "anki" -> cardsToAnki(cards)
            "csv" -> cardsToCsv(cards)
            "mdtable" -> cardsToTable(cards)
            "gift" -> cardsToGift(cards)
            "moodle" -> cardsToMoodle(cards)
            "mochi" -> cardsToMochi(cards)
            "archive" -> archiveJson(buildArchive(cards, today))
            else -> ""
        }

    fun buildArchive(cards: List<Flashcards.Card>, date: String = LocalDate.now().toString()): Archive {
        val entries = cards.take(MAX_ARCHIVE_CARDS).mapNotNull { card ->
            val text = NoteMarkdown.card(card).take(MAX_ARCHIVE_TEXT)
            val path = safeArchivePath(card.sourcePath.ifBlank {
                "Cards/${Flashcards.slugify(card.title.ifBlank { card.id }, "Card")}.md"
            }) ?: return@mapNotNull null
            ArchiveEntry(path, card.deck, card.course, text)
        }.sortedBy { it.path }
        val issues = if (cards.size > MAX_ARCHIVE_CARDS) listOf("Only the first $MAX_ARCHIVE_CARDS cards are archived.") else emptyList()
        return Archive(ARCHIVE_SCHEMA, date, entries, issues)
    }

    fun archiveJson(archive: Archive): String {
        val cards = JSONArray()
        archive.cards.forEach { entry ->
            cards.put(
                JSONObject()
                    .put("path", entry.path)
                    .put("deck", entry.deck)
                    .put("course", entry.course)
                    .put("text", entry.text)
            )
        }
        return JSONObject()
            .put("schema", archive.schema)
            .put("exportedAt", archive.exportedAt)
            .put("count", archive.cards.size)
            .put("cards", cards)
            .toString(2)
    }

    data class ParsedArchive(val archive: Archive?, val error: String = "")

    fun parseArchive(value: String): ParsedArchive {
        val root = runCatching { JSONObject(value) }.getOrElse {
            return ParsedArchive(null, "That is not JSON: ${it.message.orEmpty()}")
        }
        val array = root.optJSONArray("cards") ?: return ParsedArchive(null, "The archive needs a cards array.")
        if (root.optInt("schema", -1) != ARCHIVE_SCHEMA) {
            return ParsedArchive(null, "Unsupported archive schema ${root.opt("schema")?.toString().orEmpty()}; expected $ARCHIVE_SCHEMA.")
        }
        val entries = ArrayList<ArchiveEntry>()
        val issues = ArrayList<String>()
        for (index in 0 until minOf(array.length(), MAX_ARCHIVE_CARDS)) {
            val row = array.optJSONObject(index) ?: continue
            val path = safeArchivePath(row.optString("path"))
            if (path == null) {
                issues += "Skipped an archive entry without a safe .md path: ${row.optString("path").take(80)}"
                continue
            }
            val text = row.optString("text").take(MAX_ARCHIVE_TEXT)
            if (text.isBlank()) {
                issues += "Skipped $path: no note text."
                continue
            }
            entries += ArchiveEntry(path, row.optString("deck"), row.optString("course"), text)
        }
        return ParsedArchive(Archive(ARCHIVE_SCHEMA, root.optString("exportedAt"), entries, issues))
    }

    fun planArchive(archive: Archive, existing: List<Flashcards.Card>, overwrite: Boolean): ArchivePlan {
        val byId = existing.associateBy { it.id }
        val bySource = existing.filter { it.sourcePath.isNotBlank() }.associateBy { safeArchivePath(it.sourcePath) }
        val create = ArrayList<ArchiveEntry>()
        val update = ArrayList<ArchiveEntry>()
        val skip = ArrayList<ArchiveEntry>()
        val invalid = ArrayList<String>()
        for (entry in archive.cards) {
            val parsed = NoteMarkdown.parseCard(entry.path, entry.text)
            if (parsed == null) {
                invalid += entry.path
                continue
            }
            val hit = byId[parsed.id] ?: bySource[entry.path]
            when {
                hit == null -> create += entry
                overwrite -> update += entry
                else -> skip += entry
            }
        }
        return ArchivePlan(create, update, skip, invalid)
    }

    fun cardsFromArchive(entries: List<ArchiveEntry>): List<Flashcards.Card> =
        entries.mapNotNull { NoteMarkdown.parseCard(it.path, it.text) }

    fun archiveFileName(date: String): String =
        "mcq-cards-${if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date)) date else LocalDate.now().toString()}.json"

    fun safeArchivePath(value: String): String? {
        val clean = value.replace('\\', '/').replace(Regex("^/+"), "").trim()
        if (clean.isEmpty() || clean.contains("..") || !clean.endsWith(".md", true)) return null
        return clean.take(500)
    }

    /* ---- Plain-Markdown cards ---- */

    fun inferPlain(text: String): Pair<String, String>? {
        val lines = stripFrontmatter(text).replace("\r\n", "\n").split("\n")
        val rules = ArrayList<Int>()
        val cloze = ArrayList<Int>()
        var fenced = false
        for ((index, raw) in lines.withIndex()) {
            if (Regex("^\\s*(```|~~~)").containsMatchIn(raw)) {
                fenced = !fenced
                continue
            }
            if (fenced) continue
            if (Regex("^\\s*---\\s*$").matches(raw)) rules += index
            if (Regex("~~[^~\\n]+~~").containsMatchIn(raw)) cloze += index
        }
        fun sections(): List<String> {
            val out = ArrayList<String>()
            var start = 0
            for (at in rules) {
                out += lines.subList(start, at).joinToString("\n").trim()
                start = at + 1
            }
            out += lines.subList(start, lines.size).joinToString("\n").trim()
            return out
        }
        val parts = sections()
        if (cloze.isNotEmpty()) {
            val front = parts.firstOrNull().orEmpty().ifBlank { stripFrontmatter(text).trim() }
            return if (front.isBlank()) null else "cloze" to front
        }
        if (rules.size == 1) {
            val front = parts.getOrNull(0).orEmpty()
            val back = parts.getOrNull(1).orEmpty()
            return if (front.isNotBlank() && back.isNotBlank()) "basic" to "$front\n---\n$back" else null
        }
        if (rules.size == 2 && rules[1] == rules[0] + 1) {
            val front = parts.getOrNull(0).orEmpty()
            val back = parts.getOrNull(2).orEmpty()
            return if (front.isNotBlank() && back.isNotBlank()) "reversed" to "$front\n---\n$back" else null
        }
        return null
    }

    private fun parsePlain(text: String, source: String, deck: String, today: String): Parsed {
        val inferred = inferPlain(text) ?: return Parsed(emptyList(), 1, listOf("No front/back --- separator or ~~cloze~~ marker was found."), source, "plain")
        val body = stripFrontmatter(text).replace("\r\n", "\n")
        val front: String
        val back: String
        if (inferred.first == "cloze") {
            val marked = body.trim().replace(Regex("~~([^~\\n]+)~~")) { "==${it.groupValues[1]}==" }
            val parsed = Flashcards.parseCloze(marked)
            front = marked
            back = parsed.second.joinToString(" · ")
        } else {
            val parts = body.split(Regex("\\n\\s*---\\s*\\n"))
            front = parts.getOrNull(0).orEmpty().trim()
            back = parts.lastOrNull().orEmpty().trim()
        }
        val card = makeCard(front, back, deck, "", emptyList(), inferred.first, "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
        return Parsed(listOfNotNull(card), 0, if (card == null) listOf("A plain card needs both a front and a back.") else emptyList(), source, "plain")
    }

    /* ---- Fenced card blocks inside a note (plain-cards.js, sfc-cards.js) ---- */

    /** The three fence names the plugin's note surface looks for. */
    val NOTE_BLOCK_TAGS = listOf("flashcard", "flashcards", "simple-flashcards", "sfc-cards")

    /** One fenced block found in a note; [body] is the text between the fences. */
    data class NoteBlock(val tag: String, val line: Int, val body: String)

    /** A block that produced no card, or a card the parser dropped, as a stable code. */
    data class NoteBlockIssue(val code: String, val block: Int, val tag: String, val message: String)

    data class NoteCards(val cards: List<Flashcards.Card>, val issues: List<NoteBlockIssue>, val blocks: Int)

    /** Every `flashcard`, `simple-flashcards` and `sfc-cards` block, in note order. */
    fun noteBlocks(note: String): List<NoteBlock> {
        val lines = note.replace("\r\n", "\n").split("\n")
        val out = ArrayList<NoteBlock>()
        val open = Regex("^\\s*```\\s*([A-Za-z0-9_-]+)\\s*$")
        val close = Regex("^\\s*```\\s*$")
        var index = 0
        while (index < lines.size) {
            val match = open.find(lines[index])
            if (match == null) {
                index++
                continue
            }
            val tag = match.groupValues[1].lowercase()
            val start = index
            if (tag !in NOTE_BLOCK_TAGS) {
                index++
                continue
            }
            index++
            val body = ArrayList<String>()
            while (index < lines.size && !close.matches(lines[index])) {
                body += lines[index]
                index++
            }
            index++
            out += NoteBlock(tag, start + 1, body.joinToString("\n"))
        }
        return out
    }

    /**
     * Cards from the fenced blocks of one note. A broken block is reported once with
     * a stable code and never stops the blocks after it.
     */
    fun noteCards(note: String, source: String, deck: String, today: String = LocalDate.now().toString()): NoteCards {
        val blocks = noteBlocks(note)
        val cards = ArrayList<Flashcards.Card>()
        val issues = ArrayList<NoteBlockIssue>()
        for ((index, block) in blocks.withIndex()) {
            val parsed = if (block.tag == "sfc-cards") {
                parseSfc(block.body, source, deck, today)
            } else {
                parsePlain(block.body, source, deck, today)
            }
            parsed.errors.forEach { message ->
                issues += NoteBlockIssue(
                    code = codeFor(message).ifBlank { "block" },
                    block = index + 1,
                    tag = block.tag,
                    message = message
                )
            }
            if (parsed.cards.isEmpty() && parsed.errors.isEmpty()) {
                issues += NoteBlockIssue("block", index + 1, block.tag, "The block has no card.")
            }
            cards += parsed.cards
        }
        return NoteCards(cards, issues, blocks.size)
    }

    /* ---- SFC fenced cards ---- */

    fun parseSfcBlock(source: String): List<Pair<String, String>> {
        val block = Regex("```\\s*sfc-cards\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(source)?.groupValues?.get(1)
            ?: source
        return block.replace("\r\n", "\n").split(Regex("(?m)^---+$"))
            .map { parseSfcSection(it) }
            .filter { it.valid }
            .map { it.type to "${it.prompt}\u0000${it.front}\u0000${it.back}\u0000${it.cloze}\u0000${it.answer}\u0000${it.model}\u0000${it.criteria.joinToString("; ")}\u0000${it.steps.joinToString("; ")}\u0000${it.why}\u0000${it.source}" }
    }

    private fun parseSfc(text: String, source: String, deck: String, today: String): Parsed {
        val block = Regex("```\\s*sfc-cards\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1) ?: text
        val sections = block.replace("\r\n", "\n").split(Regex("(?m)^---+$"))
        val cards = ArrayList<Flashcards.Card>()
        val errors = ArrayList<String>()
        var deckName = deck
        for ((index, section) in sections.withIndex()) {
            if (section.isBlank()) continue
            val parsed = parseSfcSection(section)
            if (parsed.type == "deck") {
                deckName = parsed.prompt.ifBlank { deckName }
                continue
            }
            if (!parsed.valid) {
                parsed.issues.forEach { errors += "Card ${index + 1}: $it" }
                continue
            }
            val front = when (parsed.type) {
                "reversed" -> parsed.back
                "cloze" -> parsed.cloze
                "worked" -> parsed.problem
                else -> parsed.prompt.ifBlank { parsed.front }
            }
            val back = when (parsed.type) {
                "basic" -> parsed.back
                "reversed" -> parsed.front
                "cloze" -> clozeAnswers(parsed.cloze).joinToString(" · ")
                "essay" -> parsed.model.ifBlank { parsed.criteria.joinToString("; ") }
                "worked" -> (parsed.answer.ifBlank { parsed.steps.lastOrNull().orEmpty() })
                "source" -> parsed.answer
                else -> parsed.answer
            }
            val notes = buildList {
                if (parsed.criteria.isNotEmpty()) add("Criteria: ${parsed.criteria.joinToString("; ")}")
                if (parsed.steps.isNotEmpty()) add("Steps: ${parsed.steps.joinToString("; ")}")
                if (parsed.why.isNotBlank()) add("Why: ${parsed.why}")
                if (parsed.source.isNotBlank()) add("Source: ${parsed.source}")
                if (parsed.choices.isNotEmpty()) add("Choices: ${parsed.choices.joinToString("; ") { "${it.first}. ${it.second}" }}")
            }.joinToString("\n")
            val cardType = when (parsed.type) {
                "reversed" -> "reversed"
                "cloze" -> "cloze"
                else -> "basic"
            }
            val actualFront = if (parsed.type == "cloze") parsed.cloze else front
            val card = makeCard(actualFront, back, deckName, "", emptyList(), cardType, notes, source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
            if (card == null) errors += "Card ${index + 1}: needs a prompt and an answer."
            else cards += card
        }
        return Parsed(cards, 0, errors, source, "sfc")
    }

    private fun parseSfcSection(section: String): SfcCard {
        var type = ""
        var front = ""
        var back = ""
        var cloze = ""
        var prompt = ""
        var problem = ""
        var answer = ""
        var why = ""
        var sourceRef = ""
        var model = ""
        var last = ""
        val criteria = ArrayList<String>()
        val steps = ArrayList<String>()
        val choices = ArrayList<Pair<String, String>>()
        for (raw in section.replace("\r\n", "\n").split("\n")) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            fun field(names: List<String>): String? {
                for (name in names) {
                    val match = Regex("^" + Regex.escape(name) + "\\s*[:=]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)
                    if (match != null) return match.groupValues[1].trim()
                }
                return null
            }
            val deckLine = field(listOf("deck", "study deck", "title"))
            if (deckLine != null && front.isEmpty() && prompt.isEmpty() && cloze.isEmpty() && problem.isEmpty() && choices.isEmpty() && type.isEmpty()) {
                return SfcCard("deck", "", "", "", deckLine, "", "", "", "", "", emptyList(), emptyList(), emptyList(), true, emptyList())
            }
            val typeLine = field(listOf("type"))
            if (typeLine != null && front.isEmpty() && prompt.isEmpty() && cloze.isEmpty() && problem.isEmpty() && choices.isEmpty()) {
                type = normalizeSfcType(typeLine)
                continue
            }
            val frontValue = field(listOf("front"))
            if (frontValue != null) { front = frontValue; last = "front"; continue }
            val backValue = field(listOf("back"))
            if (backValue != null) { back = backValue; last = "back"; continue }
            val clozeValue = field(listOf("text", "cloze"))
            if (clozeValue != null) { cloze = clozeValue; last = "cloze"; continue }
            val criterionValue = field(listOf("criterion", "criteria", "rubric"))
            if (criterionValue != null) { if (criterionValue.isNotBlank()) criteria += criterionValue; last = "criterion"; continue }
            val stepValue = field(listOf("step"))
            if (stepValue != null) { if (stepValue.isNotBlank()) steps += stepValue; last = "step"; continue }
            val problemValue = field(listOf("problem", "task"))
            if (problemValue != null) { problem = problemValue; last = "problem"; continue }
            val promptValue = field(listOf("prompt", "question"))
            if (promptValue != null) { prompt = promptValue; last = "prompt"; continue }
            val modelValue = field(listOf("model", "model answer", "sample"))
            if (modelValue != null) { model = modelValue; last = "model"; continue }
            val answerValue = field(listOf("answer", "correction"))
            if (answerValue != null) { answer = answerValue; last = "answer"; continue }
            val whyValue = field(listOf("why", "explanation", "rationale"))
            if (whyValue != null) { why = whyValue; last = "why"; continue }
            val sourceValue = field(listOf("source", "reference", "cite"))
            if (sourceValue != null) { sourceRef = sourceValue; last = ""; continue }
            val choice = Regex("^([A-H])\\s*[.):]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)
            if (choice != null) {
                choices += choice.groupValues[1].uppercase() to choice.groupValues[2].trim()
                last = ""
                continue
            }
            if (last == "front") front = "$front $line".trim()
            else if (last == "back") back = "$back $line".trim()
            else if (last == "cloze") cloze = "$cloze $line".trim()
            else if (last == "prompt") prompt = "$prompt $line".trim()
            else if (last == "problem") problem = "$problem $line".trim()
            else if (last == "answer") answer = "$answer $line".trim()
            else if (last == "model") model = "$model $line".trim()
            else if (last == "criterion" && criteria.isNotEmpty()) criteria[criteria.lastIndex] = "${criteria.last() } $line".trim()
            else if (last == "step" && steps.isNotEmpty()) steps[steps.lastIndex] = "${steps.last() } $line".trim()
            else if (last == "why") why = "$why $line".trim()
        }
        if (type.isEmpty()) {
            type = when {
                cloze.contains("\u007b\u007b") -> "cloze"
                problem.isNotBlank() -> "worked"
                choices.isNotEmpty() -> "sprint"
                criteria.isNotEmpty() -> "essay"
                prompt.isNotBlank() && (answer.isNotBlank() || sourceRef.isNotBlank()) -> "source"
                front.isNotBlank() || back.isNotBlank() -> "basic"
                else -> ""
            }
        }
        val normalizedPrompt = clean(prompt.ifBlank { problem.ifBlank { front } })
        val blanks = clozeAnswers(cloze)
        var normalizedAnswer = answer
        val issues = ArrayList<String>()
        when (type) {
            "" -> issues += "Add a Type: basic, reversed, cloze, essay, worked, sprint or source line."
            "basic", "reversed" -> {
                if (front.isBlank()) issues += "Add a Front line."
                if (back.isBlank()) issues += "Add a Back line."
            }
            "cloze" -> {
                if (cloze.isBlank()) issues += "Cloze cards need a Text line."
                else if (blanks.isEmpty()) issues += "Cloze cards need at least one {{blank}}."
            }
            "essay" -> {
                if (normalizedPrompt.isBlank()) issues += "Essay cards need a Prompt line."
                if (criteria.isEmpty()) issues += "Essay cards need at least one Criterion line."
            }
            "worked" -> {
                if (problem.isBlank()) issues += "Worked solutions need a Problem line."
                if (steps.isEmpty()) issues += "Worked solutions need at least one Step line."
            }
            "sprint" -> {
                if (normalizedPrompt.isBlank()) issues += "Sprint cards need a Question line."
                if (choices.size < 2) issues += "Sprint cards need at least two lettered choices."
                val letter = clean(answer).uppercase().take(1)
                val byText = choices.firstOrNull { clean(it.second).equals(clean(answer), true) }
                normalizedAnswer = byText?.first ?: letter.takeIf { value -> choices.any { it.first == value } }.orEmpty()
                if (normalizedAnswer.isBlank()) issues += "Sprint answers need the letter of a listed choice."
            }
            "source" -> {
                if (normalizedPrompt.isBlank()) issues += "Source cards need a Prompt line."
                if (answer.isBlank()) issues += "Source cards need an Answer line."
            }
        }
        return SfcCard(
            type, clean(front), clean(back), cloze.trim(), normalizedPrompt, clean(problem), normalizedAnswer,
            clean(why), clean(sourceRef), clean(model), criteria, steps, choices, issues.isEmpty(), issues
        )
    }

    private fun normalizeSfcType(value: String): String {
        val text = clean(value).lowercase()
        return when {
            Regex("reverse").containsMatchIn(text) -> "reversed"
            Regex("cloze|blank|fill").containsMatchIn(text) -> "cloze"
            Regex("essay|long\\s*answer|rubric").containsMatchIn(text) -> "essay"
            Regex("worked|solution|step").containsMatchIn(text) -> "worked"
            Regex("sprint|wrong|multiple|choice").containsMatchIn(text) -> "sprint"
            Regex("source|passage|cite|recall").containsMatchIn(text) -> "source"
            Regex("basic|front|card").containsMatchIn(text) -> "basic"
            else -> ""
        }
    }

    fun clozeAnswers(text: String): List<String> =
        Regex("\\{\\{(.+?)\\}\\}").findAll(text).map { clean(it.groupValues[1]) }.filter { it.isNotBlank() }.toList()

    /* ---- Spaced Repetition / Anki / Quizlet / CSV ---- */

    private fun parseSpaced(text: String, source: String, fallbackDeck: String, today: String): Parsed {
        val body = stripCodeFences(stripFrontmatter(text)).replace("\r\n", "\n")
        val tagged = Regex("#flashcards(?:/|\\b)", RegexOption.IGNORE_CASE).containsMatchIn(body)
        var deck = fallbackDeck.ifBlank { "Imported" }
        val cards = ArrayList<Flashcards.Card>()
        for ((index, block) in body.split(Regex("\\n\\s*\\n+")).withIndex()) {
            val lines = block.split("\n").mapNotNull { original ->
                val line = original.replace(Regex("<!--\\s*SR:[\\s\\S]*?-->", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("<!--[\\s\\S]*?-->"), "").trimEnd()
                if (line.isBlank()) return@mapNotNull null
                val tag = Regex("#flashcards(?:/([^\\s#]+))?", RegexOption.IGNORE_CASE).find(line)
                if (tag != null) {
                    val detail = tag.groupValues.getOrNull(1).orEmpty()
                    if (detail.isNotBlank()) deck = detail.replace("\\/", "/").trim()
                    line.replace(Regex("#flashcards(?:/[^\\s#]+)?", RegexOption.IGNORE_CASE), "").trim().ifBlank { null }
                } else line.trim()
            }
            if (lines.isEmpty()) continue
            val tags = Regex("(^|\\s)#([\\w/-]+)").findAll(lines.joinToString("\n"))
                .map { it.groupValues[2] }.filterNot { it.startsWith("flashcards", true) }.toList()
            fun add(front: String, back: String, type: String) {
                if (front.isBlank() || back.isBlank()) return
                makeCard(front, back, deck, "", tags, type, "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)?.let { cards += it }
            }
            val separator = lines.indexOfFirst { Regex("^\\s*\\?{1,2}\\s*$").matches(it) }
            if (separator > 0 && separator < lines.lastIndex) {
                add(lines.take(separator).joinToString("\n"), lines.drop(separator + 1).joinToString("\n"), if (lines[separator].contains("??")) "reversed" else "basic")
                continue
            }
            var inline = false
            for (line in lines) {
                val cleanLine = line.replace(Regex("^\\s*(?:[-*+]|\\d+[.)])\\s+"), "").trim()
                val match = Regex("^(.*?)(:::|::)(.*)$").find(cleanLine) ?: continue
                add(match.groupValues[1], match.groupValues[3], if (match.groupValues[2] == ":::") "reversed" else "basic")
                inline = true
            }
            if (inline) continue
            if (tagged) {
                val joined = lines.joinToString("\n")
                val parsed = Flashcards.parseCloze(joined)
                if (parsed.second.isNotEmpty()) add(joined, parsed.second.joinToString(" · "), "cloze")
            }
        }
        return Parsed(cards, 0, emptyList(), source, "spaced")
    }

    private fun parseAnki(text: String, source: String, fallbackDeck: String, today: String): Parsed {
        val lines = text.replace("\r\n", "\n").split("\n")
        var separator = "\t"
        var html = false
        var noteTypeColumn = 0
        var deckColumn = 0
        var tagsColumn = 0
        var start = 0
        while (start < lines.size && lines[start].startsWith("#")) {
            val match = Regex("^#([^:]+):\\s*(.*)$").find(lines[start])
            if (match != null) {
                when (match.groupValues[1].trim().lowercase()) {
                    "separator" -> separator = when (match.groupValues[2].trim().lowercase()) {
                        "tab", "\\t" -> "\t"
                        "comma" -> ","
                        "semicolon" -> ";"
                        "pipe" -> "|"
                        else -> match.groupValues[2].ifBlank { "\t" }
                    }
                    "html" -> html = match.groupValues[2].equals("true", true)
                    "notetype column" -> noteTypeColumn = match.groupValues[2].toIntOrNull() ?: 0
                    "deck column" -> deckColumn = match.groupValues[2].toIntOrNull() ?: 0
                    "tags column" -> tagsColumn = match.groupValues[2].toIntOrNull() ?: 0
                }
            }
            start++
        }
        val rows = splitDelimited(lines.drop(start).joinToString("\n"), separator)
        val skip = setOf(noteTypeColumn, deckColumn, tagsColumn).filter { it > 0 }
        val cards = ArrayList<Flashcards.Card>()
        for (row in rows) {
            if (row.none { it.trim().isNotEmpty() }) continue
            val fields = row.filterIndexed { index, _ -> index + 1 !in skip }
            if (fields.isEmpty()) continue
            var front = htmlToMarkdown(fields.getOrNull(0).orEmpty(), html)
            var back = htmlToMarkdown(fields.getOrNull(1).orEmpty(), html)
            if (front.isBlank() && back.isBlank()) continue
            val deck = row.getOrNull(deckColumn - 1)?.trim().orEmpty().ifBlank { fallbackDeck.ifBlank { "Imported" } }
            val noteType = row.getOrNull(noteTypeColumn - 1).orEmpty()
            val tags = row.getOrNull(tagsColumn - 1).orEmpty().split(Regex("\\s+")).filter { it.isNotBlank() }
            var type = "basic"
            if (noteType.contains("cloze", true)) {
                type = "cloze"
                back = Flashcards.parseCloze(front).second.joinToString(" · ")
            } else if (noteType.contains("revers", true)) type = "reversed"
            if (front.isBlank()) front = fields.getOrNull(1).orEmpty()
            makeCard(front, back, deck, "", tags, type, "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)?.let { cards += it }
        }
        return Parsed(cards, 0, emptyList(), source, "anki")
    }

    private fun parseQuizlet(text: String, source: String, deck: String, today: String): Parsed {
        val body = text.replace("\r\n", "\n").trim()
        val cards = ArrayList<Flashcards.Card>()
        fun add(front: String, back: String) {
            makeCard(front, back, deck.ifBlank { "Imported" }, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)?.let { cards += it }
        }
        val lines = body.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return Parsed(emptyList(), 0, emptyList(), source, "quizlet")
        fun record(line: String): Pair<String, String>? {
            val tab = line.indexOf('\t')
            if (tab > 0) return line.substring(0, tab) to line.substring(tab + 1)
            val comma = line.indexOf(',')
            if (comma > 0) return line.substring(0, comma) to line.substring(comma + 1)
            val dash = Regex("^(.*?)\\s+[-\\u2013\\u2014]\\s+([\\s\\S]*)$").find(line)
            return if (dash != null) dash.groupValues[1] to dash.groupValues[2] else null
        }
        if (lines.all { it.contains('\t') || it.contains(',') || Regex("\\s+[-\\u2013\\u2014]\\s+").containsMatchIn(it) }) {
            for (line in lines) record(line)?.let { add(it.first, it.second) }
        } else {
            val blocks = body.split(Regex("\\n\\s*\\n+")).map { it.lines().filter { line -> line.isNotBlank() } }
            if (blocks.all { it.size >= 2 }) {
                for (block in blocks) add(block.first(), block.drop(1).joinToString("\n"))
            } else if (lines.size == 2) add(lines[0], lines[1])
            else if (lines.size >= 4 && lines.size % 2 == 0) {
                for (index in lines.indices step 2) add(lines[index], lines[index + 1])
            }
        }
        return Parsed(cards, 0, emptyList(), source, "quizlet")
    }

    private fun parseCsv(text: String, source: String, deck: String, today: String, format: String): Parsed {
        val rows = if (format == "mdtable") markdownRows(text) else {
            val body = stripFrontmatter(text).replace("\r\n", "\n").trim()
            if (body.isBlank()) emptyList()
            else {
                val delimiter = genericDelimiter(body)
                splitDelimited(body, delimiter).filter { row -> row.any { it.isNotBlank() } }
            }
        }
        if (rows.isEmpty()) return Parsed(emptyList(), 0, listOf(if (format == "mdtable") "No Markdown table found. Add a header row and a | --- | separator row." else "The file is empty."), source, format)
        val headers = rows.first().map { headerKey(it) }
        val data = rows.drop(1)
        fun index(vararg names: String): Int = headers.indexOfFirst { it in names }
        var frontAt = index("front", "term", "question", "prompt", "word", "concept", "key")
        var backAt = index("back", "definition", "answer", "meaning", "translation", "correct answer")
        if (frontAt < 0) frontAt = 0
        if (backAt < 0) backAt = 1
        val deckAt = index("deck", "set", "topic", "category", "folder")
        val courseAt = index("course", "class", "subject")
        val tagsAt = index("tags", "tag")
        val notesAt = index("notes", "note", "hint", "extra", "explanation")
        val typeAt = index("type", "card type", "kind")
        val cards = ArrayList<Flashcards.Card>()
        var skipped = 0
        for (row in data) {
            val front = row.getOrNull(frontAt).orEmpty().trim()
            val back = row.getOrNull(backAt).orEmpty().trim()
            if (front.isBlank() || back.isBlank()) {
                skipped++
                continue
            }
            val cardDeck = row.getOrNull(deckAt).orEmpty().trim().ifBlank { deck.ifBlank { "Imported" } }
            val course = row.getOrNull(courseAt).orEmpty().trim()
            val notes = row.getOrNull(notesAt).orEmpty().trim()
            val tags = row.getOrNull(tagsAt).orEmpty().split(Regex("\\s*[,;|]\\s*")).map { it.removePrefix("#").trim() }.filter { it.isNotBlank() }
            val type = genericCardType(row.getOrNull(typeAt).orEmpty(), front)
            makeCard(front, back, cardDeck, course, tags, type, notes, source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)?.let { cards += it }
        }
        return Parsed(cards, skipped, emptyList(), source, format)
    }

    private fun parseArchiveCards(text: String, source: String, today: String): Parsed {
        val parsed = parseArchive(text)
        if (parsed.archive == null) return Parsed(emptyList(), 0, listOf(parsed.error), source, "archive")
        return Parsed(cardsFromArchive(parsed.archive.cards), parsed.archive.issues.size, parsed.archive.issues, source, "archive")
    }

    /* ---- exporters ---- */

    private fun cardsToAnki(cards: List<Flashcards.Card>): String {
        val rows = ArrayList<List<String>>()
        for (card in cards) {
            val tags = card.tags.map { it.replace(Regex("\\s+"), "_") }.filter { it.isNotBlank() }.joinToString(" ")
            if (card.cardType == "cloze") {
                var next = 0
                val answers = card.back.split(" · ").filter { it.isNotBlank() }
                val field = oneLine(card.rawFront.ifBlank { card.front })
                    .replace("[…]") { "{{c1::${answers.getOrNull(next++) ?: "…"}}}" }
                    .replace("[ ... ]") { "{{c1::${answers.getOrNull(next++) ?: "…"}}}" }
                rows += listOf("Cloze", card.deck, field, "", tags)
            } else {
                rows += listOf(if (card.cardType == "reversed") "Basic (and reversed card)" else "Basic", card.deck, oneLine(card.displayFront), oneLine(card.displayBack), tags)
            }
        }
        if (rows.isEmpty()) return ""
        val header = listOf("#separator:tab", "#html:false", "#notetype column:1", "#deck column:2", "#tags column:5")
        return (header + rows.map { it.joinToString("\t") }).joinToString("\n") + "\n"
    }

    private fun cardsToCsv(cards: List<Flashcards.Card>): String {
        val header = "front,back,deck,course,tags,type,image,mask_x,mask_y,mask_w,mask_h,mask_label,source_path"
        val rows = cards.map { card ->
            listOf(
                card.displayFront, card.displayBack, card.deck, card.course, card.tags.joinToString(";"),
                card.cardType, card.image, card.maskX.toString(), card.maskY.toString(), card.maskW.toString(),
                card.maskH.toString(), card.maskLabel, card.sourcePath
            ).joinToString(",") { csvCell(it) }
        }
        return (listOf(header) + rows).joinToString("\n") + "\n"
    }

    private fun cardsToTable(cards: List<Flashcards.Card>): String {
        val header = "| Front | Back | Deck | Course | Type | Tags |"
        val rows = cards.map { card ->
            "| " + listOf(card.displayFront, card.displayBack, card.deck, card.course, card.cardType, card.tags.joinToString("; "))
                .joinToString(" | ") { it.replace("|", "\\|").replace("\n", "<br>") } + " |"
        }
        return (listOf(header, "| --- | --- | --- | --- | --- | --- |") + rows).joinToString("\n") + "\n"
    }

    private fun cardsToMochi(cards: List<Flashcards.Card>): String {
        val decks = LinkedHashMap<String, MutableList<Flashcards.Card>>()
        for (card in cards) decks.getOrPut(card.deck.ifBlank { "Cards" }) { ArrayList() } += card
        val body = decks.map { (name, rows) ->
            val inner = rows.map { card ->
                "{:name ${json(oneLine(card.title.ifBlank { card.displayFront }))}, :content ${json("${card.displayFront}\n---\n${card.displayBack}")}}"
            }.joinToString(", ")
            "{:name ${json(name)}, :cards [$inner]}"
        }.joinToString(", ")
        return "{:version 2, :decks [$body]}\n"
    }

    /* ---- helpers ---- */

    /* ---- GIFT (cards-import.js `parseGift`) ---- */

    /** `::title::` prefix, then `question { =right ~wrong }` or a bare answer. */
    fun parseGift(text: String, source: String, deck: String, today: String): Parsed {
        val body = text.replace("\r\n", "\n").replace("\r", "\n")
        val cards = ArrayList<Flashcards.Card>()
        val errors = ArrayList<String>()
        var skipped = 0
        for (block in body.split(Regex("\\n\\s*\\n"))) {
            val raw = block.trim()
            if (raw.isEmpty() || raw.startsWith("//")) continue
            val titleMatch = Regex("^::([^:]*?)::\\s*([\\s\\S]*)$").find(raw)
            val title = titleMatch?.groupValues?.get(1)?.trim().orEmpty()
            val rest = (titleMatch?.groupValues?.get(2) ?: raw).trim()
            val brace = Regex("\\{\\s*([\\s\\S]*?)\\s*}").find(rest)
            val front = rest.substring(0, brace?.range?.first ?: rest.length).trim()
            if (front.isEmpty()) {
                skipped++
                continue
            }
            val inside = brace?.groupValues?.get(1)?.trim().orEmpty()
            val shown = if (title.isNotEmpty()) "$title · $front" else front
            val card: Flashcards.Card? = when {
                inside.isEmpty() -> null
                inside.equals("T", true) || inside.equals("TRUE", true) ->
                    makeCard(shown, "True", deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
                inside.equals("F", true) || inside.equals("FALSE", true) ->
                    makeCard(shown, "False", deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
                else -> {
                    val answers = giftAnswers(inside)
                    val right = answers.filter { it.first }
                    val back = right.joinToString(" · ") { it.second }
                    if (back.isBlank()) {
                        errors.add("GIFT question \"${shown.take(40)}\" has no correct answer.")
                        skipped++
                        null
                    } else {
                        makeCard(shown, back, deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
                    }
                }
            }
            if (card != null) cards.add(card)
            else if (inside.isEmpty()) {
                errors.add("GIFT question \"${shown.take(40)}\" has no { } answer block.")
                skipped++
            }
        }
        if (cards.isEmpty() && errors.isEmpty()) {
            errors.add("No GIFT question with a { } answer block was found.")
        }
        return Parsed(cards, skipped, errors, source, "gift")
    }

    /** `=right` and `~wrong` entries, with `\\=` and `\\~` read as literal characters. */
    private fun giftAnswers(inside: String): List<Pair<Boolean, String>> {
        val out = ArrayList<Pair<Boolean, String>>()
        val current = StringBuilder()
        var correct = false
        var escaping = false
        fun flush() {
            val value = current.toString().trim()
            if (value.isNotEmpty()) out.add(correct to value)
            current.setLength(0)
        }
        for (char in inside) {
            when {
                escaping -> { current.append(char); escaping = false }
                char == '\\' -> escaping = true
                char == '=' || char == '~' -> { flush(); correct = char == '=' }
                else -> current.append(char)
            }
        }
        flush()
        return out
    }

    fun cardsToGift(cards: List<Flashcards.Card>): String = cards.mapNotNull { card ->
        val front = oneLine(card.displayFront)
        val back = oneLine(card.displayBack)
        if (front.isBlank() || back.isBlank()) null
        else "${giftEscape(front)} {=${giftEscape(back)}}"
    }.joinToString("\n\n").let { if (it.isBlank()) "" else it + "\n" }

    private fun giftEscape(value: String): String =
        value.replace("\\", "\\\\").replace("{", "\\{").replace("}", "\\}")
            .replace("=", "\\=").replace("~", "\\~")

    /* ---- Moodle XML (cards-import.js `parseMoodleXml`) ---- */

    fun parseMoodle(text: String, source: String, deck: String, today: String): Parsed {
        val document = runCatching { xmlDocument(text) }.getOrElse {
            return Parsed(emptyList(), 0, listOf("That is not Moodle XML: ${it.message.orEmpty()}"), source, "moodle")
        }
        val questions = document.getElementsByTagName("question")
        val cards = ArrayList<Flashcards.Card>()
        val errors = ArrayList<String>()
        var skipped = 0
        for (index in 0 until questions.length) {
            val node = questions.item(index) as? org.w3c.dom.Element ?: continue
            val type = node.getAttribute("type").ifBlank { "shortanswer" }
            val prompt = firstText(node, "questiontext") ?: continue
            if (prompt.isBlank()) continue
            val answers = childElements(node, "answer")
            val right = answers.filter { it.getAttribute("fraction").trim().toDoubleOrNull()?.let { value -> value > 0 } == true }
            val card = when {
                type.equals("multichoice", true) || type.equals("truefalse", true) -> {
                    val back = right.mapNotNull { firstText(it, "text") }.joinToString(" · ")
                    if (back.isBlank()) null
                    else makeCard(prompt, back, deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
                }
                else -> {
                    val back = right.mapNotNull { firstText(it, "text") }.firstOrNull().orEmpty()
                    if (back.isBlank()) null
                    else makeCard(prompt, back, deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
                }
            }
            if (card != null) cards.add(card)
            else {
                skipped++
                errors.add("Moodle question \"${prompt.take(40)}\" has no answer marked correct.")
            }
        }
        if (cards.isEmpty() && errors.isEmpty()) errors.add("No Moodle question with an answer was found.")
        return Parsed(cards, skipped, errors, source, "moodle")
    }

    fun cardsToMoodle(cards: List<Flashcards.Card>): String {
        val out = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<quiz>\n")
        for (card in cards) {
            val front = oneLine(card.displayFront)
            val back = oneLine(card.displayBack)
            if (front.isBlank() || back.isBlank()) continue
            out.append("  <question type=\"shortanswer\">\n")
            out.append("    <name><text>").append(xmlEscape(front.take(60))).append("</text></name>\n")
            out.append("    <questiontext format=\"plain_text\"><text>")
                .append(xmlEscape(front)).append("</text></questiontext>\n")
            out.append("    <answer fraction=\"100\" format=\"plain_text\"><text>")
                .append(xmlEscape(back)).append("</text></answer>\n")
            out.append("  </question>\n")
        }
        out.append("</quiz>\n")
        return out.toString()
    }

    /* ---- JSON question array and ZIP of text card files ---- */

    fun parseJsonCards(text: String, source: String, deck: String, today: String): Parsed {
        val root = runCatching { JSONArray(text.trim()) }.getOrElse {
            return Parsed(emptyList(), 0, listOf("That is not a JSON card array: ${it.message.orEmpty()}"), source, "json")
        }
        val cards = ArrayList<Flashcards.Card>()
        var skipped = 0
        for (index in 0 until root.length()) {
            val row = root.optJSONObject(index) ?: run { skipped++; null } ?: continue
            val front = row.optString("front").ifBlank { row.optString("question") }.trim()
            val back = row.optString("back").ifBlank { row.optString("answer") }.trim()
            val card = makeCard(front, back, deck, "", emptyList(), "basic", "", source, "", "", 0.0, 0.0, 100.0, 100.0, "", today)
            if (card != null) cards.add(card) else skipped++
        }
        val errors = if (cards.isEmpty()) listOf("No JSON entry had both a front and a back.") else emptyList()
        return Parsed(cards, skipped, errors, source, "json")
    }

    /**
     * A ZIP picked through the picker, passed as base64 text. Each text entry is
     * read with the format its extension names; a binary entry is counted, not
     * guessed, and an APKG is answered with [APKG_BOUNDARY].
     */
    fun parseZip(text: String, source: String, deck: String, today: String): Parsed {
        // java.util.Base64, not android.util: the same code runs in a unit test.
        val bytes = runCatching { java.util.Base64.getDecoder().decode(text.trim()) }.getOrNull()
            ?: return Parsed(emptyList(), 0, listOf("That is not a base64 ZIP file."), source, "zip")
        return parseZipBytes(bytes, source, deck, today)
    }

    fun parseZipBytes(bytes: ByteArray, source: String, deck: String, today: String): Parsed {
        val cards = ArrayList<Flashcards.Card>()
        val errors = ArrayList<String>()
        var skipped = 0
        var entries = 0
        runCatching {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (name.endsWith("collection.anki2") || name.endsWith("collection.anki21")) {
                        return Parsed(emptyList(), 0, listOf(APKG_BOUNDARY), source, "zip")
                    }
                    entries++
                    if (entries > MAX_ZIP_ENTRIES) {
                        errors.add("The ZIP has more than $MAX_ZIP_ENTRIES files; the rest were skipped.")
                        break
                    }
                    val body = zip.readBytes().toString(Charsets.UTF_8)
                    if (body.length > MAX_ZIP_ENTRY_CHARS) {
                        skipped++
                        continue
                    }
                    val kind = name.substringAfterLast('.', "").lowercase()
                    val format = when (kind) {
                        "gift" -> "gift"
                        "xml" -> "moodle"
                        "csv" -> "csv"
                        "json" -> "json"
                        "tsv" -> "quizlet"
                        "md", "markdown", "txt" -> "plain"
                        else -> {
                            skipped++
                            continue
                        }
                    }
                    val parsed = parse(format, body, "$source/$name", deck, today)
                    cards.addAll(parsed.cards)
                    skipped += parsed.skipped
                }
            }
        }.onFailure { errors.add("That ZIP could not be opened: ${it.message.orEmpty()}") }
        if (cards.isEmpty() && errors.isEmpty()) errors.add("No card file was found in the ZIP.")
        return Parsed(cards, skipped, errors, source, "zip")
    }

    private fun xmlDocument(text: String): org.w3c.dom.Document {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(text.byteInputStream())
    }

    private fun childElements(node: org.w3c.dom.Element, tag: String): List<org.w3c.dom.Element> {
        val children = node.getElementsByTagName(tag)
        return (0 until children.length).mapNotNull { children.item(it) as? org.w3c.dom.Element }
    }

    /** The first `<tag>` text under [node], or null. */
    private fun firstText(node: org.w3c.dom.Element, tag: String): String? {
        val found = node.getElementsByTagName(tag)
        for (index in 0 until found.length) {
            val element = found.item(index) as? org.w3c.dom.Element ?: continue
            if (element.textContent.orEmpty().isNotBlank()) return element.textContent.trim()
        }
        return null
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")

    private fun makeCard(
        front: String,
        back: String,
        deck: String,
        course: String,
        tags: List<String>,
        type: String,
        notes: String,
        source: String,
        image: String,
        maskLabel: String,
        maskX: Double,
        maskY: Double,
        maskW: Double,
        maskH: Double,
        sourceQuestionId: String,
        today: String
    ): Flashcards.Card? {
        val preparedFront = if (type == "cloze") normalizeClozeMarkers(front) else front
        val card = Flashcards.createCard(
            title = "", front = preparedFront, back = back, deck = deck, course = course,
            cardType = type, sourceNote = source, sourcePath = source,
            sourceQuestionId = sourceQuestionId, image = image, maskLabel = maskLabel
        ) ?: return null
        return Flashcards.normalizeCard(
            card.copy(
                tags = tags.distinct().take(30),
                notes = notes.take(4000),
                maskX = maskX.coerceIn(0.0, 100.0),
                maskY = maskY.coerceIn(0.0, 100.0),
                maskW = maskW.coerceIn(1.0, 100.0),
                maskH = maskH.coerceIn(1.0, 100.0)
            )
        )
    }

    /** SFC uses `{{answer}}`; Android's cloze parser expects `{{c1::answer}}`. */
    private fun normalizeClozeMarkers(text: String): String =
        Regex("\\{\\{(?!c?\\d*::)(.+?)\\}\\}").replace(text) { "{{c1::${it.groupValues[1]}}}" }

    private fun stripFrontmatter(text: String): String =
        text.replace("\r\n", "\n").replace(Regex("^---\\n[\\s\\S]*?\\n---\\n?"), "")

    private fun stripCodeFences(text: String): String =
        text.replace(Regex("```[\\s\\S]*?```"), "").replace(Regex("~~~[\\s\\S]*?~~~"), "")

    private fun splitDelimited(text: String, sep: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var quoted = false
        val body = text.replace("\r\n", "\n")
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (quoted) {
                if (ch == '"' && i + 1 < body.length && body[i + 1] == '"') {
                    field.append('"')
                    i++
                } else if (ch == '"') quoted = false else field.append(ch)
            } else if (ch == '"') quoted = true
            else if (ch == sep[0]) {
                row += field.toString()
                field.setLength(0)
            } else if (ch == '\n') {
                row += field.toString()
                rows += row
                row = ArrayList()
                field.setLength(0)
            } else field.append(ch)
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row
        }
        return rows
    }

    private fun genericDelimiter(text: String): String {
        val line = text.split("\n").firstOrNull { it.isNotBlank() }.orEmpty()
        val candidates = listOf("\t" to line.count { it == '\t' }, "," to line.count { it == ',' }, ";" to line.count { it == ';' }, "|" to line.count { it == '|' })
            .sortedByDescending { it.second }
        return candidates.firstOrNull { it.second > 0 }?.first ?: ","
    }

    private fun markdownRows(text: String): List<List<String>> {
        val lines = stripFrontmatter(text).replace("\r\n", "\n").split("\n")
        val start = lines.indices.firstOrNull { index ->
            index + 1 < lines.size && lines[index].contains("|") && markdownSeparator(lines[index + 1])
        } ?: return emptyList()
        val rows = ArrayList<List<String>>()
        rows += markdownCells(lines[start])
        for (index in start + 2 until lines.size) {
            val line = lines[index]
            if (line.isBlank() || !line.contains("|")) break
            if (markdownSeparator(line)) continue
            rows += markdownCells(line)
        }
        return rows
    }

    private fun markdownSeparator(line: String): Boolean =
        line.contains("|") && markdownCells(line).all { Regex("^:?-{3,}:?$").matches(it.trim()) }

    private fun markdownCells(line: String): List<String> {
        val body = line.trim().removePrefix("|").removeSuffix("|")
        val out = ArrayList<String>()
        val cell = StringBuilder()
        var code = false
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (ch == '\\' && i + 1 < body.length && body[i + 1] == '|') {
                cell.append('|')
                i++
            } else if (ch == '`') {
                code = !code
                cell.append(ch)
            } else if (ch == '|' && !code) {
                out += cell.toString().trim()
                cell.setLength(0)
            } else cell.append(ch)
            i++
        }
        out += cell.toString().trim()
        return out
    }

    private fun headerKey(value: String): String = value
        .replace("\uFEFF", "")
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace("#", " number ")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .replace(Regex("\\b(?:seconds?|secs?)\\b"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun genericCardType(value: String, front: String): String {
        val type = value.trim().lowercase()
        return when {
            Regex("revers|back.?front").containsMatchIn(type) -> "reversed"
            Regex("cloze|fill").containsMatchIn(type) || Regex("==[^=]+==|\\x7b\\x7bc\\d+::").containsMatchIn(front) -> "cloze"
            else -> "basic"
        }
    }

    private fun htmlToMarkdown(value: String, enabled: Boolean): String {
        if (!enabled) return value.trim()
        var text = value
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|li|h[1-6]|tr)>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "- ")
            .replace(Regex("<(b|strong)[^>]*>([\\s\\S]*?)</\\1>", RegexOption.IGNORE_CASE), "**$2**")
            .replace(Regex("<(i|em)[^>]*>([\\s\\S]*?)</\\1>", RegexOption.IGNORE_CASE), "*$2*")
            .replace(Regex("<code[^>]*>([\\s\\S]*?)</code>", RegexOption.IGNORE_CASE), "`$1`")
            .replace(Regex("<[^>]+>"), "")
        val entities = mapOf("&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'")
        for ((key, replacement) in entities) text = text.replace(key, replacement, ignoreCase = true)
        return text.replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    private fun clean(value: String): String = value.replace(Regex("\\s+"), " ").trim()

    private fun oneLine(value: String): String = value.replace(Regex("\\r?\\n"), " ").replace("\t", " ").trim()

    private fun csvCell(value: String): String =
        if (value.contains('"') || value.contains(',') || value.contains('\n') || value.contains('\r')) "\"${value.replace("\"", "\"\"")}\"" else value

    private fun json(value: String): String = JSONObject.quote(value)
}

private fun String.replace(needle: String, replacement: () -> String): String {
    val at = indexOf(needle)
    if (at < 0) return this
    val out = StringBuilder()
    var cursor = 0
    while (cursor < length) {
        val hit = indexOf(needle, cursor)
        if (hit < 0) {
            out.append(substring(cursor))
            break
        }
        out.append(substring(cursor, hit)).append(replacement())
        cursor = hit + needle.length
    }
    return out.toString()
}
