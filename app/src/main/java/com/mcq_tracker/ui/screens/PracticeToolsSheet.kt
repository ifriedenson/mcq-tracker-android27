package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import android.content.Intent
import android.net.Uri
import com.mcq_tracker.R
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.PracticeMiniReference
import com.mcq_tracker.domain.PracticeTools
import com.mcq_tracker.domain.ReferenceCalculator
import com.mcq_tracker.ui.tokens.McqSpacing

/** Calculator state lives with the practice question, as the plugin's `this.calc` does. */
internal class PracticeCalculatorState {
    var expression by mutableStateOf("")
    var mode by mutableStateOf("basic")
    var result by mutableStateOf("")
    var error by mutableStateOf("")

    fun token(value: String) {
        expression = ReferenceCalculator.appendToken(expression, value)
        if (value == "C" || value == "⌫") {
            result = ""
            error = ""
        }
    }

    fun evaluate() {
        val evaluated = ReferenceCalculator.evaluate(expression)
        result = if (evaluated.ok) evaluated.text else ""
        error = if (evaluated.ok) "" else evaluated.error
    }
}

/** The catalogue stores keys; these maps turn them into the user's language. */
private val TOOL_LABELS = mapOf(
    "timer" to R.string.practice_tool_timer_label,
    "eliminator" to R.string.practice_tool_eliminator_label,
    "highlights" to R.string.practice_tool_highlights_label,
    "lineReader" to R.string.practice_tool_line_reader_label,
    "calculator" to R.string.practice_tool_calculator_label,
    "reference" to R.string.practice_tool_reference_label,
    "review" to R.string.practice_tool_review_label,
    "navigator" to R.string.practice_tool_navigator_label,
    "zoom" to R.string.practice_tool_zoom_label,
    "contrast" to R.string.practice_tool_contrast_label,
    "expand" to R.string.practice_tool_expand_label,
    "help" to R.string.practice_tool_help_label,
)

private val SHORTCUT_LABELS = mapOf(
    "F1" to R.string.practice_shortcut_help,
    "Ctrl/⌘ + Alt + C" to R.string.practice_shortcut_calculator,
    "Ctrl/⌘ + Alt + R" to R.string.practice_shortcut_reference,
    "Ctrl/⌘ + Alt + G" to R.string.practice_shortcut_navigator,
    "Ctrl/⌘ + Alt + Shift + D" to R.string.practice_shortcut_help_directions,
    "Ctrl/⌘ + Alt + T" to R.string.practice_shortcut_timer,
    "Ctrl/⌘ + Alt + V" to R.string.practice_shortcut_review,
    "Ctrl/⌘ + Alt + O" to R.string.practice_shortcut_eliminator,
    "Ctrl/⌘ + L" to R.string.practice_shortcut_line_reader,
    "Ctrl/⌘ + H" to R.string.practice_shortcut_highlights,
    "Ctrl/⌘ + Plus" to R.string.practice_shortcut_zoom_in,
    "Ctrl/⌘ + Minus" to R.string.practice_shortcut_zoom_out,
    "Ctrl/⌘ + 0" to R.string.practice_shortcut_zoom_reset,
)

private val REF_GROUP_KEYS = mapOf(
    "ref_group_area" to R.string.ref_group_area,
    "ref_group_volume" to R.string.ref_group_volume,
    "ref_group_right_triangles" to R.string.ref_group_right_triangles,
    "ref_group_angles" to R.string.ref_group_angles,
    "ref_group_quadratics" to R.string.ref_group_quadratics,
    "ref_group_exponents" to R.string.ref_group_exponents,
    "ref_group_statistics" to R.string.ref_group_statistics,
)

private val REF_ITEM_KEYS = mapOf(
    "ref_area_circle" to R.string.ref_area_circle,
    "ref_circumference" to R.string.ref_circumference,
    "ref_area_rectangle" to R.string.ref_area_rectangle,
    "ref_area_triangle" to R.string.ref_area_triangle,
    "ref_area_trapezoid" to R.string.ref_area_trapezoid,
    "ref_arc_length" to R.string.ref_arc_length,
    "ref_area_sector" to R.string.ref_area_sector,
    "ref_rect_solid" to R.string.ref_rect_solid,
    "ref_cylinder" to R.string.ref_cylinder,
    "ref_sphere" to R.string.ref_sphere,
    "ref_cone" to R.string.ref_cone,
    "ref_pyramid" to R.string.ref_pyramid,
    "ref_pythagoras" to R.string.ref_pythagoras,
    "ref_triangle_45" to R.string.ref_triangle_45,
    "ref_triangle_30" to R.string.ref_triangle_30,
    "ref_triangle_angles" to R.string.ref_triangle_angles,
    "ref_circle_angles" to R.string.ref_circle_angles,
    "ref_degrees_radians" to R.string.ref_degrees_radians,
    "ref_quadratic_formula" to R.string.ref_quadratic_formula,
    "ref_discriminant" to R.string.ref_discriminant,
    "ref_vertex" to R.string.ref_vertex,
    "ref_product_rule" to R.string.ref_product_rule,
    "ref_power_rule" to R.string.ref_power_rule,
    "ref_exp_growth" to R.string.ref_exp_growth,
    "ref_exp_decay" to R.string.ref_exp_decay,
    "ref_mean" to R.string.ref_mean,
    "ref_probability" to R.string.ref_probability,
    "ref_rate" to R.string.ref_rate,
)

private val DIRECTION_LABELS = mapOf(
    "practice_directions_1" to R.string.practice_directions_1,
    "practice_directions_2" to R.string.practice_directions_2,
    "practice_directions_3" to R.string.practice_directions_3,
    "practice_directions_4" to R.string.practice_directions_4,
    "practice_directions_5" to R.string.practice_directions_5,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PracticeToolsSheet(
    question: QuestionEntity,
    tool: String?,
    onSelectTool: (String) -> Unit,
    onClose: () -> Unit,
    timerHidden: Boolean,
    eliminator: Boolean,
    onClearCrossed: () -> Unit,
    crossed: Set<String>,
    zoom: Int,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    contrast: Boolean,
    expand: Boolean,
    lineReader: Boolean,
    flagged: Boolean,
    questions: List<QuestionEntity>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    calculator: PracticeCalculatorState,
    onBreak: () -> Unit,
    visited: Set<String>,
    showAllQuestions: Boolean,
    onToggleAllQuestions: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var openError by remember { mutableStateOf("") }
    val openFailed = stringResource(R.string.practice_open_note_failed)

    fun openNote(uriText: String) {
        openError = ""
        val uri = Uri.parse(uriText)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, context.contentResolver.getType(uri) ?: "text/plain")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            openError = openFailed
        }
    }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = McqSpacing.s16)
                .padding(bottom = McqSpacing.s24),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.practice_tools_title), style = MaterialTheme.typography.titleMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text(stringResource(R.string.practice_tools_close)) }
            }

            PracticeTools.TOOLS.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    pair.forEach { item ->
                        val active = when (item.id) {
                            "timer" -> timerHidden
                            "eliminator" -> eliminator
                            "lineReader" -> lineReader
                            "contrast" -> contrast
                            "expand" -> expand
                            "review" -> flagged
                            "zoom" -> zoom != 100
                            else -> tool == item.id
                        }
                        FilterChip(
                            selected = active,
                            enabled = item.id != "expand" || question.stimulus.isNotBlank(),
                            onClick = { onSelectTool(item.id) },
                            label = {
                                Text(
                                    if (item.id == "timer" && timerHidden) {
                                        stringResource(R.string.practice_tools_show_timer)
                                    } else {
                                        stringResource(TOOL_LABELS.getValue(item.id))
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                }
            }

            // The plugin's unscheduled break sits with the tools, not in an overflow menu,
            // and it never spends a question from the queue.
            OutlinedButton(
                onClick = onBreak,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(stringResource(R.string.practice_tool_break_label))
            }
            if (question.sourceUri.isBlank()) {
                Text(
                    stringResource(R.string.practice_no_source_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                OutlinedButton(
                    onClick = { openNote(question.sourceUri) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(stringResource(R.string.practice_open_note))
                }
            }
            if (openError.isNotBlank()) {
                Text(
                    openError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (tool != null) {
                HorizontalDivider(Modifier.padding(vertical = McqSpacing.s8))
                ToolPanel(
                    question = question,
                    tool = tool,
                    crossed = crossed,
                    onClearCrossed = onClearCrossed,
                    zoom = zoom,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                    onZoomReset = onZoomReset,
                    questions = questions,
                    currentIndex = currentIndex,
                    onJump = onJump,
                    calculator = calculator,
                    visited = visited,
                    showAllQuestions = showAllQuestions,
                    onToggleAllQuestions = onToggleAllQuestions
                )
            }
        }
    }
}

@Composable
private fun ToolPanel(
    question: QuestionEntity,
    tool: String,
    crossed: Set<String>,
    onClearCrossed: () -> Unit,
    zoom: Int,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomReset: () -> Unit,
    questions: List<QuestionEntity>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    calculator: PracticeCalculatorState,
    visited: Set<String>,
    showAllQuestions: Boolean,
    onToggleAllQuestions: () -> Unit,
) {
    when (tool) {
        "eliminator" -> {
            Text(
                if (crossed.isEmpty()) {
                    stringResource(R.string.practice_eliminator_empty)
                } else {
                    stringResource(
                        R.string.practice_eliminator_crossed,
                        crossed.sorted().joinToString(", ")
                    )
                },
                style = MaterialTheme.typography.bodySmall
            )
            if (crossed.isNotEmpty()) {
                OutlinedButton(onClick = onClearCrossed) {
                    Text(
                        pluralStringResource(
                            R.plurals.practice_eliminator_bring_back,
                            crossed.size,
                            crossed.size
                        )
                    )
                }
            }
        }
        "highlights" -> {
            Text(
                stringResource(R.string.practice_highlights_unavailable),
                style = MaterialTheme.typography.bodySmall
            )
        }
        "calculator" -> CalculatorPanel(calculator)
        "reference" -> ReferencePanel(question)
        "navigator" -> NavigatorPanel(
            questions = questions,
            currentIndex = currentIndex,
            onJump = onJump,
            visited = visited,
            showAllQuestions = showAllQuestions,
            onToggleAllQuestions = onToggleAllQuestions
        )
        "zoom" -> {
            Text(
                stringResource(R.string.practice_zoom_size, zoom),
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = onZoomOut, enabled = zoom > PracticeTools.ZOOM_MIN) {
                    Text(stringResource(R.string.practice_zoom_out))
                }
                OutlinedButton(onClick = onZoomIn, enabled = zoom < PracticeTools.ZOOM_MAX) {
                    Text(stringResource(R.string.practice_zoom_in))
                }
            }
            TextButton(onClick = onZoomReset, enabled = zoom != 100) {
                Text(stringResource(R.string.practice_zoom_reset))
            }
            Text(
                stringResource(R.string.practice_zoom_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        "help" -> {
            Text(
                stringResource(R.string.practice_help_intro),
                style = MaterialTheme.typography.bodySmall
            )
            PracticeTools.DIRECTIONS.forEach { line ->
                Text(stringResource(DIRECTION_LABELS.getValue(line)), style = MaterialTheme.typography.bodySmall)
            }
            Text(
                stringResource(R.string.practice_help_shortcuts_title),
                style = MaterialTheme.typography.titleSmall
            )
            PracticeTools.SHORTCUTS.forEach { row ->
                Column(Modifier.fillMaxWidth()) {
                    Text(row.keys, style = MaterialTheme.typography.labelMedium)
                    Text(
                        stringResource(SHORTCUT_LABELS.getValue(row.keys)),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Text(
                stringResource(R.string.practice_help_shortcuts_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun CalculatorPanel(calculator: PracticeCalculatorState) {
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        FilterChip(
            selected = calculator.mode == "basic",
            onClick = { calculator.mode = "basic" },
            label = { Text(stringResource(R.string.practice_calc_basic)) }
        )
        FilterChip(
            selected = calculator.mode == "scientific",
            onClick = { calculator.mode = "scientific" },
            label = { Text(stringResource(R.string.practice_calc_scientific)) }
        )
    }
    OutlinedTextField(
        value = calculator.expression,
        onValueChange = { calculator.expression = it },
        label = { Text(stringResource(R.string.practice_calc_expression)) },
        placeholder = { Text(stringResource(R.string.practice_calc_placeholder)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        calculator.error.ifBlank { calculator.result.ifBlank { "0" } },
        style = MaterialTheme.typography.titleMedium,
        color = if (calculator.error.isNotBlank()) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurface
    )
    val keys = if (calculator.mode == "scientific") {
        ReferenceCalculator.SCIENTIFIC_KEYS + ReferenceCalculator.BASIC_KEYS
    } else {
        ReferenceCalculator.BASIC_KEYS
    }
    keys.forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            row.forEach { token ->
                if (token == "=") {
                    Button(
                        onClick = { calculator.evaluate() },
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(token) }
                } else {
                    OutlinedButton(
                        onClick = { calculator.token(token) },
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(token) }
                }
            }
        }
    }
}

@Composable
private fun ReferencePanel(question: QuestionEntity) {
    Text(
        stringResource(R.string.practice_reference_intro),
        style = MaterialTheme.typography.bodySmall
    )
    val sheet = PracticeMiniReference.forQuestion(question)
    if (sheet == null) {
        Text(stringResource(R.string.practice_reference_unavailable))
        return
    }
    Text(
        stringResource(R.string.practice_reference_sheet_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    sheet.groups.forEach { group ->
        Text(
            stringResource(REF_GROUP_KEYS.getValue(group.group)),
            style = MaterialTheme.typography.titleSmall
        )
        group.items.forEach { item ->
            Row(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(REF_ITEM_KEYS.getValue(item.name)),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                Text(item.formula, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.25f))
            }
        }
    }
}

@Composable
private fun NavigatorPanel(
    questions: List<QuestionEntity>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    visited: Set<String>,
    showAllQuestions: Boolean,
    onToggleAllQuestions: () -> Unit,
) {
    val answered = questions.count { it.attempts > 0 }
    val skipped = questions.indices.count { it != currentIndex && questions[it].attempts == 0 }
    val flagged = questions.count { it.flagged }
    Text(
        stringResource(R.string.practice_navigator_counts, answered, flagged, skipped, questions.size),
        style = MaterialTheme.typography.bodySmall
    )
    // The plugin's menu lists the paths the user opened; the whole queue is one tap away.
    Text(
        stringResource(
            if (showAllQuestions) R.string.practice_navigator_filter_all
            else R.string.practice_navigator_filter_visited
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextButton(onClick = onToggleAllQuestions) {
        Text(
            stringResource(
                if (showAllQuestions) R.string.practice_navigator_show_visited
                else R.string.practice_navigator_show_all
            )
        )
    }
    val visible = PracticeTools.visibleIndexes(questions.map { it.id }, visited, showAllQuestions)
    if (visible.isEmpty()) {
        Text(stringResource(R.string.practice_navigator_none_visited), style = MaterialTheme.typography.bodySmall)
    }
    visible.forEach { index ->
        val item = questions[index]
        val status = when {            item.attempts > 0 -> stringResource(R.string.practice_navigator_answered)
            index == currentIndex -> stringResource(R.string.practice_navigator_now)
            else -> stringResource(R.string.practice_navigator_skipped)
        }
        OutlinedButton(
            onClick = { onJump(index) },
            enabled = index != currentIndex,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                stringResource(
                    R.string.practice_navigator_row,
                    index + 1,
                    item.stem.ifBlank { item.id },
                    status
                ) + if (item.flagged) " · " + stringResource(R.string.practice_navigator_flagged) else "",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    Text(
        stringResource(
            if (questions.size == 1) R.string.practice_navigator_note_one else R.string.practice_navigator_note_many
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}
