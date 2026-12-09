package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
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
import com.mcq_tracker.domain.ImportHealth
import com.mcq_tracker.domain.QtiArchive
import com.mcq_tracker.importer.ImportPreflight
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
    onServiceImport: () -> Unit,
    onOcr: () -> Unit = {}
) {
    var showPaste by remember { mutableStateOf(false) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var quickPaste by remember { mutableStateOf("") }
    var qtiMessage by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

    // A QTI package becomes one Quick add batch, so it takes the existing path.
    fun readQti(uri: Uri) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null) {
            qtiMessage = context.getString(R.string.import_qti_unreadable)
            return
        }
        val zipped = (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
        val result = QtiArchive.parse(bytes, zipped)
        if (result.ok) {
            qtiMessage = context.getString(R.string.import_qti_read, result.items.size)
            onQuickAdd(result.quickAdd())
        } else {
            qtiMessage = context.getString(
                when (result.code) {
                    "no_items" -> R.string.import_qti_no_items
                    "not_xml" -> R.string.import_qti_not_xml
                    "bad_zip" -> R.string.import_qti_bad_zip
                    "empty" -> R.string.import_qti_empty
                    "too_large" -> R.string.import_qti_too_large
                    else -> R.string.import_qti_not_base64
                }
            )
        }
    }
    val qtiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readQti(uri)
    }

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
            stringResource(R.string.import_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        imports.report?.let { report ->
            if (imports.pending != null) {
                SectionCard(stringResource(R.string.import_ready_title)) {
                    Text(
                        stringResource(R.string.import_report_title),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(importSummary(report), style = MaterialTheme.typography.bodyMedium)
                    if (report.skipped > 0) {
                        Text(
                            pluralStringResource(
                                R.plurals.import_skipped,
                                report.skipped,
                                report.skipped
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = !imports.running,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            pluralStringResource(
                                R.plurals.import_import_notes,
                                imports.pending.size,
                                imports.pending.size
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !imports.running,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.import_cancel)) }
                }
            } else if (!report.ok) {
                SectionCard(stringResource(R.string.import_check_title)) {
                    Text(
                        stringResource(R.string.import_report_title),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(importSummary(report), style = MaterialTheme.typography.bodyMedium)
                    if (report.message.isNotBlank()) {
                        Text(importMessage(report.messageCode), style = MaterialTheme.typography.bodyMedium)
                    }
                    report.grouped.take(8).forEach { (problem, rows) ->
                        Text("$problem (${rows.size})", style = MaterialTheme.typography.labelLarge)
                        rows.take(8).forEach { row -> Text("• ${row.path}", style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }

        if (imports.running) {
            SectionCard(stringResource(R.string.import_importing_title)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.import_reading), style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionCard(stringResource(R.string.import_from_notes)) {
            Button(
                onClick = { folderPicker.launch(null) },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_choose_folder)) }
            OutlinedButton(
                onClick = {
                    filePicker.launch(
                        arrayOf("text/markdown", "text/plain", "application/octet-stream")
                    )
                },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_choose_files)) }
            OutlinedButton(
                onClick = { showPaste = true },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_paste_note)) }
            OutlinedButton(
                onClick = { showQuickAdd = true },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_paste_questions)) }
            TextButton(
                onClick = onSamples,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (questionCount == 0) stringResource(R.string.import_load_samples)
                    else stringResource(R.string.import_reload_samples)
                )
            }
        }

        SectionCard(stringResource(R.string.ocr_entry_title)) {
            Text(
                stringResource(R.string.ocr_entry_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onOcr,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.ocr_entry_action)) }
        }
        SectionCard(stringResource(R.string.import_qti_title)) {
            Text(
                stringResource(R.string.import_qti_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (qtiMessage.isNotEmpty()) {
                Text(qtiMessage, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = { qtiPicker.launch(arrayOf("*/*")) },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_qti_action)) }
        }

        SectionCard(stringResource(R.string.import_other_app_title)) {
            Text(
                stringResource(R.string.import_other_app_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onServiceImport,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_app_export)) }
        }

        SectionCard(stringResource(R.string.import_starter_title)) {
            Text(
                stringResource(R.string.import_starter_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = { onStarterPack("ap-world") },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_ap_world)) }
            OutlinedButton(
                onClick = { onStarterPack("sat-math") },
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_sat_math)) }
        }

        imports.error?.let { error ->
            if (imports.report == null) {
                SectionCard(stringResource(R.string.import_failed_title)) {
                    val failedText = if (imports.errorCode.isBlank()) error else importMessage(imports.errorCode)
                    Text(failedText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        SectionCard(stringResource(R.string.import_scan_title)) {
            Text(
                stringResource(R.string.import_scan_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onScan,
                enabled = !imports.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.import_scan_button)) }
            imports.health?.let { health ->
                Text(healthSummary(health), style = MaterialTheme.typography.bodyMedium)
                if (health.unstamped > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.import_unstamped,
                            health.unstamped,
                            health.unstamped
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                if (health.missingFiles > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.import_health_files_missing,
                            health.missingFiles,
                            health.missingFiles
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                health.broken.take(20).forEach { note ->
                    Text(note.path, style = MaterialTheme.typography.labelLarge)
                    if (note.problems.isNotEmpty()) {
                        Text(
                            problemLine(note.problems),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (note.uriState == ImportHealth.UriState.MISSING ||
                        note.uriState == ImportHealth.UriState.UNREADABLE
                    ) {
                        Text(
                            fileProblemLine(note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (health.broken.size > 20) {
                    Text(
                        stringResource(R.string.import_more, health.broken.size - 20),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        imports.summary?.let { summary ->
            SectionCard(stringResource(R.string.import_complete_title)) {
                Text(
                    stringResource(
                        R.string.import_counts,
                        summary.imported,
                        summary.updated,
                        summary.skipped
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (summary.cards.isNotEmpty()) {
                    Text(
                        pluralStringResource(
                            R.plurals.import_note_cards_added,
                            summary.cards.size,
                            summary.cards.size
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (summary.cardIssues > 0) {
                    Text(
                        pluralStringResource(
                            R.plurals.import_note_card_issue,
                            summary.cardIssues,
                            summary.cardIssues
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (summary.total == 0) {
                    Text(
                        stringResource(R.string.import_none_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                if (summary.issues.isNotEmpty()) {
                    Text(stringResource(R.string.import_needs_attention), style = MaterialTheme.typography.labelLarge)
                    summary.issues.take(8).forEach { issue ->
                        Text("• $issue", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (summary.duplicates.isNotEmpty()) {
                    Text(stringResource(R.string.import_duplicates), style = MaterialTheme.typography.labelLarge)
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
            title = { Text(stringResource(R.string.import_paste_note_title)) },
            text = {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    minLines = 6,
                    maxLines = 12,
                    label = { Text(stringResource(R.string.import_markdown)) },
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
                ) { Text(stringResource(R.string.import_check)) }
            },
            dismissButton = {
                TextButton(onClick = { showPaste = false }) {
                    Text(stringResource(R.string.import_cancel))
                }
            }
        )
    }

    if (showQuickAdd) {
        AlertDialog(
            onDismissRequest = { showQuickAdd = false },
            title = { Text(stringResource(R.string.import_paste_questions)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(
                        stringResource(R.string.import_quick_help),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = quickPaste,
                        onValueChange = { quickPaste = it },
                        minLines = 6,
                        maxLines = 12,
                        label = { Text(stringResource(R.string.import_quick_hint)) },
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
                ) { Text(stringResource(R.string.import_check)) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickAdd = false }) {
                    Text(stringResource(R.string.import_cancel))
                }
            }
        )
    }
}

/** The report summary line, built from parts so both languages read correctly. */
@Composable
private fun importSummary(report: ImportPreflight.Report): String {
    val parts = ArrayList<String>()
    parts += pluralStringResource(R.plurals.import_questions_ready, report.questions, report.questions)
    if (report.skipped > 0) parts += stringResource(R.string.import_part_skipped, report.skipped)
    if (report.problems.isNotEmpty()) parts += stringResource(R.string.import_part_problems, report.problems.size)
    return parts.joinToString(" · ")
}

/** The scan summary, translated from the report code. */
@Composable
private fun healthSummary(health: ImportHealth.Report): String = when (health.summaryCode) {
    "empty" -> stringResource(R.string.import_health_empty)
    "all_ok" -> pluralStringResource(R.plurals.import_health_all_ok, health.valid, health.valid)
    else -> stringResource(R.string.import_health_mixed, health.valid, health.broken.size)
}

/** The plugin's message line, chosen by code. */
@Composable
private fun importMessage(code: String): String = when (code) {
    "no_notes" -> stringResource(R.string.import_message_no_notes)
    "no_questions" -> stringResource(R.string.import_message_no_questions)
    "nothing" -> stringResource(R.string.import_message_nothing)
    else -> ""
}

/** #55: the kept file problem for one row, translated from its state. */
@Composable
private fun fileProblemLine(note: ImportHealth.Broken): String = when (note.uriState) {
    ImportHealth.UriState.MISSING -> stringResource(R.string.import_health_uri_missing, note.path)
    ImportHealth.UriState.UNREADABLE -> stringResource(R.string.import_health_uri_unreadable, note.path)
    else -> note.fileProblem
}

/** One problem line: each item is translated on its own, then joined. */
@Composable
private fun problemLine(problems: List<String>): String {
    val parts = ArrayList<String>()
    for (one in problems) {
        when (ImportPreflight.problemCode(one)) {
            "no_id" -> parts += stringResource(R.string.import_problem_no_id)
            "no_answer" -> parts += stringResource(R.string.import_problem_no_answer)
            "no_choices" -> parts += stringResource(R.string.import_problem_no_choices)
            "duplicate" -> parts += stringResource(R.string.import_problem_duplicate, ImportPreflight.problemArg(one))
            else -> parts += one
        }
    }
    return "• " + parts.joinToString(", ")
}
