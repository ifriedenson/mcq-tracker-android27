package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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

/** The rating name for the band line; the stored label stays English. */
@Composable
private fun ratingText(rating: String): String = when (rating) {
    "again" -> stringResource(R.string.frq_rating_again)
    "hard" -> stringResource(R.string.frq_rating_hard)
    "good" -> stringResource(R.string.frq_rating_good)
    "easy" -> stringResource(R.string.frq_rating_easy)
    else -> stringResource(R.string.frq_not_scored)
}

/** AP free-response practice, ported from `src/frq.js` and `frq-modal.js`. */
@Composable
fun FrqScreen(vm: FrqViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.frq_back)) }
            Text(stringResource(R.string.frq_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        if (ui.notice.isNotBlank()) {
            Text(ui.notice, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = vm::clearNotice) { Text(stringResource(R.string.frq_dismiss)) }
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
        Text(stringResource(R.string.frq_new_prompt_body), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.frq_intro_note),
            style = MaterialTheme.typography.labelSmall
        )
        Button(onClick = vm::startNew, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.frq_new_prompt_note)) }
        if (ui.entries.isEmpty()) {
            Text(stringResource(R.string.frq_no_prompts))
            return@Column
        }
        Text(stringResource(R.string.frq_prompts_title), style = MaterialTheme.typography.titleMedium)
        ui.entries.forEach { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(entry.title, fontWeight = FontWeight.SemiBold)
                    Text(entry.scoreLine, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when (entry.state) {
                            "due" -> stringResource(R.string.frq_due_now)
                            "new" -> stringResource(R.string.frq_not_tried)
                            else -> stringResource(R.string.frq_next_review, entry.nextReview)
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        Button(onClick = { vm.open(entry.promptId) }) { Text(stringResource(R.string.frq_practice)) }
                        TextButton(onClick = { vm.delete(entry.promptId) }) { Text(stringResource(R.string.frq_delete)) }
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
                listOf(prompt.course, stringResource(R.string.frq_points_line, Frq.number(prompt.rubric.maxPoints)))
                    .filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium
            )
            if (prompt.stimulus.isNotBlank()) Text(prompt.stimulus, style = MaterialTheme.typography.bodyMedium)
            Text(prompt.question, style = MaterialTheme.typography.bodyLarge)
        }
    }
    OutlinedTextField(
        value = ui.answer,
        onValueChange = vm::setAnswer,
        label = { Text(stringResource(R.string.frq_your_answer)) },
        placeholder = { Text(stringResource(R.string.frq_answer_placeholder)) },
        minLines = 4,
        modifier = Modifier.fillMaxWidth()
    )
    Text(stringResource(R.string.frq_rubric), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.frq_rubric_hint), style = MaterialTheme.typography.labelSmall)
    prompt.rubric.criteria.forEach { criterion ->
        val awarded = ui.awards[criterion.id] ?: 0.0
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                Text(
                    stringResource(R.string.frq_criterion, criterion.label, Frq.number(criterion.points)),
                    fontWeight = FontWeight.SemiBold
                )
                if (criterion.description.isNotBlank()) Text(criterion.description, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    TextButton(onClick = { vm.setAward(criterion.id, awarded - 0.5) }) { Text("−½") }
                    Text("${Frq.number(awarded)} / ${Frq.number(criterion.points)}")
                    TextButton(onClick = { vm.setAward(criterion.id, awarded + 0.5) }) { Text("+½") }
                    TextButton(onClick = { vm.setAward(criterion.id, criterion.points) }) { Text(stringResource(R.string.frq_award)) }
                }
            }
        }
    }
    TextButton(onClick = vm::awardAll) { Text(stringResource(R.string.frq_award_all)) }
    scored?.let {
        SectionCard(stringResource(R.string.frq_self_grade)) {
            Text(
                stringResource(
                    R.string.frq_score,
                    Frq.number(it.earned),
                    Frq.number(it.max),
                    Frq.number(it.percent)
                )
            )
            val band = ratingText(it.rating)
            val missed = if (it.missed.isEmpty()) stringResource(R.string.frq_no_missed)
            else stringResource(R.string.frq_missed, it.missed.joinToString(", "))
            Text(stringResource(R.string.frq_band, band, missed))
            val days = Frq.reviewIntervalDays(it.percent, it.missed.size)
            Text(
                pluralStringResource(R.plurals.frq_next_review_days, days, days),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
    Button(onClick = vm::saveAttempt, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.frq_save_attempt)) }
    OutlinedButton(onClick = vm::editSelected, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.frq_edit)) }
    Text(stringResource(R.string.frq_recent), style = MaterialTheme.typography.titleMedium)
    if (ui.selectedAttempts.isEmpty()) {
        Text(stringResource(R.string.frq_no_attempts), style = MaterialTheme.typography.bodySmall)
    } else {
        ui.selectedAttempts.take(10).forEach { attempt ->
            Text(
                "${attempt.takenOn.ifBlank { stringResource(R.string.frq_undated) }} · " +
                    "${Frq.number(attempt.percent)}% · ${attempt.gradedBy.ifBlank { stringResource(R.string.frq_self) }}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
    TextButton(onClick = vm::back) { Text(stringResource(R.string.frq_back_to_prompts)) }
}

@Composable
private fun FrqEditor(draft: FrqDraft, vm: FrqViewModel) {
    var local by remember(draft) { mutableStateOf(draft) }
    val parsed = remember(local.rubricText) { Frq.parseRubric(local.rubricText) }
    OutlinedTextField(local.title, { local = local.copy(title = it) }, label = { Text(stringResource(R.string.frq_label_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.course, { local = local.copy(course = it) }, label = { Text(stringResource(R.string.frq_label_course)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.question, { local = local.copy(question = it) }, label = { Text(stringResource(R.string.frq_label_prompt)) }, minLines = 3, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(local.stimulus, { local = local.copy(stimulus = it) }, label = { Text(stringResource(R.string.frq_label_stimulus)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        local.rubricText,
        { local = local.copy(rubricText = it) },
        label = { Text(stringResource(R.string.frq_label_rubric)) },
        supportingText = { Text(stringResource(R.string.frq_rubric_help)) },
        minLines = 5,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(local.sampleAnswer, { local = local.copy(sampleAnswer = it) }, label = { Text(stringResource(R.string.frq_label_sample)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
    Text(
        stringResource(
            R.string.frq_criteria_summary,
            parsed.rubric.criteria.size,
            Frq.number(parsed.rubric.maxPoints)
        ),
        style = MaterialTheme.typography.labelMedium
    )
    parsed.rubric.criteria.forEach { criterion ->
        Text("• ${criterion.label} · ${Frq.number(criterion.points)}", style = MaterialTheme.typography.bodySmall)
    }
    parsed.warnings.take(3).forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
    Button(onClick = { vm.updateDraft(local); vm.saveDraft() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.frq_save_prompt)) }
    OutlinedButton(onClick = vm::cancelDraft, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.frq_cancel)) }
}
