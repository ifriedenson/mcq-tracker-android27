package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.SessionState
import com.mcq_tracker.ui.components.CONFIDENCE_LABELS
import com.mcq_tracker.ui.components.ConfidenceRow
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt

/**
 * Obsidian parity: passage/question tabs, one input per question type, the
 * answer-and-confidence gate, the verdict with its explanation and the next
 * review, and the session summary.
 */
@Composable
fun PracticeScreen(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onSubmit: (String, Int) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNext: () -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit,
    onImport: () -> Unit
) {
    when {
        state.mode == null && !state.finished -> StartPanel(onStart, onImport)
        state.empty -> EmptyPanel(onStart, onImport, onExit)
        state.finished -> SummaryPanel(state, onStart, onExit)
        else -> ActivePanel(
            state = state,
            onSubmit = onSubmit,
            onSelfGrade = onSelfGrade,
            onNext = onNext,
            onFlag = onFlag,
            onPause = onPause,
            onExit = onExit
        )
    }
}

@Composable
private fun StartPanel(onStart: (SessionMode, Int, Int?, String?) -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Practice", style = MaterialTheme.typography.displayLarge)
        Text(
            "Due questions come first, then new ones. Every attempt updates the schedule.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Button(
            onClick = { onStart(SessionMode.MIXED, 50, 5, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Start 5 minutes") }
        OutlinedButton(
            onClick = { onStart(SessionMode.MIXED, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("10 questions") }
        OutlinedButton(
            onClick = { onStart(SessionMode.DUE, 50, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Due review") }
        OutlinedButton(
            onClick = { onStart(SessionMode.NEW, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("New questions") }
        OutlinedButton(
            onClick = { onStart(SessionMode.WEAK, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Weakest skill") }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text("Import notes") }
    }
}

@Composable
private fun EmptyPanel(
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onImport: () -> Unit,
    onExit: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Nothing due", style = MaterialTheme.typography.displayLarge)
        Text(
            "There are no questions for this session right now. Practise new questions, or import more notes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Button(
            onClick = { onStart(SessionMode.MIXED, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Practise anyway") }
        OutlinedButton(
            onClick = onImport,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Import notes") }
        TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("Back") }
    }
}

@Composable
private fun SummaryPanel(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onExit: () -> Unit
) {
    val accuracy = if (state.answered == 0) null else state.correctCount.toDouble() / state.answered
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Session complete", style = MaterialTheme.typography.displayLarge)
        SectionCard(state.label.ifBlank { "Session" }) {
            Text(
                "${state.answered} answered · ${state.correctCount} correct",
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                accuracy?.let { "${(it * 100).roundToInt()}% accuracy" } ?: "No answers yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Button(
            onClick = onExit,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Done") }
        OutlinedButton(
            onClick = { onExit(); onStart(SessionMode.MIXED, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Start another session") }
    }
}

@Composable
private fun ActivePanel(
    state: SessionState,
    onSubmit: (String, Int) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNext: () -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit
) {
    val q = state.current ?: return
    var picked by remember(q.id) { mutableStateOf(emptySet<String>()) }
    var typed by remember(q.id) { mutableStateOf("") }
    var picks by remember(q.id) { mutableStateOf(emptyMap<Int, Int>()) }
    var confidence by remember(q.id) { mutableStateOf(0) }
    var tab by remember(q.id) { mutableStateOf(if (q.stimulus.isNotBlank()) 0 else 1) }
    var showHint by remember(q.id) { mutableStateOf(false) }
    val submitted = state.verdict != null || state.awaitingSelfGrade

    fun chosen(): String = when (q.questionType) {
        QuestionMode.MCQ, QuestionMode.TF -> picked.firstOrNull().orEmpty()
        QuestionMode.MULTI -> picked.sorted().joinToString(",")
        QuestionMode.MATCH -> q.pairs.indices.joinToString(",", "[", "]") { (picks[it] ?: -1).toString() }
        else -> typed.trim()
    }

    val matchingComplete = q.questionType != QuestionMode.MATCH || (q.pairs.isNotEmpty() && picks.size == q.pairs.size)
    val canSubmit = !submitted && confidence > 0 && chosen().isNotBlank() && matchingComplete

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16, vertical = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${state.index + 1} / ${state.total}", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            state.remainingSec?.let { seconds ->
                Text(clock(seconds), style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onPause) {
                    Icon(
                        if (state.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = if (state.paused) "Resume timer" else "Pause timer"
                    )
                }
            }
            IconButton(onClick = onFlag) {
                Icon(
                    Icons.Outlined.Flag,
                    contentDescription = if (q.flagged) "Unflag question" else "Flag question",
                    tint = if (q.flagged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onExit) { Text("End") }
        }

        if (q.stimulus.isNotBlank()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Passage") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Question") })
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            if (q.stimulus.isNotBlank() && tab == 0) {
                Text(q.stimulus, style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    listOf(QuestionMode.label(q.questionType), q.skill.ifBlank { "Untagged" }, q.difficulty)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    q.stem.ifBlank { "Question ${q.id}" },
                    style = MaterialTheme.typography.titleMedium
                )

                if (q.hint.isNotBlank()) {
                    TextButton(onClick = { showHint = !showHint }) {
                        Text(if (showHint) "Hide hint" else "Show hint")
                    }
                    if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium)
                }

                when (q.questionType) {
                    QuestionMode.MCQ, QuestionMode.MULTI -> {
                        if (q.choices.isEmpty()) {
                            OutlinedTextField(
                                value = typed,
                                onValueChange = { typed = it },
                                enabled = !submitted,
                                singleLine = true,
                                label = { Text("Your answer") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            q.choices.forEach { choice ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .heightIn(min = McqSpacing.touchMin)
                                        .selectable(
                                            selected = choice.letter in picked,
                                            enabled = !submitted,
                                            onClick = {
                                                picked = if (q.questionType == QuestionMode.MULTI) {
                                                    if (choice.letter in picked) picked - choice.letter
                                                    else picked + choice.letter
                                                } else {
                                                    setOf(choice.letter)
                                                }
                                            }
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (q.questionType == QuestionMode.MULTI) {
                                        Checkbox(
                                            checked = choice.letter in picked,
                                            onCheckedChange = null,
                                            enabled = !submitted
                                        )
                                    } else {
                                        RadioButton(
                                            selected = choice.letter in picked,
                                            onClick = null,
                                            enabled = !submitted
                                        )
                                    }
                                    Text(
                                        "${choice.letter} · ${choice.text}",
                                        modifier = Modifier.padding(start = McqSpacing.s8)
                                    )
                                }
                            }
                        }
                    }
                    QuestionMode.TF -> {
                        val labels = AnswerTypes.trueFalseLabels(q.choices)
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            labels.forEach { label ->
                                FilterChip(
                                    selected = label.letter in picked,
                                    enabled = !submitted,
                                    onClick = { picked = setOf(label.letter) },
                                    label = { Text(label.text) }
                                )
                            }
                        }
                    }
                    QuestionMode.MATCH -> {
                        q.pairs.forEachIndexed { index, pair ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                            ) {
                                Text(pair.first, modifier = Modifier.weight(1f))
                                var open by remember(q.id, index) { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(
                                        onClick = { open = true },
                                        enabled = !submitted,
                                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                                    ) {
                                        Text(
                                            picks[index]?.let { q.pairs.getOrNull(it)?.second } ?: "Choose",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                        q.pairs.forEachIndexed { optionIndex, option ->
                                            DropdownMenuItem(
                                                text = { Text(option.second) },
                                                onClick = {
                                                    picks = picks + (index to optionIndex)
                                                    open = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it },
                            enabled = !submitted,
                            singleLine = true,
                            label = { Text(if (q.answer.isBlank()) "Your answer (no key on this note)" else "Your answer") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ConfidenceRow(
                    selected = confidence,
                    enabled = !submitted,
                    onSelect = { confidence = it }
                )

                state.verdict?.let { verdict ->
                    VerdictCard(verdict, q.answer, q.explanation, state.nextReview)
                }
                if (state.awaitingSelfGrade) {
                    SectionCard("No answer key") {
                        Text(
                            "This note has no answer key, so grade this attempt yourself.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            Button(onClick = { onSelfGrade(true) }) { Text("I was right") }
                            OutlinedButton(onClick = { onSelfGrade(false) }) { Text("I was wrong") }
                        }
                    }
                }
            }
        }

        Column(Modifier.padding(McqSpacing.s16)) {
            when {
                state.awaitingSelfGrade -> Unit
                state.verdict == null -> Button(
                    onClick = { onSubmit(chosen(), confidence) },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        if (confidence == 0) "Choose how sure you are"
                        else "Submit"
                    )
                }
                else -> Button(
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(if (state.index + 1 >= state.total) "Finish" else "Next question") }
            }
        }
    }
}

@Composable
private fun VerdictCard(verdict: GradedAnswer, answer: String, explanation: String, nextReview: String?) {
    val container = if (verdict.correct) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    Card(colors = CardDefaults.cardColors(containerColor = container), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(if (verdict.correct) "Correct" else "Incorrect", style = MaterialTheme.typography.titleMedium)
            if (verdict.expected.isNotBlank()) {
                Text("Answer: ${verdict.expected}", style = MaterialTheme.typography.bodyMedium)
            }
            if (verdict.reason.isNotBlank()) {
                Text(verdict.reason, style = MaterialTheme.typography.bodyMedium)
            }
            if (explanation.isNotBlank()) {
                Text(explanation, style = MaterialTheme.typography.bodyMedium)
            }
            nextReview?.let {
                Text(
                    "Next review ${it}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

private fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
