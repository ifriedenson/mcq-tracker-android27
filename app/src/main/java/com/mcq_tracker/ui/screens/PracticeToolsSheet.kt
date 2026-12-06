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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = McqSpacing.s16)
                .padding(bottom = McqSpacing.s24),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Testing tools", style = MaterialTheme.typography.titleMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close") }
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
                                    if (item.id == "timer" && timerHidden) "Show timer" else item.label,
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
                    calculator = calculator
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
) {
    when (tool) {
        "eliminator" -> {
            Text(
                if (crossed.isEmpty()) {
                    "Cross out choices you think are wrong. Crossed-out choices can be brought back."
                } else {
                    "Crossed out: ${crossed.sorted().joinToString(", ")}. Tap a crossed-out choice to bring it back."
                },
                style = MaterialTheme.typography.bodySmall
            )
            if (crossed.isNotEmpty()) {
                OutlinedButton(onClick = onClearCrossed) {
                    Text("Bring back ${crossed.size} crossed out")
                }
            }
        }
        "highlights" -> {
            Text(
                "Highlights & notes needs a live text selection. Android Compose does not expose the selection " +
                    "range this panel needs, so this tool is not available in this build.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        "calculator" -> CalculatorPanel(calculator)
        "reference" -> ReferencePanel(question)
        "navigator" -> NavigatorPanel(questions, currentIndex, onJump)
        "zoom" -> {
            Text("Text size is $zoom%.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = onZoomOut, enabled = zoom > PracticeTools.ZOOM_MIN) {
                    Text("Zoom out")
                }
                OutlinedButton(onClick = onZoomIn, enabled = zoom < PracticeTools.ZOOM_MAX) {
                    Text("Zoom in")
                }
            }
            TextButton(onClick = onZoomReset, enabled = zoom != 100) { Text("Reset to 100%") }
            Text(
                "Zoom applies to the passage and question panes. Ctrl/⌘ with Plus, Minus or 0 does the same.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        "help" -> {
            Text(
                "These tools work offline and are modelled on the Bluebook app. They are not the official test application.",
                style = MaterialTheme.typography.bodySmall
            )
            PracticeTools.DIRECTIONS.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
            Text("Keyboard shortcuts", style = MaterialTheme.typography.titleSmall)
            PracticeTools.SHORTCUTS.forEach { row ->
                Column(Modifier.fillMaxWidth()) {
                    Text(row.keys, style = MaterialTheme.typography.labelMedium)
                    Text(row.label, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "These shortcuts work while a question is open. Space, Enter and Escape stay with the question.",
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
            label = { Text("Basic") }
        )
        FilterChip(
            selected = calculator.mode == "scientific",
            onClick = { calculator.mode = "scientific" },
            label = { Text("Scientific") }
        )
    }
    OutlinedTextField(
        value = calculator.expression,
        onValueChange = { calculator.expression = it },
        label = { Text("Calculator expression") },
        placeholder = { Text("2 + 2") },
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
        "Standard SAT math reference formulas, available offline. The Reference module has longer sheets.",
        style = MaterialTheme.typography.bodySmall
    )
    val sheet = PracticeMiniReference.forQuestion(question)
    if (sheet == null) {
        Text("No question is loaded, so the reference sheet is unavailable.")
        return
    }
    Text(
        PracticeMiniReference.INTRO,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    sheet.groups.forEach { group ->
        Text(group.group, style = MaterialTheme.typography.titleSmall)
        group.items.forEach { item ->
            Row(Modifier.fillMaxWidth()) {
                Text(item.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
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
) {
    val answered = questions.count { it.attempts > 0 }
    val skipped = questions.indices.count { it != currentIndex && questions[it].attempts == 0 }
    val flagged = questions.count { it.flagged }
    Text(
        "$answered answered · $flagged flagged · $skipped skipped · ${questions.size} in this session",
        style = MaterialTheme.typography.bodySmall
    )
    questions.forEachIndexed { index, item ->
        val status = when {
            item.attempts > 0 -> "Answered"
            index == currentIndex -> "Now"
            else -> "Skipped"
        }
        OutlinedButton(
            onClick = { onJump(index) },
            enabled = index != currentIndex,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "${index + 1}. ${item.stem.ifBlank { item.id }} · $status" +
                    if (item.flagged) " · Flagged" else "",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    Text(
        if (questions.size == 1) "Questions you have opened in this practice session."
        else "Questions come from this practice session.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}
