package com.mcq_tracker.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.MissReasons
import com.mcq_tracker.domain.PracticeMiniReference
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuickPractice
import com.mcq_tracker.domain.ResultDetail
import com.mcq_tracker.domain.ResultDetails
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.ui.SessionState
import com.mcq_tracker.ui.components.ConfidenceRow
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt

/**
 * Obsidian parity: passage/question tabs, one input per question type, the
 * answer-and-confidence gate, skip, the cross-out toggle that brings a choice
 * back, the verdict with the plugin's per-choice tags and the session summary.
 */
@Composable
fun PracticeScreen(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onSubmit: (String, Int) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onSetStatus: (String) -> Unit,
    onTagMiss: (String) -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit,
    onImport: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit
) {
    when {
        state.mode == null && !state.finished -> StartPanel(state, onStart, onQuickStart, onImport, onFilters, onTimedTest)
        state.empty -> EmptyPanel(onStart, onImport, onExit)
        state.finished -> SummaryPanel(state, onStart, onExit)
        else -> ActivePanel(
            state = state,
            onSubmit = onSubmit,
            onSelfGrade = onSelfGrade,
            onNext = onNext,
            onSkip = onSkip,
            onSetStatus = onSetStatus,
            onTagMiss = onTagMiss,
            onFlag = onFlag,
            onPause = onPause,
            onExit = onExit
        )
    }
}

@Composable
private fun StartPanel(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onImport: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit
) {
    var byTime by remember { mutableStateOf(true) }
    var minutes by remember { mutableStateOf(5) }
    var count by remember { mutableStateOf(10) }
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
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        SectionCard("Quick Practice") {
            Text(
                "A short session from the due pool, or from everything available when nothing is due.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FilterChip(selected = byTime, onClick = { byTime = true }, label = { Text("By time") })
                FilterChip(selected = !byTime, onClick = { byTime = false }, label = { Text("By count") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (byTime) {
                    QuickPractice.TIME_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = minutes == option,
                            onClick = { minutes = option },
                            label = { Text("$option min") }
                        )
                    }
                } else {
                    QuickPractice.COUNT_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = count == option,
                            onClick = { count = option },
                            label = { Text("$option") }
                        )
                    }
                }
            }
            Button(
                onClick = { onQuickStart(if (byTime) minutes else null, if (byTime) null else count) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start Quick Practice") }
        }

        OutlinedButton(
            onClick = onFilters,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Filters and presets") }
        OutlinedButton(
            onClick = onTimedTest,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Timed test") }

        Text("Or a fixed set", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            onClick = { onStart(SessionMode.MIXED, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("10 mixed questions") }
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
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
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
    onSkip: () -> Unit,
    onSetStatus: (String) -> Unit,
    onTagMiss: (String) -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit
) {
    val q = state.current ?: return
    var confirmExclude by remember(q.id) { mutableStateOf(false) }
    var showSetAside by remember(q.id) { mutableStateOf(false) }
    var picked by remember(q.id) { mutableStateOf(emptySet<String>()) }
    var typed by remember(q.id) { mutableStateOf("") }
    var picks by remember(q.id) { mutableStateOf(emptyMap<Int, Int>()) }
    var crossed by remember(q.id) { mutableStateOf(emptySet<String>()) }
    var confidence by remember(q.id) { mutableStateOf(0) }
    var tab by remember(q.id) { mutableStateOf(if (q.stimulus.isNotBlank()) 0 else 1) }
    var showHint by remember(q.id) { mutableStateOf(false) }
    var showReference by remember(q.id) { mutableStateOf(false) }
    val submitted = state.verdict != null || state.awaitingSelfGrade
    val target = state.targetSeconds
    val overTarget = target > 0 && state.elapsedSec > target
    val optionOrder = remember(q.id) { Matching.shuffleForSeed(q.pairs.indices.toList(), q.id) }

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
            Text(
                ResultDetails.clock(state.elapsedSec),
                style = MaterialTheme.typography.labelLarge,
                color = if (overTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            state.remainingSec?.let { left ->
                Text(
                    " · ${ResultDetails.clock(left)} left",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            IconButton(onClick = onPause) {
                Icon(
                    if (state.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = if (state.paused) "Resume timer" else "Pause timer"
                )
            }
            IconButton(onClick = onFlag) {
                Icon(
                    Icons.Outlined.Flag,
                    contentDescription = if (q.flagged) "Unflag question" else "Flag question",
                    tint = if (q.flagged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
            IconButton(onClick = { showReference = true }) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = "Open reference sheet")
            }
            TextButton(onClick = onExit) { Text("End") }
        }

        state.notice?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = McqSpacing.s16)
            )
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
                                val crossedOut = choice.letter in crossed
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        Modifier.weight(1f)
                                            .heightIn(min = McqSpacing.touchMin)
                                            .selectable(
                                                selected = choice.letter in picked,
                                                enabled = !submitted && !crossedOut,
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
                                                enabled = !submitted && !crossedOut
                                            )
                                        } else {
                                            RadioButton(
                                                selected = choice.letter in picked,
                                                onClick = null,
                                                enabled = !submitted && !crossedOut
                                            )
                                        }
                                        Text(
                                            "${choice.letter} · ${choice.text}",
                                            modifier = Modifier.padding(start = McqSpacing.s8),
                                            color = if (crossedOut) MaterialTheme.colorScheme.outline else Color.Unspecified
                                        )
                                    }
                                    if (!submitted) {
                                        TextButton(
                                            onClick = {
                                                crossed = if (crossedOut) crossed - choice.letter else crossed + choice.letter
                                                if (!crossedOut) picked = picked - choice.letter
                                            }
                                        ) {
                                            Text(
                                                if (crossedOut) "Undo" else "Cross out",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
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
                                        // The plugin shuffles only the option list, seeded by the note path.
                                        optionOrder.forEach { optionIndex ->
                                            val option = q.pairs.getOrNull(optionIndex) ?: return@forEach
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
                    labels = state.settings.labels,
                    onSelect = { confidence = it }
                )

                if (!submitted) {
                    TextButton(onClick = { showSetAside = !showSetAside }) {
                        Text(if (showSetAside) "Hide set-aside actions" else "Set aside…")
                    }
                    if (showSetAside) {
                        SetAsideCard(onSetStatus) { confirmExclude = true }
                    }
                }

                state.verdict?.let { verdict ->
                    val detail = ResultDetails.of(
                        question = q,
                        graded = verdict,
                        chosen = state.pendingChosen.ifBlank { chosen() },
                        seconds = state.elapsedSec,
                        targetSeconds = target
                    )
                    VerdictCard(verdict, detail, q.explanation, state.nextReview)
                    if (!verdict.correct) {
                        SectionCard("Why did you miss it?") {
                            MissReasons.forQuestion(q).chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                    pair.forEach { reason ->
                                        FilterChip(
                                            selected = q.lastErrorType == reason,
                                            onClick = { onTagMiss(reason) },
                                            label = {
                                                Text(
                                                    reason,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SetAsideCard(onSetStatus) { confirmExclude = true }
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
                state.verdict == null -> {
                    TextButton(
                        onClick = onSkip,
                        enabled = !state.paused,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Skip · don't know") }
                    Button(
                        onClick = { onSubmit(chosen(), confidence) },
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            if (confidence == 0) "Choose how sure you are"
                            else "Submit"
                        )
                    }
                }
                else -> Button(
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(if (state.index + 1 >= state.total) "Finish" else "Next question") }
            }
        }
    }

    if (showReference) {
        val sheet = PracticeMiniReference.forQuestion(q)
        AlertDialog(
            onDismissRequest = { showReference = false },
            title = { Text("Reference sheet") },
            text = {
                if (sheet == null) {
                    Text("No question is loaded, so the reference sheet is unavailable.")
                } else {
                    Column(
                        Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                    ) {
                        Text(
                            PracticeMiniReference.INTRO,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        sheet.groups.forEach { group ->
                            Text(group.group, style = MaterialTheme.typography.titleSmall)
                            group.items.forEach { item ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        item.formula,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReference = false }) { Text("Close") }
            }
        )
    }

    if (confirmExclude) {
        AlertDialog(
            onDismissRequest = { confirmExclude = false },
            title = { Text("Exclude this item?") },
            text = {
                Text(
                    "It will be skipped by practice and the due queue. The item stays in the app, and you can restore it from Hidden items."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmExclude = false
                    onSetStatus("excluded")
                }) { Text("Exclude") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExclude = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SetAsideCard(onSetStatus: (String) -> Unit, onExclude: () -> Unit) {
    SectionCard("Set aside") {
        Text(
            "Hide this question from practice. Counters and history are unchanged.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = { onSetStatus("known") }) {
                Text("Known ${StudyStatus.DEFAULT_KNOWN_DAYS}d")
            }
            OutlinedButton(onClick = { onSetStatus("buried") }) { Text("Bury") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = { onSetStatus("suspended") }) { Text("Suspend") }
            OutlinedButton(onClick = onExclude) { Text("Exclude") }
        }
    }
}

@Composable
private fun VerdictCard(
    verdict: GradedAnswer,
    detail: ResultDetail,
    explanation: String,
    nextReview: String?
) {
    val container = if (verdict.correct) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    Card(colors = CardDefaults.cardColors(containerColor = container), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(if (verdict.correct) "Correct" else "Incorrect", style = MaterialTheme.typography.titleMedium)
            Text(
                "Time ${detail.timeLine}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )

            detail.choices.forEach { choice ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${choice.letter} · ${choice.text}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        color = when {
                            choice.isKey -> Color.Unspecified
                            choice.isMine -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.outline
                        }
                    )
                    if (choice.tag.isNotBlank()) {
                        Text(
                            choice.tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (choice.isKey) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            detail.matches.forEach { row ->
                Column {
                    Text(row.left, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Correct: ${row.correctRight}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!row.right) {
                        Text(
                            "You: ${row.picked.ifBlank { "(blank)" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            detail.summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            detail.numericNote?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            if (!detail.hasAnswer && verdict.expected.isNotBlank()) {
                Text("Answer: ${verdict.expected}", style = MaterialTheme.typography.bodyMedium)
            }
            if (verdict.reason.isNotBlank() && verdict.mode != "match") {
                Text(verdict.reason, style = MaterialTheme.typography.bodyMedium)
            }
            if (explanation.isNotBlank()) {
                Text(explanation, style = MaterialTheme.typography.bodyMedium)
            }
            nextReview?.let {
                Text(
                    "Next review $it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}
