package com.mcq_tracker.domain

/**
 * Port of the plugin's `inferMode`: decide how to present and grade a note even
 * when `question_type` is free text such as "Multiple choice (4 choices)".
 */
object QuestionMode {
    const val MCQ = "mcq"
    const val MULTI = "multi"
    const val TF = "tf"
    const val SPR = "spr"
    const val MATCH = "match"
    const val SELF = "self"

    fun infer(declared: String, key: String, choices: List<Choice>, pairs: List<Pair<String, String>>): String {
        val d = declared.lowercase()
        if (Regex("match|pair").containsMatchIn(d) && pairs.size >= 2) return MATCH
        if (key.isBlank()) return SELF
        val letter = Regex("^[A-H]$", RegexOption.IGNORE_CASE).matches(key.trim())
        if (Regex("spr|student.?produced|grid.?in|free.?response|short.?answer|numeric|fill").containsMatchIn(d)) return SPR
        if (Regex("select.?all|sata|multi(?:ple)?[ _-]?select|multi.?answer|checkbox").containsMatchIn(d)) return MULTI
        if (Regex("true[ _-]?false|boolean|(^|\\W)tf(\\W|$)").containsMatchIn(d)) return TF
        if (Regex("mcq|multiple|choice|select").containsMatchIn(d)) {
            return if (AnswerTypes.parseChoiceSet(key).size > 1) MULTI else if (letter) MCQ else SELF
        }
        if (AnswerTypes.parseChoiceSet(key).size > 1) return MULTI
        if (AnswerTypes.isTrueFalseChoices(choices)) return TF
        // Only a full word infers true/false without choices: a bare "F" is a
        // normal multiple-choice key, and "1" is a numeric answer.
        if (choices.isEmpty() && Regex("^(true|false|yes|no)$", RegexOption.IGNORE_CASE).matches(key.trim())) return TF
        if (letter) return MCQ
        return SELF
    }

    /** Human-readable label for the mode, used on cards and result lines. */
    fun label(mode: String): String = when (mode) {
        MULTI -> "Select all"
        TF -> "True/False"
        SPR -> "Written"
        MATCH -> "Matching"
        SELF -> "Self-graded"
        else -> "Multiple choice"
    }
}
