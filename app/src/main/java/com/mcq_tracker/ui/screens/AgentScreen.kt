package com.mcq_tracker.ui.screens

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
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Back") }
            Text("Study agent", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = vm::newChat, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("New chat") }
        }
        Text(
            "Ask about a question, your notes, or what to study next. Chats and review actions stay on this device.",
            style = MaterialTheme.typography.bodyMedium
        )
        ui.error.takeIf { it.isNotBlank() }?.let { message ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
                }
            }
        }
        ui.notice.takeIf { it.isNotBlank() }?.let { message ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(message, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text("Provider boundary", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android ports the prompts, context, parsing and review. It does not include a model, API key or OpenCode server, so this chat cannot call a provider until one is added.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(AgentProviders.MISSING_PROVIDER, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Text(
                    "A real run needs an OpenAI-compatible or Anthropic provider, its API key stored in the app's private settings, and a network connection. Local OpenCode is desktop-only.",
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
            SectionCard("Transcript preview — ${ui.exportFileName}") {
                Text(ui.exportText, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = vm::clearExport) { Text("Close preview") }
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
                        label = { Text(if (mode == "agent") "Agent" else "Tutor") }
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
            Text(
                (if (ui.settings.mode == "agent") {
                    "Direct API agent: it can propose new practice questions, cards and one safe body-section edit. Nothing is written until you review and apply the proposals."
                } else {
                    "Tutor mode: file-editing tools are switched off for this chat."
                }) + " Role: ${ui.role.label}.",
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
            Text("Conversations", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                ui.sessions.filterNot { it.archived }.forEach { session ->
                    FilterChip(
                        selected = ui.activeId == session.id,
                        onClick = { vm.selectSession(session.id) },
                        label = { Text((if (session.pinned) "★ " else "") + session.title.ifBlank { "Untitled chat" }) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (ui.activeId.isNotBlank()) {
                    TextButton(onClick = { vm.togglePinned(ui.activeId) }) { Text(if (ui.sessions.firstOrNull { it.id == ui.activeId }?.pinned == true) "Unpin" else "Pin") }
                    TextButton(onClick = { vm.toggleArchived(ui.activeId) }) { Text("Archive") }
                    TextButton(onClick = { vm.deleteSession(ui.activeId) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun AgentMessages(ui: AgentUi, vm: AgentViewModel) {
    SectionCard("Chat") {
        if (ui.messages.isEmpty()) {
            Text(
                "Ask about a question, your notes, or what to study next. Add a note or search your questions below to give the answer citations.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            ui.messages.forEach { message ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (message.role == "user") "You" else "Study agent",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(message.content, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (ui.busy) Text("The provider is working...", color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun AgentProposals(ui: AgentUi, vm: AgentViewModel) {
    if (ui.proposals.isEmpty() && ui.proposalStatus.isBlank()) return
    SectionCard("Agent changes") {
        when (ui.proposalStatus) {
            "applied" -> Text("Every proposed action was applied.")
            "partial" -> Text("Some proposed actions were applied; the rest are still waiting.")
            "declined" -> Text("No proposed action was applied.")
            else -> Text("These changes are paused. Review and apply only what you want written.")
        }
        ui.proposals.forEachIndexed { index, proposal ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(proposal.tool.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
                    Text(Agent.proposalPreview(proposal), style = MaterialTheme.typography.bodySmall)
                    if (proposal is Agent.Proposal.UpdateSection) {
                        Text(
                            "This needs an Obsidian Markdown note. Android has no vault, so this action cannot be applied.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        if (proposal !is Agent.Proposal.UpdateSection) {
                            Button(onClick = { vm.applyProposal(index) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Apply") }
                        }
                        OutlinedButton(onClick = { vm.declineProposal(index) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Decline") }
                    }
                }
            }
        }
        if (ui.proposalErrors.isNotEmpty()) {
            Text("Ignored: ${ui.proposalErrors.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun AgentContext(ui: AgentUi, vm: AgentViewModel) {
    SectionCard("Context for the next question") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            ContextChip("Note", ui.settings.context.includeNote) { vm.toggleContext("note") }
            ContextChip("Selection", ui.settings.context.includeSelection) { vm.toggleContext("selection") }
            ContextChip("Mentions", ui.settings.context.includeMentions) { vm.toggleContext("mentions") }
            ContextChip("Memory", ui.settings.context.includeMemory) { vm.toggleContext("memory") }
            ContextChip("Skills", ui.settings.context.includeSkills) { vm.toggleContext("skills") }
        }
        Text(
            "Nothing is read or sent while a switch is off. Note and selection are removed from the prompt when you turn them off.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (ui.settings.context.includeNote || ui.settings.context.includeSelection) {
            Text("Choose a local question or card as the current note:", style = MaterialTheme.typography.labelMedium)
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
                label = { Text("Selected passage (optional)") },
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
            "~${Agent.formatTokenCount(budget.tokens)} / ${Agent.formatTokenCount(budget.limit)} tokens" +
                when (budget.level) {
                    "over" -> " — over the local budget; the send is refused."
                    "warn" -> " — close to the local limit."
                    else -> ""
                },
            style = MaterialTheme.typography.bodySmall,
            color = if (budget.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun ContextChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun AgentSearch(ui: AgentUi, vm: AgentViewModel) {
    SectionCard("Search questions & cards") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                value = ui.searchQuery,
                onValueChange = vm::setSearchQuery,
                label = { Text("Search your notes") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = vm::search, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Search") }
        }
        if (ui.passages.isEmpty()) {
            Text("No matching notes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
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
    SectionCard("Ask") {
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
            label = { Text("Ask the study agent") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = vm::send,
                enabled = !ui.busy && ui.draft.isNotBlank(),
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text(if (ui.busy) "Sending..." else "Send") }
            TextButton(onClick = { vm.setDraft("/compact") }) { Text("/compact") }
            TextButton(onClick = { vm.setDraft("/quiz ") }) { Text("Quiz me") }
        }
        Text(
            "Tutor commands: /guide, /quiz, /confuse, /gap, /predict, /feynman, /mock. Commands are sent by tapping the chip; a real provider is still required.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun AgentActions(ui: AgentUi, vm: AgentViewModel, onSettings: () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        OutlinedButton(onClick = vm::compactChat, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Compact") }
        OutlinedButton(onClick = vm::rewindLast, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Rewind last") }
        OutlinedButton(onClick = vm::forkLast, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Fork last") }
        OutlinedButton(onClick = vm::previewTranscript, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Preview transcript") }
        OutlinedButton(onClick = onSettings, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Agent settings") }
    }
    if (ui.settings.journal.isNotEmpty()) {
        SectionCard("Local edit journal") {
            ui.settings.journal.forEach { record ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Column(Modifier.weight(1f)) {
                        Text(record.changes.joinToString(", ") { it.path }, style = MaterialTheme.typography.bodySmall)
                        Text(if (record.undone) "Undone" else "Applied", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (!record.undone) TextButton(onClick = { vm.undoEdit(record.id) }) { Text("Undo") }
                }
            }
        }
    }
}

@Composable
private fun AgentSettings(ui: AgentUi, vm: AgentViewModel, onBack: () -> Unit) {
    var fact by rememberSaveable { mutableStateOf("") }
    var project by rememberSaveable { mutableStateOf("") }
    var skillTitle by rememberSaveable { mutableStateOf("") }
    var skillText by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Back") }
            Text("Agent settings", style = MaterialTheme.typography.headlineSmall)
        }
        SectionCard("Provider") {
            Text(AgentProviders.MISSING_PROVIDER)
            Text(
                "The presets below mirror the plugin's provider list. They do not add a key or make a request. A real implementation must add a provider in Settings and store its key privately.",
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
                label = { Text("Model name (stored only)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            FilterChip(
                selected = ui.settings.provider.reviewAgentEdits,
                onClick = { vm.setReviewAgentEdits(!ui.settings.provider.reviewAgentEdits) },
                label = { Text("Review agent edits before applying") }
            )
        }
        SectionCard("Memory") {
            Text("Up to ${Agent.MAX_FACTS} facts, ${Agent.MAX_FACT} characters each. Keys and tokens are redacted before saving.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(value = fact, onValueChange = { fact = it }, label = { Text("Fact to remember") }, modifier = Modifier.weight(1f))
                Button(onClick = { vm.addMemory(fact); fact = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Add") }
            }
            ui.settings.memory.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeMemory(saved.id) }) { Text("Remove") }
                }
            }
        }
        SectionCard("Projects") {
            Text("Up to ${Agent.MAX_PROJECTS} projects, ${Agent.MAX_PROJECT_NAME} characters each. A saved conversation keeps its project name.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedTextField(value = project, onValueChange = { project = it }, label = { Text("Project name") }, modifier = Modifier.weight(1f))
                Button(onClick = { vm.addProject(project); project = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Add") }
            }
            ui.settings.projects.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeProject(saved.id) }) { Text("Remove") }
                }
            }
        }
        SectionCard("Skill notes") {
            Text("User-authored skill notes are local text; the plugin reads them from a vault folder. Up to ${Agent.MAX_SKILLS} notes are kept.")
            OutlinedTextField(value = skillTitle, onValueChange = { skillTitle = it }, label = { Text("Skill title") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = skillText, onValueChange = { skillText = it }, label = { Text("Skill instructions") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(onClick = { vm.addSkill(skillTitle, skillText); skillTitle = ""; skillText = "" }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) { Text("Add skill note") }
            ui.settings.skills.forEach { saved ->
                Row(Modifier.fillMaxWidth()) {
                    Text(saved.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.removeSkill(saved.path) }) { Text("Remove") }
                }
            }
        }
        SectionCard("PDF attachments") {
            Text(
                "The plugin attaches up to ${Agent.MAX_PDFS} PDFs, ${Agent.MAX_PDF_PAGES} pages each, and cites [[path#page=N]]. Android does not include a PDF page extractor or vault attachment picker, so this row stays Partial.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        SectionCard("Local edit journal") {
            if (ui.settings.journal.isEmpty()) {
                Text("No applied agent edits yet.")
            } else {
                ui.settings.journal.forEach { record ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        Column(Modifier.weight(1f)) {
                            Text(record.changes.joinToString(", ") { it.path }, style = MaterialTheme.typography.bodySmall)
                            Text(if (record.undone) "Undone" else "Applied", style = MaterialTheme.typography.labelSmall)
                        }
                        if (!record.undone) TextButton(onClick = { vm.undoEdit(record.id) }) { Text("Undo") }
                    }
                }
            }
            Text(
                "Keeps ${AgentEdits.MAX_JOURNAL_RECORDS} records, ${AgentEdits.MAX_CHANGES_PER_RECORD} changes each. Undo removes a locally created question or card; vault file edits are not covered.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
