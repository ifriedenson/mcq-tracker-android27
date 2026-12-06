package com.mcq_tracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.mcq_tracker.domain.FilterField
import com.mcq_tracker.domain.FilterSet
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.FilterUi
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Obsidian parity: the practice picker (`practice-view.js:777-930`). Presets,
 * tap-to-allow values (OR within a field, AND across fields), several OR'd
 * sets, per-value counts and the pool line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterScreen(
    state: TrackerState,
    filter: FilterUi,
    onToggle: (Int, String, String) -> Unit,
    onClearField: (Int, String) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Int) -> Unit,
    onMode: (SessionMode) -> Unit,
    onApplyPreset: (String) -> Unit,
    onSavePreset: (String) -> Unit,
    onUpdatePreset: () -> Unit,
    onDeletePreset: () -> Unit,
    onStart: (SessionMode, List<FilterSet>) -> Unit,
    onBack: () -> Unit
) {
    var presetName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val summary = remember(state.questions, filter.sets, filter.mode, state.today) {
        Filters.summary(state.questions, filter.sets, filter.mode, state.today)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Filters", style = MaterialTheme.typography.displayLarge)
        Text(
            "Tap several values to allow any of them. Different fields must all match. A question folder is where the note is saved, so picking a folder includes its subfolders.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard("Presets") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                FilterChip(
                    selected = filter.activePreset.isBlank(),
                    onClick = { onApplyPreset("") },
                    label = { Text("Custom") }
                )
                filter.presets.forEach { preset ->
                    FilterChip(
                        selected = filter.activePreset == preset.id,
                        onClick = { onApplyPreset(preset.id) },
                        label = { Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            if (filter.activePreset.isNotBlank() && filter.modified) {
                Text(
                    "This preset has unsaved changes.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text("Preset name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Button(
                    onClick = {
                        onSavePreset(presetName)
                        presetName = ""
                    },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text("Save as preset") }
                if (filter.activePreset.isNotBlank()) {
                    OutlinedButton(
                        onClick = onUpdatePreset,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text("Update") }
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text("Delete") }
                }
            }
        }

        filter.sets.forEachIndexed { index, set ->
            if (index > 0) {
                Text("OR", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            SectionCard(if (filter.sets.size > 1) "Set ${index + 1}" else "Choose values") {
                if (filter.sets.size > 1) {
                    TextButton(onClick = { onRemoveSet(index) }) { Text("Remove set") }
                }
                Filters.FIELDS.forEach { field ->
                    FieldChips(
                        field = field,
                        set = set,
                        counts = Filters.optionCounts(state.questions, set, field.key),
                        onToggle = { value -> onToggle(index, field.key, value) },
                        onClear = { onClearField(index, field.key) }
                    )
                }
            }
        }
        OutlinedButton(
            onClick = onAddSet,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("+ Add another set (OR)") }

        SectionCard("Pick questions") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SessionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = filter.mode == mode,
                        onClick = { onMode(mode) },
                        label = { Text(modeLabel(mode)) }
                    )
                }
            }
            Text(
                "${summary.match} match · ${summary.due} due · ${summary.newCount} new · ${summary.inMode} in this mode",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (filter.mode == SessionMode.WEAK) {
                Text(
                    "Weakest skill uses the weakest skill among the filtered questions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            filter.notice?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = { onStart(filter.mode, filter.sets) },
                enabled = summary.inMode > 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start filtered practice (20)") }
            Text(
                "Hidden, known and suspended questions stay out of the session, as everywhere else in the app.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Back") }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this preset?") },
            text = { Text("The filters themselves stay in the picker; only the saved preset is removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeletePreset()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldChips(
    field: FilterField,
    set: FilterSet,
    counts: List<Filters.OptionCount>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit
) {
    val chosen = set.of(field.key)
    val known = counts.map { it.value }
    val values = known + chosen.filter { it !in known }
    if (values.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (chosen.isEmpty()) field.label else "${field.label} (${chosen.size})",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        if (chosen.isNotEmpty()) {
            TextButton(onClick = onClear) { Text("Clear") }
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)
    ) {
        values.forEach { value ->
            val count = counts.firstOrNull { it.value == value }?.count ?: 0
            val label = if (field.key == "folder") Filters.folderLabel(value, "") else value
            FilterChip(
                selected = value in chosen,
                onClick = { onToggle(value) },
                label = { Text("$label  $count") }
            )
        }
    }
    Spacer(Modifier.padding(bottom = McqSpacing.s4))
}

private fun modeLabel(mode: SessionMode): String = when (mode) {
    SessionMode.DUE -> "Due review"
    SessionMode.MIXED -> "Smart mix"
    SessionMode.NEW -> "New questions"
    SessionMode.WEAK -> "Weakest skill"
    SessionMode.FLAGGED -> "Flagged"
    SessionMode.CRAM -> "Cram"
}
