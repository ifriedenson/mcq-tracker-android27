package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.content.Intent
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.History
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.ResultsExport
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Port of the plugin's export commands (`plugin.js:11175-11265`): results CSV,
 * attempt-history CSV, an answer-free practice sheet and a due-only review
 * sheet. The user picks the destination through the system file picker, so the
 * file is real and can be opened or shared from the app.
 */
@Composable
fun ExportScreen(questions: List<QuestionEntity>, onBack: () -> Unit) {
    val context = LocalContext.current
    val today = remember { ResultsExport.today() }
    val due = remember(questions, today) {
        questions.filter { QuestionQueue.isDue(it, today) }
    }
    val attempts = remember(questions) { questions.sumOf { History.parse(it.historyJson).size } }

    var pending by remember { mutableStateOf<PendingExport?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var lastSaved by remember { mutableStateOf<Pair<Uri, String>?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val job = pending
        pending = null
        if (uri == null || job == null) return@rememberLauncherForActivityResult
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(job.text.toByteArray(Charsets.UTF_8))
            } ?: error("No output stream")
        }
        if (written.isSuccess) {
            message = context.getString(R.string.export_saved, job.name)
            lastSaved = uri to job.mime
        } else {
            message = context.getString(R.string.export_write_failed)
        }
    }

    fun save(name: String, text: String, mime: String) {
        pending = PendingExport(name, text, mime)
        launcher.launch(name)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.export_title), style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.export_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        if (questions.isEmpty()) {
            Text(
                stringResource(R.string.export_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }

        SectionCard(stringResource(R.string.export_spreadsheets)) {
            Text(
                stringResource(R.string.export_spreadsheets_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = {
                    val csv = ResultsExport.resultsCsv(questions, today)
                    save(ResultsExport.resultFileNames(today).first, csv.text, "text/csv")
                },
                enabled = questions.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.export_results_csv, questions.size)) }
            OutlinedButton(
                onClick = {
                    val csv = ResultsExport.attemptsCsv(questions)
                    save(ResultsExport.resultFileNames(today).second, csv.text, "text/csv")
                },
                enabled = attempts > 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.export_attempts_csv, attempts)) }
        }

        SectionCard(stringResource(R.string.export_sheets)) {
            Text(
                stringResource(R.string.export_sheets_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = {
                    val sheet = ResultsExport.practiceSheet(questions, today)
                    save(ResultsExport.practiceSheetFileName(today), sheet.text, "text/markdown")
                },
                enabled = questions.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.export_practice_sheet, questions.size)) }
            OutlinedButton(
                onClick = {
                    val sheet = ResultsExport.practiceSheet(due, today, review = true)
                    save(ResultsExport.reviewSheetFileName(today), sheet.text, "text/markdown")
                },
                enabled = due.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.export_review_sheet, due.size)) }
        }

        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        lastSaved?.let { (uri, mime) ->
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(send, context.getString(R.string.export_share_chooser))
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.export_share_file)) }
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.export_back)) }
    }
}

private data class PendingExport(val name: String, val text: String, val mime: String)
