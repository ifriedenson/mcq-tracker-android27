package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/** One choice on the review row, with the tag the plugin paints on it. */
data class ChoiceReview(
    val letter: String,
    val text: String,
    val isKey: Boolean,
    val isMine: Boolean
) {
    /** `practice-view.js:3341`: key and pick, key only, pick only. A string key. */
    val tag: String
        get() = when {
            isKey && isMine -> "tag_your_answer_correct"
            isKey -> "tag_correct_answer"
            isMine -> "tag_your_answer"
            else -> ""
        }
}

/** One matching pair reviewed after the attempt. */
data class MatchReview(val left: String, val correctRight: String, val picked: String) {
    val right: Boolean
        get() = picked.isNotEmpty() &&
            Matching.normalizeTextAnswer(picked) == Matching.normalizeTextAnswer(correctRight)
}

/**
 * Port of the review block in `practice-view.js:3314-3362`: the choices with
 * "Your answer"/"Correct answer" tags, the summary line per mode, the matching
 * rows, and the time taken against the note's target.
 */
/** One summary sentence as a string key plus its values. */
data class SummaryLine(val key: String, val args: List<String>)

data class ResultDetail(
    val choices: List<ChoiceReview> = emptyList(),
    val summary: SummaryLine? = null,
    val matches: List<MatchReview> = emptyList(),
    val numericNote: String? = null,
    val timeLine: String,
    val targetClock: String? = null
) {
    val hasAnswer: Boolean
        get() = choices.isNotEmpty() || matches.isNotEmpty() || summary != null || numericNote != null
}

object ResultDetails {
    fun of(
        question: QuestionEntity,
        graded: GradedAnswer,
        chosen: String,
        seconds: Int,
        targetSeconds: Int
    ): ResultDetail {
        val mode = question.questionType
        val keySet = AnswerTypes.parseChoiceSet(question.answer)
        val mineSet = AnswerTypes.parseChoiceSet(chosen)
        val tfKey = if (mode == QuestionMode.TF) AnswerTypes.normalizeTrueFalse(question.answer, question.choices) else ""
        val tfMine = if (mode == QuestionMode.TF) AnswerTypes.normalizeTrueFalse(chosen, question.choices) else ""

        val choices = question.choices.map { choice ->
            val isKey = when (mode) {
                QuestionMode.TF -> {
                    val word = AnswerTypes.normalizeTrueFalse(choice.text, question.choices)
                    word.isNotEmpty() && word == tfKey
                }
                QuestionMode.MCQ, QuestionMode.MULTI -> choice.letter.uppercase() in keySet
                else -> false
            }
            val isMine = when (mode) {
                QuestionMode.TF -> {
                    val word = AnswerTypes.normalizeTrueFalse(choice.text, question.choices)
                    word.isNotEmpty() && word == tfMine
                }
                QuestionMode.MCQ, QuestionMode.MULTI -> choice.letter.uppercase() in mineSet
                else -> false
            }
            ChoiceReview(choice.letter, choice.text, isKey, isMine)
        }

        val summary = when {
            mode == QuestionMode.MULTI ->
                SummaryLine("result_multi_summary", listOf(formatSet(keySet), formatSet(mineSet)))
            mode == QuestionMode.TF && question.choices.isEmpty() ->
                SummaryLine(
                    "result_tf_summary",
                    listOf(chosen.ifBlank { BLANK }, tfKey.ifBlank { question.answer })
                )
            mode == QuestionMode.SPR ->
                SummaryLine(
                    "result_spr_summary",
                    listOf(chosen.ifBlank { BLANK }, question.answer.ifBlank { NOT_STORED })
                )
            mode == QuestionMode.SELF && question.answer.isNotBlank() ->
                SummaryLine("result_self_summary", listOf(question.answer))
            else -> null
        }

        val matches = if (mode == QuestionMode.MATCH) {
            val picks = Matching.parsePicks(chosen)
            question.pairs.mapIndexed { index, pair ->
                val at = picks.getOrNull(index) ?: -1
                val picked = if (at in question.pairs.indices) question.pairs[at].second.trim() else ""
                MatchReview(pair.first, pair.second, picked)
            }
        } else {
            emptyList()
        }

        val numericNote = if (mode == QuestionMode.SPR) {
            // The reason is shown as a translated line beside this note.
            graded.interpreted.ifBlank { null }
        } else {
            null
        }

        return ResultDetail(
            choices = choices,
            summary = summary,
            matches = matches,
            numericNote = numericNote,
            timeLine = timeLine(seconds, targetSeconds),
            targetClock = targetClock(targetSeconds)
        )
    }

    /** Keys for the two placeholders a summary line can carry. */
    const val BLANK = "result_blank"
    const val NOT_STORED = "result_not_stored"

    /** `fmtClock` from `src/util.js:23`. */
    fun timeLine(seconds: Int, targetSeconds: Int): String = clock(seconds)

    /** The note's target clock, or null when it has none. */
    fun targetClock(targetSeconds: Int): String? =
        if (targetSeconds > 0) clock(targetSeconds) else null

    fun clock(seconds: Int): String = "%d:%02d".format(maxOf(0, seconds) / 60, maxOf(0, seconds) % 60)

    private fun formatSet(letters: List<String>): String =
        if (letters.isEmpty()) BLANK else AnswerTypes.formatChoiceSet(letters)
}
