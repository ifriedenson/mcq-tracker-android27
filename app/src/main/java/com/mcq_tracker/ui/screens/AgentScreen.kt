package com.mcq_tracker.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentEdits
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.ui.AgentUi
import com.mcq_tracker.ui.AgentViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/** Local port of the plugin's Study agent panel, transcript, review and settings. */
@Composable
fun AgentScreen(vm: AgentViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    if (settingsOpen) {
        AgentSettings(ui, vm, onBack = { settingsOpen = false })
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_back)) }
            Text(
                stringResource(R.string.agent_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = vm::newChat, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                Text(stringResource(R.string.agent_new_chat))
            }
        }
        Text(
            stringResource(R.string.agent_intro),
            style = MaterialTheme.typography.bodyMedium
        )
        ui.error.takeIf { it.isNotBlank() }?.let { message ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(agentErrorText(ui), color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        if (ui.canRetry) {
                            TextButton(onClick = vm::retry) { Text(stringResource(R.string.agent_retry)) }
                        }
                        TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.agent_dismiss)) }
                    }
                }
            }
        }
        ui.notice.takeIf { it.isNotBlank() }?.let { message ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(agentNoticeText(ui), color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.agent_dismiss)) }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(stringResource(R.string.agent_provider_boundary), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.agent_provider_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(providerBlockerText(AgentProviders.MISSING_PROVIDER), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Text(
                    stringResource(R.string.agent_provider_body2),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        AgentModeRole(ui, vm)
        AgentSessions(ui, vm)
        AgentMessages(ui, vm)
        AgentProposals(ui, vm)
        AgentContext(ui, vm)
        AgentSearch(ui, vm)
        AgentComposer(ui, vm)
        AgentActions(ui, vm, onSettings = { settingsOpen = true })
        if (ui.exportText.isNotBlank()) {
            SectionCard(stringResource(R.string.agent_transcript_preview, ui.exportFileName)) {
                Text(ui.exportText, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = vm::clearExport) { Text(stringResource(R.string.agent_close_preview)) }
            }
        }
    }
}

@Composable
private fun AgentModeRole(ui: AgentUi, vm: AgentViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Agent.MODES.forEach { mode ->
                    FilterChip(
                        selected = ui.settings.mode == mode,
                        onClick = { vm.setMode(mode) },
                        label = {
                            Text(
                                if (mode == "agent") stringResource(R.string.agent_mode_agent)
                                else stringResource(R.string.agent_mode_tutor)
                            )
                        }
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Agent.ROLES.forEach { role ->
                    FilterChip(
                        selected = ui.settings.role == role.id,
                        onClick = { vm.setRole(role.id) },
                        label = { Text(role.label) }
                    )
                }
            }
            val modeBody = if (ui.settings.mode == "agent") {
                stringResource(R.string.agent_mode_body_agent)
            } else {
                stringResource(R.string.agent_mode_body_tutor)
            }
            Text(
                stringResource(R.string.agent_role_line, modeBody, ui.role.label),
                style = MaterialTheme.typography.bodySmall
            )
            Text(ui.role.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun AgentSessions(ui: AgentUi, vm: AgentViewModel) {
    if (ui.sessions.isEmpty() && ui.activeId.isBlank() && ui.messages.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(stringResource(R.string.agent_conversations), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                ui.sessions.filterNot { it.archived }.forEach { session ->
                    FilterChip(
                        selected = ui.activeId == session.id,
                        onClick = { vm.selectSession(session.id) },
                        label = {
                            Text(
                                (if (session.pinned) "★ " else "") +
                                    session.title.ifBlank { stringResource(R.string.agent_untitled) }
                            )
                        }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (ui.activeId.isNotBlank()) {
                    TextButton(onClick = { vm.togglePinned(ui.activeId) }) {
                        Text(
                            if (ui.sessions.firstOrNull { it.id == ui.activeId }?.pinned == true) {
                                stringResource(R.string.agent_unpin)
                            } else {
                                stringResource(R.string.agent_pin)
                            }
                        )
                    }
                    TextButton(onClick = { vm.toggleArchived(ui.activeId) }) {
                        Text(stringResource(R.string.agent_archive))
                    }
                    TextButton(onClick = { vm.deleteSession(ui.activeId) }) {
                        Text(stringResource(R.string.agent_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentMessages(ui: AgentUi, vm: AgentViewModel) {
    SectionCard(stringResource(R.string.agent_chat)) {
        if (ui.messages.isEmpty()) {
            Text(
                stringResource(R.string.agent_chat_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            ui.messages.forEach { message ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (message.role == "user") stringResource(R.string.agent_you)
                        else stringResource(R.string.agent_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(message.content, style = MaterialTheme.typography.bodyMedium)
                    if (message.role != "user") CitationRow(message.content, ui)
                }
            }
        }
        if (ui.busy) Text(stringResource(R.string.agent_busy), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun AgentProposals(ui: AgentUi, vm: AgentViewModel) {
    if (ui.proposals.isEmpty() && ui.proposalStatus.isBlank()) return
    SectionCard(stringResource(R.string.agent_changes)) {
        when (ui.proposalStatus) {
            "applied" -> Text(stringResource(R.string.agent_proposal_applied))
            "partial" -> Text(stringResource(R.string.agent_proposal_partial))
            "declined" -> Text(stringResource(R.string.agent_proposal_declined))
            else -> Text(stringResource(R.string.agent_proposal_paused))
        }
        ui.proposals.forEachIndexed { index, proposal ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(proposal.tool.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
                    Text(Agent.proposalPreview(proposal), style = MaterialTheme.typography.bodySmall)
                    val sectionKept = proposal is Agent.Proposal.UpdateSection &&
                        ui.keptUris.containsKey(proposal.path.trim())
                    if (proposal is Agent.Proposal.UpdateSection) {
                        Text(
                            stringResource(
                                if (sectionKept) R.string.agent_section_kept_note else R.string.agent_needs_note
                            ),
                            color = if (sectionKept) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        if (proposal !is Agent.Proposal.UpdateSection || sectionKept) {
                            Button(onClick = { vm.applyProposal(index) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_apply)) }
                        }
                        OutlinedButton(onClick = { vm.declineProposal(index) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_decline)) }
                    }
                }
            }
        }
        if (ui.proposalErrors.isNotEmpty()) {
            Text(
                stringResource(R.string.agent_ignored, ui.proposalErrors.joinToString(" ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun AgentContext(ui: AgentUi, vm: AgentViewModel) {
    SectionCard(stringResource(R.string.agent_context_title)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            ContextChip(stringResource(R.string.agent_context_note), ui.settings.context.includeNote) { vm.toggleContext("note") }
            ContextChip(
                stringResource(R.string.agent_context_selection),
                ui.settings.context.includeSelection
            ) { vm.toggleContext("selection") }
            ContextChip(
                stringResource(R.string.agent_context_mentions),
                ui.settings.context.includeMentions
            ) { vm.toggleContext("mentions") }
            ContextChip(
                stringResource(R.string.agent_context_memory),
                ui.settings.context.includeMemory
            ) { vm.toggleContext("memory") }
            ContextChip(
                stringResource(R.string.agent_context_skills),
                ui.settings.context.includeSkills
            ) { vm.toggleContext("skills") }
        }
        Text(
            stringResource(R.string.agent_context_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (ui.settings.context.includeNote || ui.settings.context.includeSelection) {
            Text(
                stringResource(R.string.agent_choose_note),
                style = MaterialTheme.typography.labelMedium
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                ui.questions.take(12).forEach { question ->
                    FilterChip(selected = ui.selectedQuestionId == question.id, onClick = { vm.selectQuestion(question.id) }, label = { Text(question.id) })
                }
                ui.cards.take(8).forEach { card ->
                    FilterChip(selected = ui.selectedCardId == card.id, onClick = { vm.selectCard(card.id) }, label = { Text(card.title) })
                }
            }
            OutlinedTextField(
                value = ui.selectionText,
                onValueChange = vm::setSelection,
                label = { Text(stringResource(R.string.agent_selected_passage)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
        }
        val budget = ui.budget
        LinearProgressIndicator(
            progress = { (budget.ratio.coerceIn(0.0, 1.0)).toFloat() },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            stringResource(
                R.string.agent_tokens,
                Agent.formatTokenCount(budget.tokens),
                Agent.formatTokenCount(budget.limit)
            ) +
                when (budget.level) {
                    "over" -> stringResource(R.string.agent_tokens_over)
                    "warn" -> stringResource(R.string.agent_tokens_warn)
                    else -> ""
                },
            style = MaterialTheme.typography.bodySmall,
            color = if (budget.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
        )
        ui.usage?.let { usage ->
            Text(
                if (usage.exact) {
                    stringResource(
                        R.string.agent_usage,
                        Agent.formatTokenCount(usage.promptTokens),
                        Agent.formatTokenCount(usage.completionTokens)
                    )
                } else {
                    stringResource(
                        R.string.agent_usage_estimated,
                        Agent.formatTokenCount(usage.promptTokens),
                        Agent.formatTokenCount(usage.completionTokens)
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun ContextChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun AgentSearch(ui: AgentUi, vm: AgentViewModel) {
    SectionCard(stringResource(R.string.agent_search_title)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                value = ui.searchQuery,
                onValueChange = vm::setSearchQuery,
                label = { Text(stringResource(R.string.agent_search_label)) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = vm::search, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_search_button)) }
        }
        if (ui.passages.isEmpty()) {
            Text(
                stringResource(R.string.agent_no_matches),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            ui.passages.forEach { hit ->
                Column {
                    Text("${hit.path}:${hit.lineNumber}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(hit.line, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AgentComposer(ui: AgentUi, vm: AgentViewModel) {
    SectionCard(stringResource(R.string.agent_ask)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Agent.COMMANDS.forEach { command ->
                FilterChip(
                    selected = false,
                    onClick = { vm.setDraft("/${command.id} ") },
                    label = { Text("/${command.id}") }
                )
            }
        }
        OutlinedTextField(
            value = ui.draft,
            onValueChange = vm::setDraft,
            label = { Text(stringResource(R.string.agent_ask_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = vm::send,
                enabled = !ui.busy && ui.draft.isNotBlank(),
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) {
                Text(
                    if (ui.busy) stringResource(R.string.agent_sending)
                    else stringResource(R.string.agent_send)
                )
            }
            TextButton(onClick = { vm.setDraft("/compact") }) { Text("/compact") }
            TextButton(onClick = { vm.setDraft("/quiz ") }) { Text(stringResource(R.string.agent_quiz_me)) }
        }
        Text(
            stringResource(R.string.agent_commands),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun AgentActions(ui: AgentUi, vm: AgentViewModel, onSettings: () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        OutlinedButton(onClick = vm::compactChat, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_compact)) }
        OutlinedButton(onClick = vm::rewindLast, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_rewind)) }
        OutlinedButton(onClick = vm::forkLast, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_fork)) }
        OutlinedButton(onClick = vm::previewTranscript, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_preview_transcript)) }
        OutlinedButton(onClick = onSettings, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_settings)) }
    }
    if (ui.settings.journal.isNotEmpty()) {
        SectionCard(stringResource(R.string.agent_journal)) {
            ui.settings.journal.forEach { record ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Column(Modifier.weight(1f)) {
                        Text(record.changes.joinToString(", ") { it.path }, style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (record.undone) stringResource(R.string.agent_undone)
                            else stringResource(R.string.agent_applied),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    if (!record.undone) TextButton(onClick = { vm.undoEdit(record.id) }) { Text(stringResource(R.string.agent_undo)) }
                }
            }
        }
    }
}

@Composable
private fun AgentSettings(ui: AgentUi, vm: AgentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var fact by rememberSaveable { mutableStateOf("") }
    var project by rememberSaveable { mutableStateOf("") }
    var skillTitle by rememberSaveable { mutableStateOf("") }
    var skillText by rememberSaveable { mutableStateOf("") }
    // The PDF bytes are read here, because only the screen holds the resolver, and
    // the view model turns them into pages through the injected reader.
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = displayName(context, uri)
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes == null) vm.reportPdfUnreadable(name) else vm.attachPdf(name, bytes)
        }
    }
    val skillPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = displayName(context, uri)
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            if (text == null) vm.reportPdfUnreadable(name) else vm.importSkills(name, text)
        }
    }
    // A saved key is never put back into a field, so this only holds what was just typed.
    var keyDraft by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_back)) }
            Text(stringResource(R.string.agent_settings), style = MaterialTheme.typography.headlineSmall)
        }
        SectionCard(stringResource(R.string.agent_provider)) {
            Text(providerBlockerText(AgentProviders.MISSING_PROVIDER))
            Text(
                stringResource(R.string.agent_provider_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                AgentProviders.PRESETS.forEach { preset ->
                    FilterChip(
                        selected = ui.settings.provider.preset == preset.id,
                        onClick = { vm.setProviderPreset(preset.id) },
                        label = { Text(preset.label) }
                    )
                }
            }
            OutlinedTextField(
                value = ui.settings.provider.model,
                onValueChange = vm::setProviderModel,
                label = { Text(stringResource(R.string.agent_model_name)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = ui.settings.provider.baseUrl,
                onValueChange = vm::setProviderBaseUrl,
                label = { Text(stringResource(R.string.agent_base_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            val presetId = ui.settings.provider.preset
            val hasKey = presetId.isNotBlank() && presetId in ui.savedKeys
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it },
                label = { Text(stringResource(R.string.agent_key_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Text(
                stringResource(if (hasKey) R.string.agent_key_saved else R.string.agent_key_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Button(
                    onClick = { vm.saveProviderKey(keyDraft); keyDraft = "" },
                    enabled = presetId.isNotBlank() && keyDraft.isNotBlank(),
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.agent_key_save)) }
                if (hasKey) {
                    OutlinedButton(
                        onClick = vm::clearProviderKey,
                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.agent_key_clear)) }
                }
            }
            if (AgentProviders.normalizeBackend(ui.settings.provider.backend) == "opencode" || presetId == "opencode") {
                Text(
                    stringResource(R.string.agent_opencode_boundary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            FilterChip(
                selected = ui.settings.provider.reviewAgentEdits,
                onClick = { vm.setReviewAgentEdits(!ui.settings.provider.reviewAgentEdits) },
                label = { Text(stringResource(R.string.agent_review_edits)) }
            )
        }
        SectionCard(stringResource(R.string.agent_memory)) {
            Text(
                stringResource(R.string.agent_memory_body, Agent.MAX_FACTS, Agent.MAX_FACT)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(value = fact, onValueChange = { fact = it }, label = { Text(stringResource(R.string.agent_fact_label)) }, modifier = Modifier.weight(1f))
                Button(onClick = { vm.addMemory(fact); fact = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_add)) }
            }
            ui.settings.memory.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeMemory(saved.id) }) { Text(stringResource(R.string.agent_remove)) }
                }
            }
        }
        SectionCard(stringResource(R.string.agent_projects)) {
            Text(
                stringResource(
                    R.string.agent_projects_body,
                    Agent.MAX_PROJECTS,
                    Agent.MAX_PROJECT_NAME
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(value = project, onValueChange = { project = it }, label = { Text(stringResource(R.string.agent_project_name)) }, modifier = Modifier.weight(1f))
                Button(onClick = { vm.addProject(project); project = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_add)) }
            }
            ui.settings.projects.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeProject(saved.id) }) { Text(stringResource(R.string.agent_remove)) }
                }
            }
        }
        SectionCard(stringResource(R.string.agent_skills)) {
            Text(stringResource(R.string.agent_skills_body, Agent.MAX_SKILLS))
            OutlinedButton(
                onClick = { skillPicker.launch("text/*") },
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.agent_import_skills)) }
            OutlinedTextField(value = skillTitle, onValueChange = { skillTitle = it }, label = { Text(stringResource(R.string.agent_skill_title)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = skillText, onValueChange = { skillText = it }, label = { Text(stringResource(R.string.agent_skill_text)) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(onClick = { vm.addSkill(skillTitle, skillText); skillTitle = ""; skillText = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text(stringResource(R.string.agent_add_skill)) }
            ui.settings.skills.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeSkill(saved.path) }) { Text(stringResource(R.string.agent_remove)) }
                }
            }
        }
        SectionCard(stringResource(R.string.agent_pdfs)) {
            Text(
                stringResource(
                    R.string.agent_pdfs_body,
                    Agent.MAX_PDFS,
                    Agent.MAX_PDF_PAGES
                ),
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = { pdfPicker.launch("application/pdf") },
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.agent_attach_pdf)) }
            if (ui.settings.pdfs.isEmpty()) {
                Text(stringResource(R.string.agent_pdf_empty), style = MaterialTheme.typography.bodySmall)
            } else {
                ui.settings.pdfs.forEach { pdf ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        Text(
                            pluralStringResource(R.plurals.agent_pdf_attached, pdf.pages, pdf.path, pdf.pages),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { vm.removePdf(pdf.path) }) { Text(stringResource(R.string.agent_remove)) }
                    }
                }
            }
        }
        SectionCard(stringResource(R.string.agent_journal)) {
            if (ui.settings.journal.isEmpty()) {
                Text(stringResource(R.string.agent_no_edits))
            } else {
                ui.settings.journal.forEach { record ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        Column(Modifier.weight(1f)) {
                            Text(record.changes.joinToString(", ") { it.path }, style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (record.undone) stringResource(R.string.agent_undone)
                                else stringResource(R.string.agent_applied),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (!record.undone) TextButton(onClick = { vm.undoEdit(record.id) }) { Text(stringResource(R.string.agent_undo)) }
                    }
                }
            }
            Text(
                stringResource(
                    R.string.agent_journal_body,
                    AgentEdits.MAX_JOURNAL_RECORDS,
                    AgentEdits.MAX_CHANGES_PER_RECORD
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

/**
 * The provider blocker is one fixed sentence; the tests and the stored state keep
 * the English copy, so the screen swaps in the table's sentence for that case.
 */
@Composable
private fun providerBlockerText(message: String): String =
    if (message == AgentProviders.MISSING_PROVIDER) stringResource(R.string.agent_missing_provider) else message

/**
 * The view model keeps the English sentence on the error value, so the screen
 * swaps in the table's sentence for each known code and falls back otherwise.
 */
@Composable
private fun agentErrorText(ui: AgentUi): String = when (ui.errorCode) {
    "rejected_key" -> stringResource(R.string.agent_error_rejected_key)
    "rate_limited" -> stringResource(R.string.agent_error_rate_limited)
    "unreachable" -> stringResource(R.string.agent_error_unreachable)
    "no_key" -> stringResource(R.string.agent_error_no_key)
    "no_model" -> stringResource(R.string.agent_error_no_model)
    "no_base" -> stringResource(R.string.agent_error_no_base)
    "no_preset" -> stringResource(R.string.agent_error_no_preset)
    "opencode" -> stringResource(R.string.agent_error_opencode)
    "empty_reply" -> stringResource(R.string.agent_error_empty_reply)
    "server" -> stringResource(R.string.agent_error_server)
    "not_found" -> stringResource(R.string.agent_error_not_found)
    "note_not_kept" -> stringResource(R.string.agent_note_not_kept)
    "note_no_io" -> stringResource(R.string.agent_note_no_io)
    "note_unreadable" -> stringResource(R.string.agent_note_unreadable)
    "note_section_missing" -> stringResource(R.string.agent_note_section_missing)
    "note_write_failed" -> stringResource(R.string.agent_note_write_failed)
    "pdf_no_reader" -> stringResource(R.string.agent_error_pdf_no_reader)
    "pdf_no_name" -> stringResource(R.string.agent_error_pdf_no_name)
    "pdf_no_pages" -> stringResource(R.string.agent_error_pdf_no_pages)
    "pdf_too_many_pages" -> stringResource(R.string.agent_error_pdf_too_many_pages)
    "pdf_no_text" -> stringResource(R.string.agent_error_pdf_no_text)
    "pdf_too_large" -> stringResource(R.string.agent_error_pdf_too_large)
    "pdf_limit" -> stringResource(R.string.agent_error_pdf_limit)
    "pdf_unreadable" -> stringResource(R.string.agent_error_pdf_unreadable)
    "skills_empty" -> stringResource(R.string.agent_error_skills_empty)
    else -> providerBlockerText(ui.error)
}

/** The PDF and skill notices keep their file name and count on the stored value. */
@Composable
private fun agentNoticeText(ui: AgentUi): String = when (ui.noticeCode) {
    "pdf_attached" -> pluralStringResource(
        R.plurals.agent_pdf_attached,
        ui.noticeCount,
        ui.noticeArg,
        ui.noticeCount
    )
    "skills_imported" -> pluralStringResource(
        R.plurals.agent_skills_imported,
        ui.noticeCount,
        ui.noticeCount,
        ui.noticeArg
    )
    else -> ui.notice
}

/** The picked file's own name, which a content URI does not carry in its path. */
private fun displayName(context: Context, uri: Uri): String {
    val fallback = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "document" }
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0).orEmpty().ifBlank { fallback } else fallback
        } ?: fallback
    }.getOrDefault(fallback)
}

/**
 * The reply keeps the plugin's `[[path#Lnn]]` text. A citation whose path matches
 * a note the app kept gains **Open citation**; one that does not keeps its text
 * and gets no button, rather than a dead control.
 */
@Composable
private fun CitationRow(text: String, ui: AgentUi) {
    val opened = Agent.openableCitations(text, ui.keptUris)
    if (opened.isEmpty()) return
    val context = LocalContext.current
    var failed by remember(text) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        opened.forEach { (path, uri) ->
            TextButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(uri), context.contentResolver.getType(Uri.parse(uri)) ?: "text/plain")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    failed = try {
                        context.startActivity(intent)
                        false
                    } catch (e: Exception) {
                        true
                    }
                },
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.agent_open_citation, path)) }
        }
    }
    if (failed) {
        Text(
            stringResource(R.string.agent_open_citation_failed),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}
