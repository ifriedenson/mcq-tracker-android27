package com.mcq_tracker.ui.screens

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
    onStarterPack: (String) -> Unit
) {
    var showPaste by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }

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
        Text("Import", style = MaterialTheme.typography.displayLarge)
        Text(
            "One Markdown note per question, using the properties and sections MCQ Tracker writes in Obsidian. Nothing leaves this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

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
            TextButton(
                onClick = onSamples,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (questionCount == 0) "Load sample questions" else "Reload sample questions") }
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

        if (imports.running) {
            SectionCard("Importing") {
                CircularProgressIndicator()
                Text("Reading notes…", style = MaterialTheme.typography.bodyMedium)
            }
        }

        imports.error?.let { error ->
            SectionCard("Could not import") {
                Text(error, style = MaterialTheme.typography.bodyMedium)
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
                ) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }) { Text("Cancel") } }
        )
    }
}
