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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.mcq_tracker.R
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

    val writeBundleFailed = stringResource(R.string.data_write_bundle_failed)
    val writeNoteFailed = stringResource(R.string.data_write_note_failed)
    val readFileFailed = stringResource(R.string.data_read_file_failed)
    val openNoteFailed = stringResource(R.string.data_open_note_failed)
    val noSourceNote = stringResource(R.string.data_no_source_note)

    val bundleSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val job = pendingBundle
        pendingBundle = null
        if (uri == null || job == null) return@rememberLauncherForActivityResult
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(job.bytes) } ?: error("No output stream")
        }
        if (written.isSuccess) saved = uri to job.mime else vm.report(writeBundleFailed)
    }
    val noteSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val job = pendingNote
        pendingNote = null
        if (uri == null || job == null) return@rememberLauncherForActivityResult
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(job.text.toByteArray(Charsets.UTF_8)) }
                ?: error("No output stream")
        }
        if (written.isSuccess) saved = uri to job.mime else vm.report(writeNoteFailed)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("No input stream")
        }.getOrElse {
            vm.report(readFileFailed)
            return@rememberLauncherForActivityResult
        }
        vm.prepareImport(bytes)
    }

    /** #58: open the note the row came from, through the grant kept at import. */
    fun openNote(uriText: String) {
        val uri = Uri.parse(uriText)
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime ?: "text/plain")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (runCatching { context.startActivity(view) }.isFailure) vm.report(openNoteFailed)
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
            Text(stringResource(R.string.data_title), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack) { Text(stringResource(R.string.data_back)) }
        }
        Text(
            stringResource(R.string.data_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(stringResource(R.string.data_local_notes_title)) {
            Text(
                stringResource(
                    R.string.data_notes_summary,
                    pluralStringResource(R.plurals.data_question_count, ui.questions.size, ui.questions.size),
                    pluralStringResource(R.plurals.data_card_count, ui.cards.size, ui.cards.size),
                    pluralStringResource(R.plurals.data_imported_note_count, ui.importedNotes.size, ui.importedNotes.size)
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = search,
                onValueChange = {
                    search = it
                    vm.setQuery(it)
                },
                label = { Text(stringResource(R.string.data_search_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(
                    onClick = { vm.setPinnedOnly(!ui.pinnedOnly) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        stringResource(
                            if (ui.pinnedOnly) R.string.data_show_all_notes else R.string.data_pinned_only
                        )
                    )
                }
                if (ui.pinned.isNotEmpty()) {
                    Text(
                        pluralStringResource(R.plurals.data_pinned_count, ui.pinned.size, ui.pinned.size),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (ui.rows.isEmpty()) {
                Text(
                    stringResource(if (search.isBlank()) R.string.data_empty_no_notes else R.string.data_empty_no_match),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                ui.rows.take(60).forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(row.kind, row.meta, relativeText(row.updatedAt))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { selected = row }) { Text(stringResource(R.string.data_open)) }
                        val target = DataBrowser.openFor(row)
                        if (target is DataBrowser.Open.Kept) {
                            TextButton(onClick = { openNote(target.uri) }) {
                                Text(stringResource(R.string.data_open_note))
                            }
                        }
                        TextButton(onClick = { vm.togglePin(row.path) }) {
                            Text(stringResource(if (row.path in ui.pinned) R.string.data_unpin else R.string.data_pin))
                        }
                    }
                }
                if (ui.rows.size > 60) {
                    Text(
                        stringResource(R.string.data_showing_first, 60, ui.rows.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        SectionCard(stringResource(R.string.data_bundle_title)) {
            Text(
                stringResource(
                    R.string.data_bundle_text,
                    vm.lastSavedBundleName(),
                    pluralStringResource(R.plurals.data_question_count, ui.questions.size, ui.questions.size),
                    pluralStringResource(R.plurals.data_card_count, ui.cards.size, ui.cards.size)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = ::saveBundle,
                enabled = !ui.running && (ui.questions.isNotEmpty() || ui.cards.isNotEmpty()),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.data_export_bundle)) }
            OutlinedButton(
                onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                enabled = !ui.running,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.data_import_bundle)) }
            if (ui.running) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.data_restoring), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        ui.plan?.let { plan ->
            SectionCard(stringResource(R.string.data_restore_preview_title)) {
                Text(
                    stringResource(
                        R.string.data_restore_counts,
                        plan.creates.size,
                        plan.identical.size,
                        plan.conflicts.size,
                        plan.invalid.size
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (plan.creates.isEmpty()) {
                    Text(
                        stringResource(R.string.data_restore_nothing_new),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Text(
                        plan.creates.take(8).joinToString("\n") { "• ${it.path}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (plan.creates.size > 8) {
                        Text(
                            stringResource(R.string.data_restore_more, plan.creates.size - 8),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (plan.conflicts.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.data_restore_conflicts,
                            plan.conflicts.take(4).joinToString(", ") { it.path }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = vm::applyPlan,
                        enabled = plan.creates.isNotEmpty() && !ui.running,
                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            pluralStringResource(
                                R.plurals.data_restore_add,
                                plan.creates.size,
                                plan.creates.size
                            )
                        )
                    }
                    TextButton(onClick = vm::dismissPlan) { Text(stringResource(R.string.data_cancel)) }
                }
            }
        }

        if (ui.message.isNotBlank()) {
            Text(ui.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        ui.bundleManifest?.let { manifest ->
            Text(
                stringResource(
                    R.string.data_bundle_manifest,
                    manifest.schema,
                    manifest.exported,
                    pluralStringResource(R.plurals.data_question_count, manifest.questions.size, manifest.questions.size),
                    pluralStringResource(R.plurals.data_card_count, manifest.cards.size, manifest.cards.size)
                ),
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
                    context.startActivity(Intent.createChooser(send, null))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.data_share_saved)) }
        }

        SectionCard(stringResource(R.string.data_couch_title)) {
            Text(
                stringResource(R.string.data_couch_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(stringResource(R.string.data_pending_title)) {
            Text(
                stringResource(R.string.data_pending_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.data_back)) }
    }

    selected?.let { row ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(row.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(row.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    Text(
                        row.detail.ifBlank { stringResource(R.string.data_dialog_no_preview) },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (DataBrowser.openFor(row) is DataBrowser.Open.Missing) {
                        Text(
                            noSourceNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            },
            confirmButton = {
                val question = if (row.kind == "Question") ui.questions.firstOrNull { it.id == row.id } else null
                when {
                    question != null && question.sourceUri.isNotBlank() -> Row {
                        TextButton(onClick = { openNote(question.sourceUri) }) {
                            Text(stringResource(R.string.data_open_note))
                        }
                        TextButton(onClick = { vm.writeBack(row.id); selected = null }) {
                            Text(stringResource(R.string.data_update_note))
                        }
                        TextButton(onClick = { saveNote(row); selected = null }) {
                            Text(stringResource(R.string.data_write_copy))
                        }
                    }
                    row.kind == "Question" || row.kind == "Flashcard" || row.kind == "Vocabulary" ->
                        TextButton(onClick = {
                            saveNote(row)
                            selected = null
                        }) { Text(stringResource(R.string.data_write_copy)) }
                    else -> TextButton(onClick = { selected = null }) { Text(stringResource(R.string.data_close)) }
                }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.data_cancel)) } }
        )
    }
}

/** The relative time in the user's language; the domain returns a bucket, not a sentence. */
@Composable
private fun relativeText(then: Long): String =
    when (val relative = DataBrowser.relative(then, System.currentTimeMillis())) {
        null -> ""
        DataBrowser.Relative.Now -> stringResource(R.string.data_relative_now)
        is DataBrowser.Relative.Minutes -> stringResource(R.string.data_relative_minutes, relative.value)
        is DataBrowser.Relative.Hours -> stringResource(R.string.data_relative_hours, relative.value)
        is DataBrowser.Relative.Days -> pluralStringResource(
            R.plurals.data_relative_days,
            relative.value.toInt(),
            relative.value.toInt()
        )
        is DataBrowser.Relative.Date -> relative.text
    }

private data class PendingFile(val name: String, val bytes: ByteArray, val text: String, val mime: String)
