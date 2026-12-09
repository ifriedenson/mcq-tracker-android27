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
import com.mcq_tracker.data.ImportedNoteStore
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.service_import_back)) }
        }
        Text(
            stringResource(R.string.service_import_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(stringResource(R.string.service_import_choose_title)) {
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
            ) { Text(stringResource(R.string.service_import_choose_file)) }
            OutlinedTextField(
                value = filename,
                onValueChange = { filename = it; vm.setFilename(it) },
                label = { Text(stringResource(R.string.service_import_filename)) },
                singleLine = true,
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pasted,
                onValueChange = { pasted = it; vm.setText(it) },
                label = { Text(stringResource(R.string.service_import_paste)) },
                minLines = 6,
                maxLines = 14,
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { vm.importText(pasted, filename) },
                enabled = !ui.running && pasted.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.service_import_import_pasted)) }
            if (ui.running) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CircularProgressIndicator()
                    Text(
                        stringResource(R.string.service_import_reading),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        ui.error.takeIf { it.isNotBlank() }?.let { error ->
            SectionCard(stringResource(R.string.service_import_error_title)) {
                Text(error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::clearMessage) {
                    Text(stringResource(R.string.service_import_dismiss))
                }
            }
        }

        ui.result?.let { result ->
            SectionCard(stringResource(R.string.service_import_complete_title)) {
                Text(importNotice(result), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(
                        R.string.service_import_counts,
                        result.total,
                        result.written.size,
                        result.skipped
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (result.written.isNotEmpty()) {
                    Text(
                        stringResource(R.string.service_import_new_notes),
                        style = MaterialTheme.typography.labelLarge
                    )
                    result.written.take(20).forEach { path ->
                        Text("• $path", style = MaterialTheme.typography.bodySmall)
                    }
                    if (result.written.size > 20) {
                        Text(
                            stringResource(R.string.service_import_more, result.written.size - 20),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                TextButton(onClick = vm::clearMessage) {
                    Text(stringResource(R.string.service_import_dismiss))
                }
            }
        }

        SectionCard(stringResource(R.string.service_import_notes_title)) {
            if (notes.isEmpty()) {
                Text(
                    stringResource(R.string.service_import_notes_empty),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    stringResource(R.string.service_import_notes_line, notes.size),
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
                        stringResource(R.string.service_import_more, notes.size - 100),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        SectionCard(stringResource(R.string.service_import_docs_title)) {
            Text(
                stringResource(R.string.service_import_docs_body),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.service_import_scan_body),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** The post-import line, translated from the result counts. */
@Composable
private fun importNotice(result: ImportedNoteStore.ImportResult): String = when {
    result.skipped > 0 && result.emptyOrTrashed > 0 -> stringResource(
        R.string.service_import_notice_both,
        result.service,
        result.written.size,
        result.folder,
        result.skipped,
        result.emptyOrTrashed
    )
    result.skipped > 0 -> stringResource(
        R.string.service_import_notice_skipped,
        result.service,
        result.written.size,
        result.folder,
        result.skipped
    )
    result.emptyOrTrashed > 0 -> stringResource(
        R.string.service_import_notice_empty,
        result.service,
        result.written.size,
        result.folder,
        result.emptyOrTrashed
    )
    else -> stringResource(
        R.string.service_import_notice_plain,
        result.service,
        result.written.size,
        result.folder
    )
}
