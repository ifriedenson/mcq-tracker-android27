package com.mcq_tracker.ui.screens

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.CbtExam
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.ExamItem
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
import com.mcq_tracker.ui.text.missReasonLabel
import com.mcq_tracker.ui.text.modeLabel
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
            Text(
                if (state.phase == ExamPhase.LOADING) stringResource(R.string.exam_loading)
                else stringResource(R.string.exam_saving)
            )
            LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
        }
        ExamPhase.RUNNING -> if (state.cbt) {
            CbtPanel(state, confidenceLabels, onGo, onSelect, onConfidence, onFlag, onRequestFinish)
        } else {
            TakePanel(state, confidenceLabels, onGo, onSelect, onConfidence, onFlag, onNextSection, onRequestFinish)
        }
        ExamPhase.FINISHED -> ReviewPanel(state, confidenceLabels, onTagMiss, onNewTest, onBack)
    }
    if (state.confirmFinish) {
        val blank = state.items.count { !Exam.itemAnswered(it.question, it.sel) }
        AlertDialog(
            onDismissRequest = onCancelFinish,
            title = { Text(stringResource(R.string.exam_finish_dialog_title)) },
            text = {
                Text(pluralStringResource(R.plurals.exam_blank_items, blank, blank))
            },
            confirmButton = {
                TextButton(onClick = onConfirmFinish) { Text(stringResource(R.string.exam_finish)) }
            },
            dismissButton = {
                TextButton(onClick = onCancelFinish) { Text(stringResource(R.string.exam_keep_working)) }
            }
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
    val context = LocalContext.current
    var drafts by remember(state.setup) { mutableStateOf(state.setup.sections) }
    var fromText by remember(state.setup) { mutableStateOf(state.setup.from.toString()) }
    var toText by remember(state.setup) { mutableStateOf(if (state.setup.to > 0) state.setup.to.toString() else "") }
    var mode by remember(state.setup) { mutableStateOf(state.setup.mode) }
    var cbt by remember(state.setup) { mutableStateOf(state.setup.cbt) }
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
        Text(stringResource(R.string.exam_title), style = MaterialTheme.typography.displayLarge)
        Text(
            (if (pool.size != eligible.size) stringResource(R.string.exam_range_of, pool.size, eligible.size)
            else stringResource(R.string.exam_range, pool.size)) +
                ". " + stringResource(R.string.exam_range_filter_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(R.string.exam_setup_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        SectionCard(stringResource(R.string.exam_sections)) {
            Text(
                stringResource(R.string.exam_sections_note),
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
                        label = { Text(stringResource(R.string.exam_name)) },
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
                        label = { Text(stringResource(R.string.exam_q)) },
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
                        label = { Text(stringResource(R.string.exam_min)) },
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
                    ) { Text(stringResource(R.string.exam_remove)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = {
                    drafts = drafts + SectionSpec(
                        context.getString(R.string.exam_section_default, drafts.size + 1),
                        10,
                        12
                    )
                }) { Text(stringResource(R.string.exam_add_section)) }
            }
            Text(
                stringResource(R.string.exam_total, total, minutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(stringResource(R.string.exam_range_card)) {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(
                    value = fromText,
                    onValueChange = { fromText = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.exam_from)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = toText,
                    onValueChange = { toText = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.exam_to_last)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                stringResource(R.string.exam_range_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(stringResource(R.string.exam_pick)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SessionMode.PICKER_MODES.forEach { option ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { mode = option },
                        label = { Text(sessionModeText(option)) }
                    )
                }
            }
            OutlinedTextField(
                value = passText,
                onValueChange = { passText = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.exam_pass_score)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (state.blueprints.isNotEmpty()) {
            SectionCard(stringResource(R.string.exam_blueprints)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    state.blueprints.forEach { blueprint ->
                        OutlinedButton(onClick = {
                            drafts = Exam.decodeSections(blueprint.sections)
                                .ifEmpty { listOf(SectionSpec("Section 1", 10, 12)) }
                            fromText = blueprint.fromQ.coerceAtLeast(1).toString()
                            toText = if (blueprint.toQ > 0) blueprint.toQ.toString() else ""
                            mode = runCatching { SessionMode.parseOr(blueprint.mode) }.getOrDefault(SessionMode.SMART)
                            passText = if (blueprint.passScore > 0) blueprint.passScore.toString() else ""
                        }) { Text(blueprint.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = blueprintName,
                        onValueChange = { blueprintName = it },
                        label = { Text(stringResource(R.string.exam_blueprint_name)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        onSaveBlueprint(blueprintName, ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0))
                        blueprintName = ""
                    }) { Text(stringResource(R.string.exam_save_blueprint)) }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = blueprintName,
                    onValueChange = { blueprintName = it },
                    label = { Text(stringResource(R.string.exam_save_setup_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    onSaveBlueprint(blueprintName, ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0))
                    blueprintName = ""
                }) { Text(stringResource(R.string.exam_save)) }
            }
        }

        SectionCard(stringResource(R.string.exam_cbt_mode_card)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                Text(
                    stringResource(R.string.exam_cbt_mode),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = cbt, onCheckedChange = { cbt = it })
            }
            Text(
                stringResource(R.string.exam_cbt_mode_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        Button(
            onClick = {
                onStart(
                    ExamSetup(drafts, from, to, mode, passText.toIntOrNull()?.coerceIn(0, 100) ?: 0, cbt = cbt)
                )
            },
            enabled = pool.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.exam_start)) }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text(stringResource(R.string.exam_back))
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
        stringResource(
            R.string.exam_meta_section,
            section.name,
            state.idx - section.start + 1,
            section.count
        )
    } else {
        stringResource(R.string.exam_meta, state.idx + 1, state.items.size)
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
            TextButton(onClick = onRequestFinish) { Text(stringResource(R.string.exam_finish_test)) }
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
                "$meta · ${modeLabel(question.questionType)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                question.stem.ifBlank {
                    stringResource(R.string.exam_question_fallback, question.id)
                },
                style = MaterialTheme.typography.titleMedium
            )

            AnswerArea(question, item, onSelect)
            Text(stringResource(R.string.exam_how_sure), style = MaterialTheme.typography.labelLarge)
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
                    Text(
                        if (item.flagged) stringResource(R.string.exam_marked)
                        else stringResource(R.string.exam_mark_review)
                    )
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
                ) { Text(stringResource(R.string.exam_previous)) }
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
                    Text(
                        if (last) {
                            if (more) stringResource(R.string.exam_next_section)
                            else stringResource(R.string.exam_finish_test)
                        } else stringResource(R.string.exam_next)
                    )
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
        Text(
            if (summary.timeUp) stringResource(R.string.exam_time_up)
            else stringResource(R.string.exam_finished),
            style = MaterialTheme.typography.displayLarge
        )

        SectionCard(stringResource(R.string.exam_score_card)) {
            Text(
                if (summary.total == 0) stringResource(R.string.exam_no_objective)
                else stringResource(
                    R.string.exam_score,
                    summary.correct,
                    summary.total,
                    summary.percent ?: 0
                ),
                style = MaterialTheme.typography.titleMedium
            )
            val bits = mutableListOf(
                stringResource(R.string.exam_answered, summary.answered),
                stringResource(
                    R.string.exam_used,
                    ResultDetails.clock(summary.usedSeconds),
                    ResultDetails.clock(summary.allowedSeconds)
                )
            )
            if (summary.passScore > 0) {
                bits += stringResource(
                    R.string.exam_pass_line,
                    summary.passScore,
                    if (summary.passed == true) stringResource(R.string.exam_passed)
                    else stringResource(R.string.exam_not_passed)
                )
            }
            Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            Text(
                pluralStringResource(R.plurals.exam_saved_attempts, state.recorded, state.recorded),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        if (summary.rated > 0) {
            SectionCard(stringResource(R.string.exam_calibration)) {
                summary.confidence.filter { it.total > 0 }.forEach { level ->
                    Text(
                        stringResource(
                            R.string.exam_level_line,
                            confidenceLabels.getOrElse(level.level - 1) { level.level.toString() },
                            level.correct,
                            level.total
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    stringResource(
                        R.string.exam_rated,
                        summary.rated,
                        summary.answered,
                        ResultDetails.clock(summary.avgSeconds)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        if (summary.sections.size > 1) {
            SectionCard(stringResource(R.string.exam_by_section)) {
                summary.sections.forEach { section ->
                    Text(
                        stringResource(
                            R.string.exam_section_line,
                            section.name,
                            section.correct,
                            section.total,
                            ResultDetails.clock(section.seconds)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (summary.skills.size > 1) {
            SectionCard(stringResource(R.string.exam_by_skill)) {
                summary.skills.forEach { skill ->
                    Text(
                        stringResource(R.string.exam_skill_line, skill.skill, skill.correct, skill.total),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = onNewTest,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.exam_new_test)) }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.exam_back_to_practice)) }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            listOf(
                "all" to stringResource(R.string.exam_filter_all),
                "missed" to stringResource(R.string.exam_filter_missed),
                "flagged" to stringResource(R.string.exam_filter_flagged),
                "blank" to stringResource(R.string.exam_filter_blank)
            ).forEach { (id, label) ->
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
                }) {
                    Text(
                        if (index in expanded) stringResource(R.string.exam_hide)
                        else stringResource(R.string.exam_review)
                    )
                }
            }
            if (index in expanded) {
                ItemDetail(question, result, onTagMiss)
            }
        }
    }
}

@Composable
private fun sessionModeText(mode: SessionMode): String = when (mode) {
    SessionMode.SMART -> stringResource(R.string.filters_mode_smart)
    SessionMode.ADAPTIVE -> stringResource(R.string.filters_mode_adaptive)
    SessionMode.DUE -> stringResource(R.string.filters_mode_due)
    SessionMode.UNSEEN -> stringResource(R.string.filters_mode_unseen)
    SessionMode.MISSED -> stringResource(R.string.filters_mode_missed)
    SessionMode.CRAM -> stringResource(R.string.filters_mode_cram)
    SessionMode.FLAGGED -> stringResource(R.string.filters_mode_flagged)
    SessionMode.RANDOM -> stringResource(R.string.filters_mode_random)
    else -> mode.label
}

@Composable
private fun detailBits(
    question: QuestionEntity,
    result: ExamItemResult,
    confidenceLabels: List<String>
): String {
    val bits = mutableListOf<String>()
    when {
        !result.answered -> bits += stringResource(R.string.exam_no_answer)
        question.questionType == QuestionMode.MATCH && result.total != null ->
            bits += stringResource(R.string.exam_matched, result.right ?: 0, result.total ?: 0)
        else -> bits += stringResource(R.string.exam_you, result.chosen)
    }
    if (question.answer.isNotBlank()) bits += stringResource(R.string.exam_answer_line, question.answer)
    bits += ResultDetails.clock(result.seconds)
    if (result.answered && result.confidence in 1..3) {
        bits += stringResource(
            R.string.exam_confidence,
            confidenceLabels.getOrElse(result.confidence - 1) { result.confidence.toString() }
        )
    }
    if (result.flagged) bits += stringResource(R.string.exam_marked_word)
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
        Text(
            question.stem.ifBlank { stringResource(R.string.exam_question_fallback, question.id) },
            style = MaterialTheme.typography.titleSmall
        )
        when (question.questionType) {
            QuestionMode.MCQ, QuestionMode.MULTI -> {
                val key = AnswerTypes.parseChoiceSet(question.answer)
                val mine = AnswerTypes.parseChoiceSet(result.chosen)
                question.choices.forEach { choice ->
                    val isKey = choice.letter in key
                    val isMine = choice.letter in mine
                    Text(
                        "${choice.letter} · ${choice.text}" +
                            (if (isKey) stringResource(R.string.exam_correct_suffix) else "") +
                            (if (isMine && !isKey) stringResource(R.string.exam_yours_suffix) else ""),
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
                        stringResource(
                            R.string.exam_multi_key,
                            AnswerTypes.formatChoiceSet(key),
                            AnswerTypes.formatChoiceSet(mine).ifBlank { stringResource(R.string.exam_blank) }
                        ),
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
                        label.text +
                            (if (isKey) stringResource(R.string.exam_correct_suffix) else "") +
                            (if (isMine && !isKey) stringResource(R.string.exam_yours_suffix) else ""),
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
                        stringResource(R.string.exam_match_line, pair.first, pair.second) +
                            (if (!right) stringResource(
                                R.string.exam_match_you,
                                picked ?: stringResource(R.string.exam_blank)
                            ) else ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (right) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            else -> {
                Text(
                    stringResource(
                        R.string.exam_answer_pair,
                        result.chosen.ifBlank { stringResource(R.string.exam_blank) },
                        question.answer
                    ),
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
        Text(stringResource(R.string.exam_explanation), style = MaterialTheme.typography.labelLarge)
        Text(
            question.explanation.ifBlank { stringResource(R.string.exam_no_explanation) },
            style = MaterialTheme.typography.bodyMedium
        )
        if (result.answered && result.correct != true) {
            Text(stringResource(R.string.exam_why_miss), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                MissReasons.forQuestion(question).forEach { type ->
                    FilterChip(
                        selected = question.lastErrorType == type,
                        onClick = { onTagMiss(question.id, type) },
                        label = { Text(missReasonLabel(type)) }
                    )
                }
            }
        }
    }
}

/** The answer controls shared by the timed layout and the computer-based one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerArea(question: QuestionEntity, item: ExamItem, onSelect: (String) -> Unit) {
    var picks by remember(item.question.id) {
        mutableStateOf(Matching.parsePicks(item.sel).let { list ->
            List(question.pairs.size) { list.getOrElse(it) { -1 } }
        })
    }
    when (question.questionType) {
            QuestionMode.MCQ, QuestionMode.MULTI -> {
                if (question.choices.isEmpty()) {
                    OutlinedTextField(
                        value = item.sel,
                        onValueChange = onSelect,
                        singleLine = true,
                        label = { Text(stringResource(R.string.exam_your_answer)) },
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
                        Text(
                            stringResource(R.string.exam_select_all),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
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
                                    picks.getOrNull(index)?.takeIf { it >= 0 }
                                        ?.let { question.pairs.getOrNull(it)?.second }
                                        ?: stringResource(R.string.exam_choose),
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
                    label = { Text(stringResource(R.string.exam_your_answer)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

}

/**
 * `cbt-exam.js`: the computer-based layout. One question at a time, a grid over
 * the whole test, and a review screen. It drives the same items, clock and
 * grading as the timed layout, so nothing is scored twice.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CbtPanel(
    state: ExamUi,
    confidenceLabels: List<String>,
    onGo: (Int) -> Unit,
    onSelect: (String) -> Unit,
    onConfidence: (Int) -> Unit,
    onFlag: () -> Unit,
    onRequestFinish: () -> Unit
) {
    val item = state.items.getOrNull(state.idx) ?: return
    val question = item.question
    val left = ((state.deadline - state.now) / 1000L).coerceAtLeast(0L)
    val summary = CbtExam.summary(state.items)
    val last = state.idx >= state.items.size - 1
    var review by rememberSaveable(state.startedAt) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16, vertical = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.exam_cbt_label),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                ResultDetails.clock(left.toInt()),
                style = MaterialTheme.typography.titleMedium,
                color = if (left <= 300) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = { review = !review }) {
                Text(
                    stringResource(
                        if (review) R.string.exam_cbt_back_to_test else R.string.exam_review
                    )
                )
            }
        }

        if (review) {
            CbtReview(
                state = state,
                summary = summary,
                onGo = { index ->
                    review = false
                    onGo(index)
                },
                onRequestFinish = onRequestFinish
            )
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
            ) {
                state.notice?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    stringResource(R.string.exam_cbt_progress, summary.answered, summary.total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                if (question.stimulus.isNotBlank()) {
                    Text(question.stimulus, style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    question.stem.ifBlank {
                        stringResource(R.string.exam_question_fallback, question.id)
                    },
                    style = MaterialTheme.typography.titleMedium
                )

                AnswerArea(question, item, onSelect)

                Text(stringResource(R.string.exam_how_sure), style = MaterialTheme.typography.labelLarge)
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
                OutlinedButton(onClick = onFlag, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text(
                        if (item.flagged) stringResource(R.string.exam_marked)
                        else stringResource(R.string.exam_mark_review)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s4),
                modifier = Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16)
            ) {
                state.items.forEachIndexed { index, row ->
                    val answered = CbtExam.isAnswered(row)
                    FilterChip(
                        selected = index == state.idx,
                        onClick = { onGo(index) },
                        label = {
                            Text((if (answered) "\u2713 " else "") + (index + 1) + (if (row.flagged) " \u2022" else ""))
                        }
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(McqSpacing.s16),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                OutlinedButton(
                    onClick = { onGo(CbtExam.back(CbtExam.Nav(state.idx), state.items.size).index) },
                    enabled = state.idx > 0,
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.exam_previous)) }
                Button(
                    onClick = {
                        if (last) review = true
                        else onGo(CbtExam.next(CbtExam.Nav(state.idx), state.items.size).index)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        stringResource(
                            if (last) R.string.exam_review else R.string.exam_next
                        )
                    )
                }
            }
        }
    }
}

/** The CBT review screen: every question with its state, and the submit step. */
@Composable
private fun CbtReview(
    state: ExamUi,
    summary: CbtExam.Summary,
    onGo: (Int) -> Unit,
    onRequestFinish: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        Text(stringResource(R.string.exam_cbt_grid), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.exam_cbt_progress, summary.answered, summary.total) + " · " +
                stringResource(R.string.exam_cbt_flagged, summary.flagged),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(R.string.exam_cbt_review_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        state.items.forEachIndexed { index, row ->
            val answered = CbtExam.isAnswered(row)
            Row(
                Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    .semantics { role = Role.Button }
                    .clickable { onGo(index) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                Text((index + 1).toString(), style = MaterialTheme.typography.labelLarge)
                Text(
                    row.question.stem.ifBlank {
                        stringResource(R.string.exam_question_fallback, row.question.id)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    when {
                        row.flagged -> stringResource(R.string.exam_marked_word)
                        !answered -> stringResource(R.string.exam_cbt_no_answer)
                        else -> stringResource(R.string.exam_cbt_answered_row)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        Button(
            onClick = onRequestFinish,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.exam_cbt_submit)) }
    }
}
