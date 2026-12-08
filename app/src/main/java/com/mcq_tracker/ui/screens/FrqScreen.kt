package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Frq
import com.mcq_tracker.ui.FrqDraft
import com.mcq_tracker.ui.FrqUi
import com.mcq_tracker.ui.FrqViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/** AP free-response practice, ported from `src/frq.js` and `frq-modal.js`. */
@Composable
fun FrqScreen(vm: FrqViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Back") }
            Text("AP free-response practice", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        if (ui.notice.isNotBlank()) {
            Text(ui.notice, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = vm::clearNotice) { Text("Dismiss") }
        }
        if (ui.warning.isNotBlank()) Text(ui.warning, style = MaterialTheme.typography.labelSmall)
        val draft = ui.draft
        if (draft != null) {
            FrqEditor(draft, vm)
            return@Column
        }
        val selected = ui.selected
        if (selected != null) {
            FrqPractice(ui, selected, vm)
            return@Column
        }
        Text(Frq.NEW_PROMPT_BODY, style = MaterialTheme.typography.bodyMedium)
        Text(
            "Weak attempts and missed rubric lines return in 1–3 days; stronger attempts wait longer. " +
                "Self-grading is local: no provider or key is involved.",
            style = MaterialTheme.typography.labelSmall
        )
        Button(onClick = vm::startNew, modifier = Modifier.fillMaxWidth()) { Text(Frq.NEW_PROMPT) }
        if (ui.entries.isEmpty()) {
            Text("No free-response prompts yet.")
            return@Column
        }
        Text("Prompts", style = MaterialTheme.typography.titleMedium)
        ui.entries.forEach { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(entry.title, fontWeight = FontWeight.SemiBold)
                    Text(entry.scoreLine, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when (entry.state) {
                            "due" -> "Due now"
                            "new" -> "Not tried yet"
                            else -> "Next review ${entry.nextReview}"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        Button(onClick = { vm.open(entry.promptId) }) { Text("Practice") }
                        TextButton(onClick = { vm.delete(entry.promptId) }) { Text("Delete") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrqPractice(ui: FrqUi, prompt: Frq.Prompt, vm: FrqViewModel) {
    val scored = ui.scored
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(prompt.title, style = MaterialTheme.typography.titleLarge)
            Text(
                listOf(prompt.course, "${Frq.number(prompt.rubric.maxPoints)} rubric points").filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium
            )
            if (prompt.stimulus.isNotBlank()) Text(prompt.stimulus, style = MaterialTheme.typography.bodyMedium)
            Text(prompt.question, style = MaterialTheme.typography.bodyLarge)
        }
    }
    OutlinedTextField(
        value = ui.answer,
        onValueChange = vm::setAnswer,
        label = { Text("Your answer") },
        placeholder = { Text(Frq.ANSWER_PLACEHOLDER) },
        minLines = 4,
        modifier = Modifier.fillMaxWidth()
    )
    Text("Rubric", style = MaterialTheme.typography.titleMedium)
    Text("Tap the criteria you earned. Each row is worth its own points.", style = MaterialTheme.typography.labelSmall)
    prompt.rubric.criteria.forEach { criterion ->
        val awarded = ui.awards[criterion.id] ?: 0.0
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                Text("${criterion.label} · ${Frq.number(criterion.points)} point${if (criterion.points == 1.0) "" else "s"}", fontWeight = FontWeight.SemiBold)
                if (criterion.description.isNotBlank()) Text(criterion.description, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    TextButton(onClick = { vm.setAward(criterion.id, awarded - 0.5) }) { Text("−½") }
                    Text("${Frq.number(awarded)} / ${Frq.number(criterion.points)}")
                    TextButton(onClick = { vm.setAward(criterion.id, awarded + 0.5) }) { Text("+½") }
                    TextButton(onClick = { vm.setAward(criterion.id, criterion.points) }) { Text("Award") }
                }
            }
        }
    }
    TextButton(onClick = vm::awardAll) { Text("Award every criterion") }
    scored?.let {
        SectionCard("Self-grade") {
            Text("Score ${Frq.number(it.earned)} / ${Frq.number(it.max)} · ${Frq.number(it.percent)}%")
            Text(
                "Practice band: " + (Frq.ratingLabel(it.rating).ifBlank { Frq.NOT_SCORED }) +
                    " · " + (if (it.missed.isEmpty()) "no missed rubric lines" else "missed: " + it.missed.joinToString(", "))
            )
            Text(
                "Next review in ${Frq.reviewIntervalDays(it.percent, it.missed.size)} day" +
                    if (Frq.reviewIntervalDays(it.percent, it.missed.size) == 1) "" else "s",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
    Button(onClick = vm::saveAttempt, modifier = Modifier.fillMaxWidth()) { Text("Save attempt") }
    OutlinedButton(onClick = vm::editSelected, modifier = Modifier.fillMaxWidth()) { Text("Edit prompt and rubric") }
    Text("Recent attempts", style = MaterialTheme.typography.titleMedium)
    if (ui.selectedAttempts.isEmpty()) {
        Text(Frq.NO_ATTEMPTS, style = MaterialTheme.typography.bodySmall)
    } else {
        ui.selectedAttempts.take(10).forEach { attempt ->
            Text(
                "${attempt.takenOn.ifBlank { "undated" }} · ${Frq.number(attempt.percent)}% · ${attempt.gradedBy.ifBlank { "self" }}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
    TextButton(onClick = vm::back) { Text("Back to prompts") }
}

@Composable
private fun FrqEditor(draft: FrqDraft, vm: FrqViewModel) {
    var local by remember(draft) { mutableStateOf(draft) }
    val parsed = remember(local.rubricText) { Frq.parseRubric(local.rubricText) }
    OutlinedTextField(local.title, { local = local.copy(title = it) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.course, { local = local.copy(course = it) }, label = { Text("Course") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.question, { local = local.copy(question = it) }, label = { Text("Prompt") }, minLines = 3, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.stimulus, { local = local.copy(stimulus = it) }, label = { Text("Stimulus or documents (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        local.rubricText,
        { local = local.copy(rubricText = it) },
        label = { Text("Rubric") },
        supportingText = { Text(Frq.RUBRIC_HELP) },
        minLines = 5,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(local.sampleAnswer, { local = local.copy(sampleAnswer = it) }, label = { Text("Sample answer (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
    Text(
        "${parsed.rubric.criteria.size} criteria · ${Frq.number(parsed.rubric.maxPoints)} points",
        style = MaterialTheme.typography.labelMedium
    )
    parsed.rubric.criteria.forEach { criterion ->
        Text("• ${criterion.label} · ${Frq.number(criterion.points)}", style = MaterialTheme.typography.bodySmall)
    }
    parsed.warnings.take(3).forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
    Button(onClick = { vm.updateDraft(local); vm.saveDraft() }, modifier = Modifier.fillMaxWidth()) { Text("Save prompt") }
    OutlinedButton(onClick = vm::cancelDraft, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
}
