package com.mcq_tracker.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.MissReasons
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.ResultDetails
import com.mcq_tracker.domain.SummaryLine

/**
 * The domain hands out string keys, not finished sentences. These helpers turn
 * a key into words in the user's language, so one key serves every screen.
 */

private val MODE_KEYS = mapOf(
    "mode_mcq" to R.string.mode_mcq,
    "mode_multi" to R.string.mode_multi,
    "mode_tf" to R.string.mode_tf,
    "mode_spr" to R.string.mode_spr,
    "mode_match" to R.string.mode_match,
    "mode_self" to R.string.mode_self,
)

@Composable
fun modeLabel(mode: String): String = stringResource(MODE_KEYS.getValue(QuestionMode.label(mode)))

private val MISS_KEYS = mapOf(
    "miss_careless" to R.string.miss_careless,
    "miss_content_gap" to R.string.miss_content_gap,
    "miss_misread" to R.string.miss_misread,
    "miss_ran_out_of_time" to R.string.miss_ran_out_of_time,
    "miss_guessed" to R.string.miss_guessed,
    "miss_setup_error" to R.string.miss_setup_error,
    "miss_algebra_arithmetic_slip" to R.string.miss_algebra_arithmetic_slip,
    "miss_unit_error" to R.string.miss_unit_error,
    "miss_sign_error" to R.string.miss_sign_error,
    "miss_wrong_formula" to R.string.miss_wrong_formula,
)

/** A stored reason id keeps its value; only the chip text is translated. */
@Composable
fun missReasonLabel(id: String): String {
    val res = MISS_KEYS[MissReasons.labelKey(id)] ?: return id
    return stringResource(res)
}

private val TAG_KEYS = mapOf(
    "tag_your_answer_correct" to R.string.tag_your_answer_correct,
    "tag_correct_answer" to R.string.tag_correct_answer,
    "tag_your_answer" to R.string.tag_your_answer,
)

@Composable
fun choiceTag(tag: String): String =
    if (tag.isBlank()) "" else stringResource(TAG_KEYS.getValue(tag))

@Composable
fun summaryLine(line: SummaryLine): String {
    val args = line.args.map { arg ->
        when (arg) {
            ResultDetails.BLANK -> stringResource(R.string.result_blank)
            ResultDetails.NOT_STORED -> stringResource(R.string.result_not_stored)
            else -> arg
        }
    }
    return when (line.key) {
        "result_multi_summary" -> stringResource(R.string.result_multi_summary, args[0], args[1])
        "result_tf_summary" -> stringResource(R.string.result_tf_summary, args[0], args[1])
        "result_spr_summary" -> stringResource(R.string.result_spr_summary, args[0], args[1])
        "result_self_summary" -> stringResource(R.string.result_self_summary, args[0])
        else -> args.joinToString(" · ")
    }
}

/** The two canonical words stay in the domain; the buttons show the local word. */
@Composable
fun trueFalseLabel(text: String): String = when (text) {
    "True" -> stringResource(R.string.answer_true)
    "False" -> stringResource(R.string.answer_false)
    else -> text
}

private val GRADING_KEYS = mapOf(
    "grading_exact_text" to R.string.grading_exact_text,
    "grading_equivalent" to R.string.grading_equivalent,
    "grading_no_answer" to R.string.grading_no_answer,
    "grading_text_answer" to R.string.grading_text_answer,
    "grading_unreadable" to R.string.grading_unreadable,
    "grading_no_match" to R.string.grading_no_match,
    "grading_missing" to R.string.grading_missing,
    "grading_extra" to R.string.grading_extra,
    "grading_choose_tf" to R.string.grading_choose_tf,
    "grading_range_units" to R.string.grading_range_units,
    "grading_unit_dimension" to R.string.grading_unit_dimension,
    "grading_unit_unknown" to R.string.grading_unit_unknown,
    "grading_cannot_compare" to R.string.grading_cannot_compare,
    "grading_inside_range" to R.string.grading_inside_range,
    "grading_outside_range" to R.string.grading_outside_range,
    "grading_stored_unit_bad" to R.string.grading_stored_unit_bad,
    "grading_exact_match" to R.string.grading_exact_match,
    "grading_within_tolerance" to R.string.grading_within_tolerance,
    "grading_not_equal" to R.string.grading_not_equal,
)

/**
 * The reason on screen. The stored English reason stays for the export file and
 * is the fallback when a sentence has no key yet.
 */
@Composable
fun gradingReason(answer: GradedAnswer): String {
    if (answer.reasonKey == "grading_sigfigs_exact" || answer.reasonKey == "grading_sigfigs_min") {
        val id = if (answer.reasonKey == "grading_sigfigs_exact") R.plurals.grading_sigfigs_exact
        else R.plurals.grading_sigfigs_min
        val count = answer.reasonArgs.firstOrNull()?.toIntOrNull() ?: 1
        return pluralStringResource(
            id,
            count,
            count,
            answer.reasonArgs.getOrElse(1) { "" },
            answer.reasonArgs.getOrElse(2) { "" }
        )
    }
    val res = GRADING_KEYS[answer.reasonKey] ?: return answer.reason
    val args = answer.reasonArgs
    return when (args.size) {
        0 -> stringResource(res)
        1 -> stringResource(res, args[0])
        else -> stringResource(res, args[0], args[1])
    }
}

private val SESSION_KEYS = mapOf(
    "session_study_plan" to R.string.session_study_plan,
    "session_cram" to R.string.session_cram,
    "session_today" to R.string.session_today,
    "session_due_queue" to R.string.session_due_queue,
)

/** A session label is either a key from the table or text the user typed. */
@Composable
fun sessionLabel(label: String): String {
    val res = SESSION_KEYS[label] ?: return label
    return stringResource(res)
}
