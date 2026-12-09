package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcq_tracker.ui.ServiceImportViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Port of the plugin's service-export importer (`service-import.js`) and its
 * clipboard/file entry points. The export stays on the phone, becomes one
 * local note per record, and a repeated import skips notes already there.
 */
@Composable
fun ServiceImportScreen(vm: ServiceImportViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    val notes by vm.notes.collectAsState()
    var pasted by rememberSaveable { mutableStateOf("") }
    var filename by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importUri(uri)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.service_import_title), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(
            "Import notes from Evernote (.enex), Google Keep (JSON or HTML), Airtable (JSON or CSV), " +
                "Notion (CSV or Markdown), Bear Markdown or Roam JSON. Content decides the format, so a " +
                "renamed export still works. Nothing leaves this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard("Choose or paste an export") {
            OutlinedButton(
                onClick = {
                    picker.launch(
                        arrayOf(
                            "text/*",
                            "application/json",
                            "application/xml",
                            "application/octet-stream"
                        )
                    )
                },
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Choose an export file") }
            OutlinedTextField(
                value = filename,
                onValueChange = { filename = it; vm.setFilename(it) },
                label = { Text("File name (optional, for Notion .md detection)") },
                singleLine = true,
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pasted,
                onValueChange = { pasted = it; vm.setText(it) },
                label = { Text("Paste the export text") },
                minLines = 6,
                maxLines = 14,
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { vm.importText(pasted, filename) },
                enabled = !ui.running && pasted.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Import pasted export") }
            if (ui.running) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CircularProgressIndicator()
                    Text("Reading the export…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        ui.error.takeIf { it.isNotBlank() }?.let { error ->
            SectionCard("Could not import that export") {
                Text(error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
            }
        }

        ui.result?.let { result ->
            SectionCard("Import complete") {
                Text(result.notice, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${result.total} record${if (result.total == 1) "" else "s"} read · " +
                        "${result.written.size} written · ${result.skipped} already there",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (result.written.isNotEmpty()) {
                    Text("New notes", style = MaterialTheme.typography.labelLarge)
                    result.written.take(20).forEach { path ->
                        Text("• $path", style = MaterialTheme.typography.bodySmall)
                    }
                    if (result.written.size > 20) {
                        Text("…and ${result.written.size - 20} more.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
            }
        }

        SectionCard("Imported notes") {
            if (notes.isEmpty()) {
                Text(
                    "No imported notes yet. Each export record becomes one local note with its title, " +
                        "tags, date and source service kept.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    "${notes.size} local note${if (notes.size == 1) "" else "s"} · newest first",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                notes.take(100).forEach { note ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(note.service, note.created, note.tags.joinToString(" ") { "#$it" })
                                .filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(note.path, style = MaterialTheme.typography.labelSmall)
                        if (note.body.isNotBlank()) {
                            Text(
                                note.body.replace(Regex("\\s+"), " ").take(240),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                if (notes.size > 100) {
                    Text(
                        "…and ${notes.size - 100} more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        SectionCard("Documents and paper scans (Partial)") {
            Text(
                "The document importer around the provider seam is ported for Word, PowerPoint, " +
                    "OpenDocument, text, Markdown, CSV, HTML and RTF, including page ranges, the readability " +
                    "gate, 9,000-character/5-page chunks and the exact extraction prompt and reply parser. " +
                    "It cannot finish here: PDF text extraction needs a PDF text engine, and turning pages " +
                    "into questions needs a configured AI provider.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "OCR keeps the plugin's vision prompt, cleanup and note builder, and the paper scanner keeps " +
                    "its JPEG validation, crop/rotation geometry and PDF writer. It cannot finish here: " +
                    "Android has no bundled OCR engine, there is no configured vision provider, and this batch " +
                    "adds no camera capture screen.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
