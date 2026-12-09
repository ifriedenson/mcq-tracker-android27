package com.mcq_tracker.ui.screens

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R
import com.mcq_tracker.ui.SyncViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * The manual half of rows #43 and #59: the two addresses, one test button and one
 * sync button per service. Nothing here runs on its own, and the screen says what
 * each run touched instead of claiming a background sync.
 */
@Composable
fun SyncScreen(vm: SyncViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                Text(stringResource(R.string.sync_back))
            }
            Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.headlineSmall)
        }

        SectionCard(stringResource(R.string.sync_anki_title)) {
            Text(
                stringResource(R.string.sync_anki_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedTextField(
                value = ui.ankiUrl,
                onValueChange = vm::setAnkiUrl,
                label = { Text(stringResource(R.string.sync_anki_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(
                    onClick = vm::testAnki,
                    enabled = !ui.busy,
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.sync_anki_test)) }
                Button(
                    onClick = vm::syncAnki,
                    enabled = !ui.busy,
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.sync_anki_now)) }
            }
            Text(ankiStatus(ui), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }

        SectionCard(stringResource(R.string.sync_couch_title)) {
            Text(
                stringResource(R.string.sync_couch_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedTextField(
                value = ui.couchUrl,
                onValueChange = vm::setCouchUrl,
                label = { Text(stringResource(R.string.sync_couch_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = ui.couchDb,
                onValueChange = vm::setCouchDb,
                label = { Text(stringResource(R.string.sync_couch_db)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = vm::syncCouch,
                enabled = !ui.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.sync_couch_now)) }
            Text(couchStatus(ui), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }

        Button(
            onClick = vm::saveAddresses,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.sync_save)) }
        if (ui.savedOnce) {
            Text(
                stringResource(R.string.sync_saved),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            stringResource(R.string.sync_privacy),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

/** The AnkiConnect line: what the last run found, or why it could not run. */
@Composable
private fun ankiStatus(ui: SyncViewModel.Ui): String = when (ui.ankiCode) {
    "ok" -> if (ui.ankiTouched > 0) {
        stringResource(R.string.sync_anki_result, ui.ankiTouched, ui.ankiConflicts)
    } else {
        stringResource(R.string.sync_anki_ok, ui.ankiDecks)
    }
    "no_decks" -> stringResource(R.string.sync_anki_no_decks)
    "no_url" -> stringResource(R.string.sync_anki_no_url)
    "unreachable" -> stringResource(R.string.sync_anki_unreachable)
    "refused" -> stringResource(R.string.sync_anki_refused, ui.ankiError)
    "error" -> stringResource(R.string.sync_anki_error)
    else -> stringResource(R.string.sync_not_run)
}

/** The CouchDB line: the counts, or the code the server gave. */
@Composable
private fun couchStatus(ui: SyncViewModel.Ui): String = when (ui.couchCode) {
    "ok" -> stringResource(R.string.sync_couch_ok, ui.pushed, ui.pulled, ui.couchConflicts)
    "conflict" -> stringResource(R.string.sync_couch_conflict)
    "no_url" -> stringResource(R.string.sync_couch_no_url)
    "unreachable" -> stringResource(R.string.sync_couch_unreachable)
    "error" -> stringResource(R.string.sync_couch_error)
    else -> stringResource(R.string.sync_not_run)
}
