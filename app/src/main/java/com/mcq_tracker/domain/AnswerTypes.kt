package com.mcq_tracker.domain

/** One answer choice of a note: its letter and its text. */
data class Choice(val letter: String, val text: String)

/** The full result of comparing a select-all answer with its key. */
data class ChoiceSelection(
    val correct: Boolean,
    val keySet: List<String>,
    val selected: List<String>,
    val missing: List<String>,
    val extra: List<String>,
    val interpreted: String
)

/**
 * Port of the plugin's `src/answer-types.js`: answer keys that are not one
 * letter (true/false, select-all). Everything here is pure text handling and
 * never guesses a value it cannot read.
 */
object AnswerTypes {
    private val TRUE_WORDS = setOf("true", "t", "yes", "y", "1")
    private val FALSE_WORDS = setOf("false", "f", "no", "n", "0")
    private val SINGLE_LETTER = Regex("^[A-Ha-h]$")
    private val LETTER_RUN = Regex("^[A-Ha-h]{2,8}$")

    /** "A, C", "A/C", "A C", "A and C" and "AC" all read as a letter set. */
    fun parseChoiceSet(value: String): List<String> {
        val text = value.trim()
        if (text.isEmpty()) return emptyList()
        val parts = text.split(Regex("[,;/&]|\\band\\b|\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("and", ignoreCase = true) }
        if (parts.isNotEmpty() && parts.all { SINGLE_LETTER.matches(it) }) {
            return parts.map { it.uppercase() }.distinct().sorted()
        }
        if (LETTER_RUN.matches(text)) {
            return text.uppercase().toCharArray().map { it.toString() }.distinct().sorted()
        }
        return emptyList()
    }

    fun formatChoiceSet(letters: List<String>): String =
        letters.map { it.trim().uppercase() }
            .filter { it.matches(Regex("^[A-H]$")) }
            .distinct()
            .sorted()
            .joinToString(", ")

    fun isChoiceSetAnswer(value: String): Boolean = parseChoiceSet(value).size > 1

    /** "True"/"False", or "" when the text is neither. */
    fun trueFalseWord(value: String): String {
        val text = value.trim()
            .replace(Regex("[.!。]+$"), "")
            .lowercase()
        return when {
            text in TRUE_WORDS -> "True"
            text in FALSE_WORDS -> "False"
            else -> ""
        }
    }

    fun isTrueFalseChoices(choices: List<Choice>): Boolean {
        if (choices.size != 2) return false
        val first = trueFalseWord(choices[0].text)
        val second = trueFalseWord(choices[1].text)
        return first.isNotEmpty() && second.isNotEmpty() && first != second
    }

    /**
     * Canonical True/False key. Accepts words (`true`, `T`, `yes`), and a letter
     * (`A`/`B`) mapped through the note's own choices when they are True/False.
     */
    fun normalizeTrueFalse(value: String, choices: List<Choice> = emptyList()): String {
        val direct = trueFalseWord(value)
        if (direct.isNotEmpty()) return direct
        val letters = parseChoiceSet(value)
        if (letters.size == 1) {
            val letter = letters[0]
            val hit = choices.firstOrNull { it.letter.trim().uppercase() == letter }
            val word = if (hit != null) trueFalseWord(hit.text) else ""
            if (word.isNotEmpty()) return word
            if (choices.isEmpty() && letter == "A") return "True"
            if (choices.isEmpty() && letter == "B") return "False"
        }
        return ""
    }

    /** Display labels for the two buttons, keeping whatever wording the note uses. */
    fun trueFalseLabels(choices: List<Choice>): List<Choice> {
        val label = { word: String ->
            val hit = choices.firstOrNull { trueFalseWord(it.text) == word }
            val text = hit?.text?.trim().orEmpty()
            if (text.isNotEmpty()) text else word
        }
        return listOf(Choice("True", label("True")), Choice("False", label("False")))
    }

    /** A key that keeps its declared type readable: canonical set or words. */
    fun normalizeAnswerKey(mode: String, key: String, choices: List<Choice>): String = when (mode) {
        "tf" -> normalizeTrueFalse(key, choices).ifEmpty { key.trim() }
        "multi" -> formatChoiceSet(parseChoiceSet(key)).ifEmpty { key.trim() }
        else -> key.trim()
    }

    /**
     * Set comparison for select-all. Letter keys compare as letters; a free-text
     * key compares as a comma-separated list, so "mitosis, meiosis" still works.
     */
    fun gradeChoiceSelection(key: String, chosen: String): ChoiceSelection {
        val keyLetters = parseChoiceSet(key)
        val chosenLetters = parseChoiceSet(chosen)
        val byLetter = keyLetters.isNotEmpty()
        val expected = if (byLetter) keyLetters else textTokens(key)
        val picked = if (byLetter) chosenLetters else textTokens(chosen)
        val missing = expected.filter { it !in picked }
        val extra = picked.filter { it !in expected }
        return ChoiceSelection(
            correct = expected.isNotEmpty() && missing.isEmpty() && extra.isEmpty(),
            keySet = expected,
            selected = picked,
            missing = missing,
            extra = extra,
            interpreted = picked.joinToString(", ")
        )
    }

    private fun textTokens(value: String): List<String> =
        value.split(Regex("[,;|]")).map { it.trim().lowercase() }.filter { it.isNotEmpty() }
}
