package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
        Text(stringResource(R.string.filters_title), style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.filters_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(stringResource(R.string.filters_presets)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                FilterChip(
                    selected = filter.activePreset.isBlank(),
                    onClick = { onApplyPreset("") },
                    label = { Text(stringResource(R.string.filters_custom)) }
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
                    stringResource(R.string.filters_unsaved),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text(stringResource(R.string.filters_preset_name)) },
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
                ) { Text(stringResource(R.string.filters_save_preset)) }
                if (filter.activePreset.isNotBlank()) {
                    OutlinedButton(
                        onClick = onUpdatePreset,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.filters_update)) }
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.filters_delete)) }
                }
            }
        }

        filter.sets.forEachIndexed { index, set ->
            if (index > 0) {
                Text(
                    stringResource(R.string.filters_or),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            SectionCard(
                if (filter.sets.size > 1) stringResource(R.string.filters_set_number, index + 1)
                else stringResource(R.string.filters_choose_values)
            ) {
                if (filter.sets.size > 1) {
                    TextButton(onClick = { onRemoveSet(index) }) {
                        Text(stringResource(R.string.filters_remove_set))
                    }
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
        ) { Text(stringResource(R.string.filters_add_set)) }

        SectionCard(stringResource(R.string.filters_pick_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SessionMode.PICKER_MODES.forEach { mode ->
                    FilterChip(
                        selected = filter.mode == mode,
                        onClick = { onMode(mode) },
                        label = { Text(modeText(mode)) }
                    )
                }
            }
            Text(
                stringResource(
                    R.string.filters_summary,
                    summary.match,
                    summary.due,
                    summary.newCount,
                    summary.inMode
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (filter.mode == SessionMode.ADAPTIVE) {
                Text(
                    stringResource(R.string.filters_adaptive_note),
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
            ) { Text(stringResource(R.string.filters_start)) }
            Text(
                stringResource(R.string.filters_hidden_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.filters_back)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.filters_delete_title)) },
            text = { Text(stringResource(R.string.filters_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeletePreset()
                }) { Text(stringResource(R.string.filters_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.filters_cancel))
                }
            }
        )
    }
}

@Composable
private fun fieldText(key: String): String = when (key) {
    "folder" -> stringResource(R.string.filters_field_folder)
    "course" -> stringResource(R.string.filters_field_course)
    "test" -> stringResource(R.string.filters_field_test)
    "section" -> stringResource(R.string.filters_field_section)
    "domain" -> stringResource(R.string.filters_field_domain)
    "skill" -> stringResource(R.string.filters_field_skill)
    "unit" -> stringResource(R.string.filters_field_unit)
    "difficulty" -> stringResource(R.string.filters_field_difficulty)
    "last_error_type" -> stringResource(R.string.filters_field_last_error_type)
    else -> key
}

@Composable
private fun modeText(mode: SessionMode): String = when (mode) {
    SessionMode.SMART -> stringResource(R.string.filters_mode_smart)
    SessionMode.ADAPTIVE -> stringResource(R.string.filters_mode_adaptive)
    SessionMode.DUE -> stringResource(R.string.filters_mode_due)
    SessionMode.UNSEEN -> stringResource(R.string.filters_mode_unseen)
    SessionMode.MISSED -> stringResource(R.string.filters_mode_missed)
    SessionMode.CRAM -> stringResource(R.string.filters_mode_cram)
    SessionMode.FLAGGED -> stringResource(R.string.filters_mode_flagged)
    SessionMode.RANDOM -> stringResource(R.string.filters_mode_random)
    else -> mode.label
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
            if (chosen.isEmpty()) fieldText(field.key)
            else stringResource(R.string.filters_field_count, fieldText(field.key), chosen.size),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        if (chosen.isNotEmpty()) {
            TextButton(onClick = onClear) { Text(stringResource(R.string.filters_clear)) }
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)
    ) {
        values.forEach { value ->
            val count = counts.firstOrNull { it.value == value }?.count ?: 0
            val label = if (field.key == "folder") {
                if (value == "/") stringResource(R.string.filters_vault_root) else Filters.folderLabel(value, "")
            } else value
            FilterChip(
                selected = value in chosen,
                onClick = { onToggle(value) },
                label = { Text(stringResource(R.string.filters_value_count, label, count)) }
            )
        }
    }
    Spacer(Modifier.padding(bottom = McqSpacing.s4))
}
