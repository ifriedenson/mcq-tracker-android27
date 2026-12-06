package com.mcq_tracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.ExamItemResult
import com.mcq_tracker.domain.ExamSection
import com.mcq_tracker.domain.ExamSetup
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.MissReasons
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.ResultDetails
import com.mcq_tracker.domain.SectionSpec
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.ExamPhase
import com.mcq_tracker.ui.ExamUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/** Obsidian parity: the timed test (`exam-view.js`), setup and taking. */
@Composable
fun ExamScreen(
    state: ExamUi,
    questions: List<QuestionEntity>,
    filters: List<com.mcq_tracker.domain.FilterSet>,
    today: String,
    confidenceLabels: List<String>,
    onStart: (ExamSetup) -> Unit,
    onSaveBlueprint: (String, ExamSetup) -> Unit,
    onGo: (Int) -> Unit,
    onSelect: (String) -> Unit,
    onConfidence: (Int) -> Unit,
    onFlag: () -> Unit,
    onNextSection: () -> Unit,
    onRequestFinish: () -> Unit,
    onConfirmFinish: () -> Unit,
    onCancelFinish: () -> Unit,
    onTagMiss: (String, String) -> Unit,
    onNewTest: () -> Unit,
    onBack: () -> Unit
) {
    when (state.phase) {
        ExamPhase.SETUP -> SetupPanel(
            state, questions, filters, today, onStart, onSaveBlueprint, onBack
        )
        ExamPhase.LOADING, ExamPhase.SAVING -> Column(
            Modifier.fillMaxSize().padding(McqSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            Text(if (state.phase == ExamPhase.LOADING) "Getting your questions ready…" else "Saving your results…")
            LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
        }
        ExamPhase.RUNNING -> TakePanel(
            state, confidenceLabels, onGo, onSelect, onConfidence, onFlag, onNextSection, onRequestFinish
        )
        ExamPhase.FINISHED -> ReviewPanel(state, confidenceLabels, onTagMiss, onNewTest, onBack)
    }
    if (state.confirmFinish) {
        val blank = state.items.count { !Exam.itemAnswered(it.question, it.sel) }
        AlertDialog(
            onDismissRequest = onCancelFinish,
            title = { Text("Finish the test?") },
            text = {
                Text(
                    "$blank item${if (blank == 1) " has" else "s have"} no answer. Blank items count as wrong and are not logged as attempts."
                )
            },
            confirmButton = { TextButton(onClick = onConfirmFinish) { Text("Finish") } },
            dismissButton = { TextButton(onClick = onCancelFinish) { Text("Keep working") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupPanel(
    state: ExamUi,
    questions: List<QuestionEntity>,
    filters: List<com.mcq_tracker.domain.FilterSet>,
    today: String,
    onStart: (ExamSetup) -> Unit,
    onSaveBlueprint: (String, ExamSetup) -> Unit,
    onBack: () -> Unit
) {
    var drafts by remember(state.setup) { mutableStateOf(state.setup.sections) }
    var fromText by remember(state.setup) { mutableStateOf(state.setup.from.toString()) }
    var toText by remember(state.setup) { mutableStateOf(if (state.setup.to > 0) state.setup.to.toString() else "") }
    var mode by remember(state.setup) { mutableStateOf(state.setup.mode) }
    var passText by remember(state.setup) {
        mutableStateOf(if (state.setup.passScore > 0) state.setup.passScore.toString() else "")
    }
    var blueprintName by remember { mutableStateOf("") }
    val from = fromText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val to = toText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val eligible = remember(questions, filters, today) {
        questions.filter { QuestionQueue.isStudyable(it, today) && Filters.matchesAny(it, filters) }
    }
    val pool = remember(eligible, from, to) { Exam.sliceRange(eligible, from, to) }
    val total = Exam.totalCount(drafts)
    val minutes = Exam.totalMinutes(drafts)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Timed test", style = MaterialTheme.typography.displayLarge)
        Text(
            "${pool.size} question${if (pool.size == 1) "" else "s"} in this range" +
                if (pool.size != eligible.size) " (of ${eligible.size})" else "" +
                ". Change the filters in the practice picker for a different set.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            "Explanations stay hidden until you finish. You can move between questions and change answers. Answered questions are logged like normal attempts; blank ones are not.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        SectionCard("Sections") {
            Text(
                "Each section has its own timer. Questions are picked once for the whole test, then split in this order.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            drafts.forEachIndexed { index, section ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                ) {
                    OutlinedTextField(
                        value = section.name,
                        onValueChange = { value ->
                            drafts = drafts.toMutableList().also { it[index] = section.copy(name = value) }
                        },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = section.count.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { parsed ->
                                drafts = drafts.toMutableList().also {
                                    it[index] = section.copy(count = parsed.coerceIn(1, 200))
                                }
                            }
                        },
                        label = { Text("Q") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(72.dp)
                    )
                    OutlinedTextField(
                        value = section.minutes.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { parsed ->
                                drafts = drafts.toMutableList().also {
                                    it[index] = section.copy(minutes = parsed.coerceIn(1, 300))
                                }
                            }
                        },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(80.dp)
                    )
                    TextButton(
                        onClick = {
                            if (drafts.size > 1) {
                                drafts = drafts.filterIndexed { at, _ -> at != index }
                            }
                        },
                        enabled = drafts.size > 1
                    ) { Text("Remove") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = {
                    drafts = drafts + SectionSpec("Section ${drafts.size + 1}", 10, 12)
                }) { Text("Add section") }
            }
            Text(
                "Total: $total question${if (total == 1) "" else "s"} · $minutes minute${if (minutes == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard("Question range") {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(
                    value = fromText,
                    onValueChange = { fromText = it.filter(Char::isDigit) },
                    label = { Text("From") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = toText,
                    onValueChange = { toText = it.filter(Char::isDigit) },
                    label = { Text("To (last)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                "Use a range for section practice, for example 1 to 20. Leave To empty for the last question.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard("Pick questions") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SessionMode.entries.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        label = { Text(modeLabel(option)) }
                    )
                }
            }
            OutlinedTextField(
                value = passText,
                onValueChange = { passText = it.filter(Char::isDigit) },
                label = { Text("Pass score % (blank = none)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.blueprints.isNotEmpty()) {
            SectionCard("Saved blueprints") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    state.blueprints.forEach { blueprint ->
                        OutlinedButton(onClick = {
                            drafts = Exam.decodeSections(blueprint.sections)
                                .ifEmpty { listOf(SectionSpec("Section 1", 10, 12)) }
                            fromText = blueprint.fromQ.coerceAtLeast(1).toString()
                            toText = if (blueprint.toQ > 0) blueprint.toQ.toString() else ""
                            mode = runCatching { SessionMode.valueOf(blueprint.mode) }.getOrDefault(SessionMode.MIXED)
                            passText = if (blueprint.passScore > 0) blueprint.passScore.toString() else ""
                        }) { Text(blueprint.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = blueprintName,
                        onValueChange = { blueprintName = it },
                        label = { Text("Blueprint name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        onSaveBlueprint(blueprintName, ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0))
                        blueprintName = ""
                    }) { Text("Save blueprint") }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = blueprintName,
                    onValueChange = { blueprintName = it },
                    label = { Text("Save this setup as a blueprint") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    onSaveBlueprint(blueprintName, ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0))
                    blueprintName = ""
                }) { Text("Save") }
            }
        }

        Button(
            onClick = { onStart(ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0)) },
            enabled = pool.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Start the test") }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text("Back")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TakePanel(
    state: ExamUi,
    confidenceLabels: List<String>,
    onGo: (Int) -> Unit,
    onSelect: (String) -> Unit,
    onConfidence: (Int) -> Unit,
    onFlag: () -> Unit,
    onNextSection: () -> Unit,
    onRequestFinish: () -> Unit
) {
    val item = state.items.getOrNull(state.idx) ?: return
    val question = item.question
    val section: ExamSection? = state.sections.getOrNull(state.sectionIdx)
    val left = (((section?.endAt ?: state.deadline) - state.now) / 1000L).coerceAtLeast(0L)
    val meta = if (state.sections.size > 1 && section != null) {
        "${section.name} · Question ${state.idx - section.start + 1} of ${section.count}"
    } else {
        "Question ${state.idx + 1} of ${state.items.size}"
    }
    var picks by remember(item.question.id, state.idx) {
        mutableStateOf(Matching.parsePicks(item.sel).let { list ->
            List(question.pairs.size) { list.getOrElse(it) { -1 } }
        })
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16, vertical = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(meta, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                ResultDetails.clock(left.toInt()),
                style = MaterialTheme.typography.titleMedium,
                color = if (left <= 300) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = onRequestFinish) { Text("Finish test") }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            state.notice?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (question.stimulus.isNotBlank()) {
                Text(question.stimulus, style = MaterialTheme.typography.bodyLarge)
            }
            Text(
                "$meta · ${QuestionMode.label(question.questionType)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(question.stem.ifBlank { "Question ${question.id}" }, style = MaterialTheme.typography.titleMedium)

            when (question.questionType) {
                QuestionMode.MCQ, QuestionMode.MULTI -> {
                    if (question.choices.isEmpty()) {
                        OutlinedTextField(
                            value = item.sel,
                            onValueChange = onSelect,
                            singleLine = true,
                            label = { Text("Your answer") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val chosen = AnswerTypes.parseChoiceSet(item.sel)
                        question.choices.forEach { choice ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (question.questionType == QuestionMode.MULTI) {
                                    Checkbox(
                                        checked = choice.letter in chosen,
                                        onCheckedChange = {
                                            val next = if (choice.letter in chosen) chosen - choice.letter else chosen + choice.letter
                                            onSelect(AnswerTypes.formatChoiceSet(next))
                                        }
                                    )
                                } else {
                                    RadioButton(
                                        selected = choice.letter in chosen,
                                        onClick = {
                                            onSelect(if (item.sel == choice.letter) "" else choice.letter)
                                        }
                                    )
                                }
                                Text("${choice.letter} · ${choice.text}", modifier = Modifier.padding(start = McqSpacing.s8))
                            }
                        }
                        if (question.questionType == QuestionMode.MULTI) {
                            Text("Select all that apply.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                QuestionMode.TF -> {
                    val selected = AnswerTypes.parseChoiceSet(item.sel)
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        AnswerTypes.trueFalseLabels(question.choices).forEach { label ->
                            FilterChip(
                                selected = label.letter in selected,
                                onClick = { onSelect(label.letter) },
                                label = { Text(label.text) }
                            )
                        }
                    }
                }
                QuestionMode.MATCH -> {
                    val optionOrder = remember(question.id) {
                        Matching.shuffleForSeed(question.pairs.indices.toList(), question.id)
                    }
                    question.pairs.forEachIndexed { index, pair ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                        ) {
                            Text(pair.first, modifier = Modifier.weight(1f))
                            var open by remember(question.id, index) { mutableStateOf(false) }
                            Box {
                                OutlinedButton(
                                    onClick = { open = true },
                                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                                ) {
                                    Text(
                                        picks.getOrNull(index)?.takeIf { it >= 0 }?.let { question.pairs.getOrNull(it)?.second } ?: "Choose",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                    optionOrder.forEach { optionIndex ->
                                        val option = question.pairs.getOrNull(optionIndex) ?: return@forEach
                                        DropdownMenuItem(
                                            text = { Text(option.second) },
                                            onClick = {
                                                picks = picks.toMutableList().also { it[index] = optionIndex }
                                                onSelect(
                                                    picks.joinToString(",", "[", "]") { (it.takeIf { v -> v >= 0 } ?: -1).toString() }
                                                )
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
                        value = item.sel,
                        onValueChange = onSelect,
                        singleLine = true,
                        label = { Text("Your answer") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Text("How sure are you?", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                confidenceLabels.take(3).forEachIndexed { index, label ->
                    val value = index + 1
                    FilterChip(
                        selected = item.confidence == value,
                        onClick = { onConfidence(value) },
                        label = { Text(label) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onFlag, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text(if (item.flagged) "Marked for review" else "Mark for review")
                }
            }
        }

        if (section != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s4),
                modifier = Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16)
            ) {
                for (index in section.start until section.end) {
                    val navItem = state.items[index]
                    val answered = Exam.itemAnswered(navItem.question, navItem.sel)
                    FilterChip(
                        selected = index == state.idx,
                        onClick = { onGo(index) },
                        label = {
                            Text(
                                (if (answered) "✓ " else "") + (index + 1) + (if (navItem.flagged) " •" else "")
                            )
                        }
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(McqSpacing.s16),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                OutlinedButton(
                    onClick = { onGo(state.idx - 1) },
                    enabled = state.idx > section.start,
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text("Previous") }
                val last = state.idx == section.end - 1
                val more = state.sectionIdx < state.sections.size - 1
                Button(
                    onClick = {
                        when {
                            !last -> onGo(state.idx + 1)
                            more -> onNextSection()
                            else -> onRequestFinish()
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(if (last) (if (more) "Next section" else "Finish test") else "Next")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewPanel(
    state: ExamUi,
    confidenceLabels: List<String>,
    onTagMiss: (String, String) -> Unit,
    onNewTest: () -> Unit,
    onBack: () -> Unit
) {
    val summary = state.outcome ?: return
    var filter by remember { mutableStateOf("all") }
    var expanded by remember { mutableStateOf(emptySet<Int>()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(if (summary.timeUp) "Time's up" else "Test finished", style = MaterialTheme.typography.displayLarge)

        SectionCard("Your score") {
            Text(
                if (summary.total == 0) "No objective items"
                else "${summary.correct} of ${summary.total} objective correct (${summary.percent ?: 0}%)",
                style = MaterialTheme.typography.titleMedium
            )
            val bits = mutableListOf(
                "Answered ${summary.answered}",
                "${ResultDetails.clock(summary.usedSeconds)} used of ${ResultDetails.clock(summary.allowedSeconds)}"
            )
            if (summary.passScore > 0) {
                bits += "Pass mark ${summary.passScore}% · ${if (summary.passed == true) "Passed" else "Not passed"}"
            }
            Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            Text(
                "${state.recorded} attempt${if (state.recorded == 1) "" else "s"} saved. Blank items were not logged.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        if (summary.rated > 0) {
            SectionCard("Confidence calibration") {
                summary.confidence.filter { it.total > 0 }.forEach { level ->
                    Text(
                        "${confidenceLabels.getOrElse(level.level - 1) { level.level.toString() }}: " +
                            "${level.correct}/${level.total} correct",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    "Rated ${summary.rated} of ${summary.answered} answered · average " +
                        "${ResultDetails.clock(summary.avgSeconds)} per answered question",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        if (summary.sections.size > 1) {
            SectionCard("By section") {
                summary.sections.forEach { section ->
                    Text(
                        "${section.name}: ${section.correct}/${section.total} · ${ResultDetails.clock(section.seconds)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (summary.skills.size > 1) {
            SectionCard("By skill") {
                summary.skills.forEach { skill ->
                    Text("${skill.skill}: ${skill.correct}/${skill.total}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = onNewTest,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("New test") }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("Back to practice") }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            listOf("all" to "All", "missed" to "Missed", "flagged" to "Marked", "blank" to "Blank").forEach { (id, label) ->
                FilterChip(
                    selected = filter == id,
                    onClick = { filter = id },
                    label = { Text(label) }
                )
            }
        }

        summary.results.forEachIndexed { index, result ->
            val keep = filter == "all" ||
                (filter == "missed" && result.answered && result.correct == false) ||
                (filter == "flagged" && result.flagged) ||
                (filter == "blank" && !result.answered)
            if (!keep) return@forEachIndexed
            val question = state.items.getOrNull(index)?.question ?: result.question
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    if (!result.answered) "-" else if (result.correct == true) "✓" else "✗",
                    style = MaterialTheme.typography.titleMedium,
                    color = when {
                        !result.answered -> MaterialTheme.colorScheme.outline
                        result.correct == true -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.width(28.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "${index + 1}. " + question.skill.ifBlank {
                            question.officialId.ifBlank { question.id }
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        detailBits(question, result, confidenceLabels),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = {
                    expanded = if (index in expanded) expanded - index else expanded + index
                }) { Text(if (index in expanded) "Hide" else "Review") }
            }
            if (index in expanded) {
                ItemDetail(question, result, onTagMiss)
            }
        }
    }
}

private fun detailBits(
    question: QuestionEntity,
    result: ExamItemResult,
    confidenceLabels: List<String>
): String {
    val bits = mutableListOf<String>()
    when {
        !result.answered -> bits += "No answer"
        question.questionType == QuestionMode.MATCH && result.total != null ->
            bits += "Matched ${result.right}/${result.total}"
        else -> bits += "You: ${result.chosen}"
    }
    if (question.answer.isNotBlank()) bits += "Answer: ${question.answer}"
    bits += ResultDetails.clock(result.seconds)
    if (result.answered && result.confidence in 1..3) {
        bits += "Confidence: ${confidenceLabels.getOrElse(result.confidence - 1) { result.confidence.toString() }}"
    }
    if (result.flagged) bits += "marked"
    return bits.joinToString(" · ")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemDetail(
    question: QuestionEntity,
    result: ExamItemResult,
    onTagMiss: (String, String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(start = McqSpacing.s24, bottom = McqSpacing.s12),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        if (question.stimulus.isNotBlank()) Text(question.stimulus, style = MaterialTheme.typography.bodyMedium)
        Text(question.stem.ifBlank { "Question ${question.id}" }, style = MaterialTheme.typography.titleSmall)
        when (question.questionType) {
            QuestionMode.MCQ, QuestionMode.MULTI -> {
                val key = AnswerTypes.parseChoiceSet(question.answer)
                val mine = AnswerTypes.parseChoiceSet(result.chosen)
                question.choices.forEach { choice ->
                    val isKey = choice.letter in key
                    val isMine = choice.letter in mine
                    Text(
                        "${choice.letter} · ${choice.text}" +
                            (if (isKey) "   ✓ correct" else "") +
                            (if (isMine && !isKey) "   ✗ yours" else ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            isKey -> MaterialTheme.colorScheme.primary
                            isMine -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                if (question.questionType == QuestionMode.MULTI) {
                    Text(
                        "Correct answers: ${AnswerTypes.formatChoiceSet(key)} · " +
                            "Your answer: ${AnswerTypes.formatChoiceSet(mine).ifBlank { "(blank)" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            QuestionMode.TF -> {
                val keyWord = AnswerTypes.normalizeTrueFalse(question.answer, question.choices)
                val mineWord = AnswerTypes.normalizeTrueFalse(result.chosen, question.choices)
                AnswerTypes.trueFalseLabels(question.choices).forEach { label ->
                    val word = AnswerTypes.trueFalseWord(label.text)
                    val isKey = word.isNotEmpty() && word == keyWord
                    val isMine = word.isNotEmpty() && word == mineWord
                    Text(
                        "${label.text}" +
                            (if (isKey) "   ✓ correct" else "") +
                            (if (isMine && !isKey) "   ✗ yours" else ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            isKey -> MaterialTheme.colorScheme.primary
                            isMine -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
            QuestionMode.MATCH -> {
                val picks = Matching.parsePicks(result.chosen)
                question.pairs.forEachIndexed { index, pair ->
                    val picked = picks.getOrNull(index)?.let { question.pairs.getOrNull(it)?.second }
                    val right = picked != null &&
                        Matching.normalizeTextAnswer(picked) == Matching.normalizeTextAnswer(pair.second)
                    Text(
                        "${pair.first} → Correct: ${pair.second}" +
                            (if (!right) " · You: ${picked ?: "(blank)"}" else ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (right) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            else -> {
                Text(
                    "Your answer: ${result.chosen.ifBlank { "(blank)" }} · " +
                        "Correct answer: ${question.answer}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (result.interpreted.isNotBlank()) {
                    Text(result.interpreted, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                if (result.reason.isNotBlank()) {
                    Text(result.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
        Text("Explanation", style = MaterialTheme.typography.labelLarge)
        Text(
            question.explanation.ifBlank { "This note has no explanation." },
            style = MaterialTheme.typography.bodyMedium
        )
        if (result.answered && result.correct != true) {
            Text("Why did you miss it?", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                MissReasons.forQuestion(question).forEach { type ->
                    FilterChip(
                        selected = question.lastErrorType == type,
                        onClick = { onTagMiss(question.id, type) },
                        label = { Text(type) }
                    )
                }
            }
        }
    }
}

private fun modeLabel(mode: SessionMode): String = when (mode) {
    SessionMode.DUE -> "Due review"
    SessionMode.MIXED -> "Smart mix"
    SessionMode.NEW -> "New questions"
    SessionMode.WEAK -> "Weakest skill"
    SessionMode.FLAGGED -> "Flagged"
    SessionMode.CRAM -> "Cram"
}
