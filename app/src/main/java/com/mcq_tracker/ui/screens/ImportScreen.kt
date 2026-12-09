package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.ui.ImportUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Import entry point. A question vault is a folder of Markdown notes, so the
 * app reads a picked folder, picked files, pasted Markdown, or the samples.
 */
@Composable
fun ImportScreen(
    imports: ImportUi,
    questionCount: Int,
    onTree: (Uri) -> Unit,
    onDocuments: (List<Uri>) -> Unit,
    onSamples: () -> Unit,
    onText: (String) -> Unit,
    onQuickAdd: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onScan: () -> Unit,
    onStarterPack: (String) -> Unit,
    onServiceImport: () -> Unit
) {
    var showPaste by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var quickPaste by remember { mutableStateOf("") }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onTree(uri)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onDocuments(uris)
    }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.import_title), style = MaterialTheme.typography.displayLarge)
        Text(
            "One Markdown note per question, using the properties and sections MCQ Tracker writes in Obsidian. Nothing leaves this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        imports.report?.let { report ->
            if (imports.pending != null) {
                SectionCard("Ready to import") {
                    Text(report.label, style = MaterialTheme.typography.labelLarge)
                    Text(report.summary, style = MaterialTheme.typography.bodyMedium)
                    if (report.skipped > 0) {
                        Text(
                            "${report.skipped} non-question note${if (report.skipped == 1) " was" else "s were"} skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !imports.running,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Import ${imports.pending.size} note${if (imports.pending.size == 1) "" else "s"}") }
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !imports.running,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Cancel") }
                }
            } else if (!report.ok) {
                SectionCard("Check the source") {
                    Text(report.label, style = MaterialTheme.typography.labelLarge)
                    Text(report.summary, style = MaterialTheme.typography.bodyMedium)
                    if (report.message.isNotBlank()) Text(report.message, style = MaterialTheme.typography.bodyMedium)
                    report.grouped.take(8).forEach { (problem, rows) ->
                        Text("$problem (${rows.size})", style = MaterialTheme.typography.labelLarge)
                        rows.take(8).forEach { row -> Text("• ${row.path}", style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }

        if (imports.running) {
            SectionCard("Importing") {
                CircularProgressIndicator()
                Text("Reading notes…", style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionCard("From your notes") {
            Button(
                onClick = { folderPicker.launch(null) },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Choose a folder") }
            OutlinedButton(
                onClick = {
                    filePicker.launch(
                        arrayOf("text/markdown", "text/plain", "application/octet-stream")
                    )
                },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Choose files") }
            OutlinedButton(
                onClick = { showPaste = true },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Paste a note") }
            OutlinedButton(
                onClick = { showQuickAdd = true },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Paste questions") }
            TextButton(
                onClick = onSamples,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (questionCount == 0) "Load sample questions" else "Reload sample questions") }
        }

        SectionCard("From another app") {
            Text(
                "Import an Evernote, Google Keep, Airtable, Notion, Bear or Roam export as local notes. " +
                    "Content decides the format, so the notes can be browsed and searched on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onServiceImport,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Import an app export") }
        }

        SectionCard("Starter packs") {
            Text(
                "The plugin's two original packs, imported as ordinary questions you can edit or delete.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = { onStarterPack("ap-world") },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Add AP World History pack (12 questions)") }
            OutlinedButton(
                onClick = { onStarterPack("sat-math") },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Add SAT Math pack (10 questions)") }
        }

        imports.error?.let { error ->
            if (imports.report == null) {
                SectionCard("Could not import") {
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SectionCard("Broken note scan") {
            Text(
                "Check the question notes you have already imported. This only reports; it never repairs or deletes a note.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onScan,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Scan question notes") }
            imports.health?.let { health ->
                Text(health.summary, style = MaterialTheme.typography.bodyMedium)
                if (health.unstamped > 0) {
                    Text(
                        "${health.unstamped} note${if (health.unstamped == 1) " has" else "s have"} no source file stamped. " +
                            "Android does not keep the picked folder after import, so it cannot re-check a source file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                health.broken.take(20).forEach { note ->
                    Text(note.path, style = MaterialTheme.typography.labelLarge)
                    Text("• ${note.problems.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                }
                if (health.broken.size > 20) {
                    Text(
                        "…and ${health.broken.size - 20} more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        imports.summary?.let { summary ->
            SectionCard("Import complete") {
                Text(
                    "${summary.imported} new · ${summary.updated} updated · ${summary.skipped} skipped",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (summary.total == 0) {
                    Text(
                        "No question notes were found. Each note needs a question and answer, answer choices, or a question_type property.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                if (summary.issues.isNotEmpty()) {
                    Text("Needs attention", style = MaterialTheme.typography.labelLarge)
                    summary.issues.take(8).forEach { issue ->
                        Text("• $issue", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (summary.duplicates.isNotEmpty()) {
                    Text("Duplicates skipped", style = MaterialTheme.typography.labelLarge)
                    summary.duplicates.take(5).forEach { duplicate ->
                        Text("• $duplicate", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    if (showPaste) {
        AlertDialog(
            onDismissRequest = { showPaste = false },
            title = { Text("Paste a question note") },
            text = {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    minLines = 6,
                    maxLines = 12,
                    label = { Text("Markdown") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPaste = false
                        onText(pasted)
                        pasted = ""
                    },
                    enabled = pasted.isNotBlank()
                ) { Text("Check") }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }) { Text("Cancel") } }
        )
    }

    if (showQuickAdd) {
        AlertDialog(
            onDismissRequest = { showQuickAdd = false },
            title = { Text("Paste questions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(
                        "One block per question: start with Q:, put choices on A. and B. lines, then Answer:. Separate blocks with a blank line or ---.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = quickPaste,
                        onValueChange = { quickPaste = it },
                        minLines = 6,
                        maxLines = 12,
                        label = { Text("Q: …\nA. …\nB. …\nAnswer: …") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showQuickAdd = false
                        onQuickAdd(quickPaste)
                        quickPaste = ""
                    },
                    enabled = quickPaste.isNotBlank()
                ) { Text("Check") }
            },
            dismissButton = { TextButton(onClick = { showQuickAdd = false }) { Text("Cancel") } }
        )
    }
}
