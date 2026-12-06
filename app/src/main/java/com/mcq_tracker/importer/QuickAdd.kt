package com.mcq_tracker.importer

/**
 * Port of `src/quick-add.js`: plain-text blocks become ordinary question notes.
 * The same parser reads the plugin's starter packs, so their questions arrive
 * through the normal import path (duplicates, issues and all).
 */
object QuickAdd {
    const val LETTERS = "ABCDEFGH"

    data class Item(
        val question: String,
        val stimulus: String = "",
        val hint: String = "",
        val choices: List<String> = emptyList(),
        val answer: String = "",
        val accepted: List<String> = emptyList(),
        val explanation: String = "",
        val questionType: String = "mcq",
        val test: String = "",
        val course: String = "",
        val skill: String = "",
        val difficulty: String = "",
        val unit: String = ""
    )

    data class Issue(val index: Int, val question: String, val message: String)
    data class Result(val items: List<Item>, val issues: List<Issue>)

    private data class Field(val key: String, val text: String)
    private data class Last(val type: String, val index: Int, val key: String)

    private class Block {
        var question = ""
        var stimulus = ""
        var explanation = ""
        var hint = ""
        var answer = ""
        var accepted = ""
        val choices = ArrayList<String>()
        val meta = HashMap<String, String>()
        var last: Last? = null
    }

    private val named = mapOf(
        "stimulus" to "stimulus", "passage" to "stimulus", "source" to "stimulus",
        "answer" to "answer", "key" to "answer", "correct answer" to "answer", "correct" to "answer",
        "why" to "explanation", "explanation" to "explanation", "rationale" to "explanation",
        "hint" to "hint", "clue" to "hint",
        "accepted" to "accepted", "accepted answer" to "accepted", "accepted answers" to "accepted",
        "alternate" to "accepted", "alternates" to "accepted", "alternative" to "accepted", "alternatives" to "accepted",
        "course" to "course", "skill" to "skill", "difficulty" to "difficulty", "unit" to "unit", "test" to "test"
    )

    private val textFields = setOf("question", "stimulus", "explanation", "hint", "accepted")
    private val metaFields = setOf("course", "skill", "difficulty", "unit", "test")

    private fun fieldAt(line: String): Field? {
        Regex("^(?:Q|Question)\\s*[:.)]\\s*(.*)$", RegexOption.IGNORE_CASE).find(line)?.let {
            return Field("question", it.groupValues[1])
        }
        Regex("^[-*+]?\\s*([A-H])\\s*[.):]\\s*(.*)$").find(line)?.let {
            return Field("choice", it.groupValues[2])
        }
        Regex(
            "^(Stimulus|Passage|Source|Answer|Key|Correct answer|Correct|Why|Explanation|Rationale|Hint|Clue|" +
                "Accepted answers?|Accepted|Alternates?|Alternatives?|Course|Skill|Difficulty|Unit|Test)\\s*[:.)]\\s*(.*)$",
            RegexOption.IGNORE_CASE
        ).find(line)?.let { match ->
            val key = named[match.groupValues[1].lowercase().replace(Regex("\\s+"), " ")]
            if (key != null) return Field(key, match.groupValues[2])
        }
        return null
    }

    private fun clean(value: String): String = value.replace(Regex("[ \\t]+\\n"), "\n").trim()

    private fun splitAccepted(value: String): List<String> =
        value.split("|").flatMap { it.split(Regex("\n+")) }.map { it.trim() }.filter { it.isNotEmpty() }

    /** A choice's text, a letter or a set ("A, C") all resolve to the note's key. */
    fun resolveKey(raw: String, choices: List<String>): String {
        val text = clean(raw).trim('*', '_', '`', '"', '\'').trim()
        if (text.isEmpty()) return ""
        val byText = choices.indexOfFirst { it.equals(text, ignoreCase = true) }
        if (byText >= 0) return LETTERS[byText].toString()
        val set = Regex("^([A-H])(?:\\s*[,/&]\\s*|\\s+and\\s+)([A-H](?:\\s*[,/&]\\s*|\\s+and\\s+[A-H])*)$", RegexOption.IGNORE_CASE)
            .find(text)?.value
            ?.let { value -> Regex("[A-Ha-h]").findAll(value).map { it.value.uppercase() }.toList() }
        if (set != null && set.size > 1 && set.all { LETTERS.indexOf(it) < choices.size }) return set.joinToString(", ")
        val single = Regex("^\\(?([A-Ha-h])\\)?(?:[.):\\s]|$)").find(text) ?: return ""
        val letter = single.groupValues[1].uppercase()
        return if (LETTERS.indexOf(letter) < choices.size) letter else ""
    }

    fun parse(raw: String): Result {
        val blocks = ArrayList<Block>()
        var current: Block? = null
        for (untrimmed in raw.replace("\r\n", "\n").replace("\r", "\n").split("\n")) {
            val line = untrimmed.trim()
            if (Regex("^-{3,}$").matches(line)) continue
            val field = fieldAt(line)
            if (field != null && field.key == "question") {
                current = Block().also {
                    it.question = field.text.trim()
                    it.last = Last("question", 0, "")
                    blocks.add(it)
                }
                continue
            }
            val block = current ?: continue
            if (field != null) {
                when {
                    field.key == "choice" -> {
                        block.choices.add(field.text.trim())
                        block.last = Last("choice", block.choices.size - 1, "")
                    }
                    field.key in metaFields -> {
                        block.meta[field.key] = field.text.trim()
                        block.last = Last("meta", 0, field.key)
                    }
                    else -> {
                        setText(block, field.key, field.text.trim())
                        block.last = Last(field.key, 0, "")
                    }
                }
                continue
            }
            if (line.isEmpty()) {
                if (block.last?.type in textFields) appendText(block, block.last!!.type, "\n")
                continue
            }
            val last = block.last ?: continue
            when (last.type) {
                "choice" -> block.choices[last.index] = "${block.choices[last.index]} $line".trim()
                "meta" -> block.meta[last.key] = "${block.meta[last.key].orEmpty()} $line".trim()
                "answer" -> block.answer = "${block.answer} $line".trim()
                in textFields -> appendText(block, last.type, "\n$line")
            }
        }

        val items = ArrayList<Item>()
        val issues = ArrayList<Issue>()
        blocks.forEachIndexed { index, block ->
            val question = clean(block.question)
            val choices = block.choices.map { clean(it) }.filter { it.isNotEmpty() }
            val rawKey = clean(block.answer)
            val acceptedAll = splitAccepted(block.accepted)
            val problems = ArrayList<String>()
            if (question.isEmpty()) problems.add("Add the question text on a line starting with \"Q:\".")
            else if (question.length < 5) problems.add("The question is too short to make a note.")
            if (block.choices.isNotEmpty() && choices.size < 2) {
                problems.add("Add at least two answer choices, one per line as \"A. …\", \"B. …\".")
            }
            var answer = ""
            var type = ""
            if (choices.isEmpty()) {
                val primary = rawKey.ifEmpty { acceptedAll.firstOrNull().orEmpty() }
                if (primary.isEmpty()) problems.add("Add the key with \"Answer:\", for example \"Answer: 12.5\".")
                else {
                    answer = primary
                    type = "spr"
                }
            } else if (rawKey.isEmpty()) {
                problems.add("Add the key with \"Answer:\" or \"Key:\".")
            } else {
                answer = resolveKey(rawKey, choices)
                if (answer.isEmpty()) {
                    problems.add(
                        "\"${rawKey.take(30)}\" is not one of the choices; use a letter such as B" +
                            (if (choices.size > 1) " or a set such as A, C" else "") + "."
                    )
                } else type = if (answer.contains(",")) "multi" else "mcq"
            }
            val pick = { key: String -> clean(block.meta[key].orEmpty()) }
            val difficulty = pick("difficulty").lowercase()
            if (problems.isEmpty()) {
                items.add(
                    Item(
                        question = question,
                        stimulus = clean(block.stimulus),
                        hint = clean(block.hint),
                        choices = choices,
                        answer = answer,
                        accepted = if (choices.isEmpty()) acceptedAll.filter { !it.equals(answer, true) } else emptyList(),
                        explanation = clean(block.explanation),
                        questionType = type,
                        test = pick("test"),
                        course = pick("course"),
                        skill = pick("skill"),
                        difficulty = if (difficulty in setOf("easy", "medium", "hard")) difficulty else "",
                        unit = if (Regex("^\\d+$").matches(pick("unit"))) pick("unit") else pick("unit")
                    )
                )
            }
            problems.forEach { issues.add(Issue(index, question.take(60), it)) }
        }
        return Result(items, issues)
    }

    private fun setText(block: Block, key: String, value: String) {
        when (key) {
            "stimulus" -> block.stimulus = value
            "explanation" -> block.explanation = value
            "hint" -> block.hint = value
            "accepted" -> block.accepted = value
            "answer" -> block.answer = value
        }
    }

    private fun appendText(block: Block, key: String, value: String) {
        when (key) {
            "question" -> block.question += value
            "stimulus" -> block.stimulus += value
            "explanation" -> block.explanation += value
            "hint" -> block.hint += value
            "accepted" -> block.accepted += value
        }
    }

    fun title(question: String): String {
        val clean = question.replace(Regex("[*_`>#]"), " ").replace(Regex("[\\\\/:*?\"<>|#\\[\\]^]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        return clean.take(60).trim().ifEmpty { "Question" }
    }

    /**
     * One entry per parsed block, named from the question like the plugin's
     * `createQuickAddQuestions`; a repeated title gets a numbered suffix so the
     * paste never overwrites or duplicates an id inside the batch.
     */
    fun entries(items: List<Item>, folder: String = "Questions"): List<NoteImporter.Entry> {
        val used = HashSet<String>()
        return items.map { item ->
            val base = title(item.question)
            var name = base
            var n = 2
            while (!used.add(name.lowercase())) {
                name = "$base $n"
                n++
            }
            NoteImporter.Entry(
                path = if (folder.isBlank()) "$name.md" else "$folder/$name.md",
                text = toNote(item, name)
            )
        }
    }

    /** The note text, in the same properties and headings every app note uses. */
    fun toNote(item: Item, qid: String): String {
        val choices = item.choices.take(8)
        val lines = ArrayList<String>()
        lines.add("---")
        lines.add("question_id: $qid")
        if (item.course.isNotBlank()) lines.add("course: \"${item.course.replace("\"", "\\\"")}\"")
        if (item.unit.isNotBlank()) lines.add("unit: \"${item.unit.replace("\"", "\\\"")}\"")
        if (item.skill.isNotBlank()) lines.add("skill: \"${item.skill.replace("\"", "\\\"")}\"")
        if (item.difficulty.isNotBlank()) lines.add("difficulty: ${item.difficulty}")
        if (item.test.isNotBlank()) lines.add("test: \"${item.test.replace("\"", "\\\"")}\"")
        lines.add("question_type: ${item.questionType.ifEmpty { if (choices.isEmpty()) "spr" else "mcq" }}")
        lines.add("answer: ${if (item.answer.contains(",")) "\"${item.answer}\"" else item.answer}")
        if (item.accepted.isNotEmpty()) {
            lines.add("accepted_answers: [${item.accepted.joinToString(", ") { "\"${it.replace("\"", "\\\"")}\"" }}]")
        }
        lines.add("---")
        lines.add("")
        if (item.stimulus.isNotBlank()) {
            lines.add("## Stimulus")
            lines.add("")
            item.stimulus.split("\n").forEach { lines.add(if (it.isNotEmpty()) "> $it" else ">") }
            lines.add("")
        }
        if (item.hint.isNotBlank()) {
            lines.add("## Hint")
            lines.add("")
            lines.addAll(item.hint.split("\n"))
            lines.add("")
        }
        lines.add("## Question")
        lines.add("")
        lines.add(item.question)
        lines.add("")
        if (choices.isNotEmpty()) {
            lines.add("## Answer Choices")
            lines.add("")
            choices.forEachIndexed { index, choice -> lines.add("- ${LETTERS[index]}. $choice") }
            lines.add("")
        }
        lines.add("## Answer")
        lines.add("")
        lines.add("> [!answer]- Reveal answer")
        lines.add(if (choices.isNotEmpty()) "> **Correct Answer: ${item.answer}**" else "> **Answer: ${item.answer}**")
        lines.add(">")
        item.explanation.split("\n").forEach { lines.add(if (it.isNotEmpty()) "> $it" else ">") }
        lines.add("")
        lines.add("## My Notes")
        lines.add("")
        return lines.joinToString("\n")
    }
}
