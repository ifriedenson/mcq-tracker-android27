package com.mcq_tracker.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.mcq_tracker.domain.DataBrowser
import com.mcq_tracker.domain.NoteMarkdown
import com.mcq_tracker.ui.DataUiState
import com.mcq_tracker.ui.DataViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * The Data tab: a local browser for every note the app owns, the study bundle
 * backup/restore path, and a manual Markdown write-back. The plugin browses the
 * Obsidian vault and writes into the original note; this screen names the
 * replacement clearly instead of pretending a vault exists.
 */
@Composable
fun DataScreen(vm: DataViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    val context = LocalContext.current
    var pendingBundle by remember { mutableStateOf<PendingFile?>(null) }
    var pendingNote by remember { mutableStateOf<PendingFile?>(null) }
    var selected by remember { mutableStateOf<DataBrowser.Row?>(null) }
    var saved by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var search by rememberSaveable { mutableStateOf("") }

    val bundleSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val job = pendingBundle
        pendingBundle = null
        if (uri == null || job == null) return@rememberLauncherForActivityResult
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(job.bytes) } ?: error("No output stream")
        }
        if (written.isSuccess) saved = uri to job.mime else vm.report("Could not write that bundle. Pick another location and try again.")
    }
    val noteSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val job = pendingNote
        pendingNote = null
        if (uri == null || job == null) return@rememberLauncherForActivityResult
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(job.text.toByteArray(Charsets.UTF_8)) }
                ?: error("No output stream")
        }
        if (written.isSuccess) saved = uri to job.mime else vm.report("Could not write that note copy. Pick another location and try again.")
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("No input stream")
        }.getOrElse {
            vm.report("Could not read that file. Choose a study bundle ZIP and try again.")
            return@rememberLauncherForActivityResult
        }
        vm.prepareImport(bytes)
    }

    fun saveBundle() {
        val built = vm.buildBundle() ?: return
        pendingBundle = PendingFile(vm.lastSavedBundleName(), built.bytes, "", "application/zip")
        bundleSaver.launch(vm.lastSavedBundleName())
    }

    fun saveNote(row: DataBrowser.Row) {
        val text = when (row.kind) {
            "Question" -> ui.questions.firstOrNull { it.id == row.id }
                ?.let { NoteMarkdown.question(it, row.path) }
            "Flashcard", "Vocabulary" -> ui.cards.firstOrNull { it.id == row.id }
                ?.let { NoteMarkdown.card(it) }
            else -> null
        } ?: return
        val name = row.path.substringAfterLast('/').ifBlank { "${row.id}.md" }.let {
            if (it.endsWith(".md", true)) it else "$it.md"
        }
        pendingNote = PendingFile(name, text.toByteArray(Charsets.UTF_8), text, "text/markdown")
        noteSaver.launch(name)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Data", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(
            "A study bundle is one ZIP with the plugin's manifest, README and one Markdown note per " +
                "question and card. Notes are rebuilt from the local row, because this app has no vault " +
                "to copy byte for byte. A restore only adds new notes and never overwrites a different one. " +
                "A question imported from a file can update that file in place; it keeps every line you " +
                "typed and rewrites only the tracked properties.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard("Local notes") {
            Text(
                "${ui.questions.size} question(s) · ${ui.cards.size} card(s) · " +
                    "${ui.importedNotes.size} imported note(s)",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = search,
                onValueChange = {
                    search = it
                    vm.setQuery(it)
                },
                label = { Text("Search titles and paths") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(
                    onClick = { vm.setPinnedOnly(!ui.pinnedOnly) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text(if (ui.pinnedOnly) "Show all notes" else "Pinned only") }
                if (ui.pinned.isNotEmpty()) {
                    Text("${ui.pinned.size} pinned", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (ui.rows.isEmpty()) {
                Text(
                    if (search.isBlank()) "No local notes yet. Import questions or add a card first."
                    else "No notes match that search.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                ui.rows.take(60).forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(row.kind, row.meta, DataBrowser.relative(row.updatedAt, System.currentTimeMillis()))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { selected = row }) { Text("Open") }
                        TextButton(onClick = { vm.togglePin(row.path) }) {
                            Text(if (row.path in ui.pinned) "Unpin" else "Pin")
                        }
                    }
                }
                if (ui.rows.size > 60) {
                    Text(
                        "Showing the first 60 of ${ui.rows.size} notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        SectionCard("Study bundle") {
            Text(
                "Writes ${vm.lastSavedBundleName()} through the system file picker. " +
                    "Export includes all ${ui.questions.size} question(s) and ${ui.cards.size} card(s).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = ::saveBundle,
                enabled = !ui.running && (ui.questions.isNotEmpty() || ui.cards.isNotEmpty()),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Export study bundle") }
            OutlinedButton(
                onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Import a study bundle") }
            if (ui.running) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CircularProgressIndicator()
                    Text("Restoring notes…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        ui.plan?.let { plan ->
            SectionCard("Restore preview") {
                Text(
                    "${plan.creates.size} to add · ${plan.identical.size} already there · " +
                        "${plan.conflicts.size} conflict(s) · ${plan.invalid.size} invalid",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (plan.creates.isEmpty()) {
                    Text(
                        "Nothing new to add. Existing notes are left exactly as they are.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Text(
                        plan.creates.take(8).joinToString("\n") { "• ${it.path}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (plan.creates.size > 8) Text("…and ${plan.creates.size - 8} more.", style = MaterialTheme.typography.bodySmall)
                }
                if (plan.conflicts.isNotEmpty()) {
                    Text(
                        "Conflicts are not overwritten: " + plan.conflicts.take(4).joinToString(", ") { it.path },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = vm::applyPlan,
                        enabled = plan.creates.isNotEmpty() && !ui.running,
                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                    ) { Text("Add ${plan.creates.size} note(s)") }
                    TextButton(onClick = vm::dismissPlan) { Text("Cancel") }
                }
            }
        }

        if (ui.message.isNotBlank()) {
            Text(ui.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        ui.bundleManifest?.let { manifest ->
            Text(
                "Bundle: schema ${manifest.schema} · exported ${manifest.exported} · " +
                    "${manifest.questions.size} questions, ${manifest.cards.size} cards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        saved?.let { (uri, mime) ->
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share saved file"))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Share the saved file") }
        }

        SectionCard("CouchDB sync") {
            Text(
                "Not connected. The app has no CouchDB transport, credentials or network permission, " +
                    "so remote merge and conflict reporting are not available on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard("Pending attempts") {
            Text(
                "Local Room writes are atomic, so there is no failed-note write to queue. " +
                    "The plugin's retry queue would only be needed once attempts are written to a remote vault.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Back") }
    }

    selected?.let { row ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(row.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(row.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    Text(row.detail.ifBlank { "No preview text." }, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                val question = if (row.kind == "Question") ui.questions.firstOrNull { it.id == row.id } else null
                when {
                    question != null && question.sourceUri.isNotBlank() -> Row {
                        TextButton(onClick = { saveNote(row); selected = null }) { Text("Write back a copy") }
                        TextButton(onClick = { vm.writeBack(row.id); selected = null }) { Text("Update the note") }
                    }
                    row.kind == "Question" || row.kind == "Flashcard" || row.kind == "Vocabulary" ->
                        TextButton(onClick = {
                            saveNote(row)
                            selected = null
                        }) { Text("Write back a copy") }
                    else -> TextButton(onClick = { selected = null }) { Text("Close") }
                }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } }
        )
    }
}

private data class PendingFile(val name: String, val bytes: ByteArray, val text: String, val mime: String)
