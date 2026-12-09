package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.NoteReview
import com.mcq_tracker.ui.ReviewUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing

private val SORT_LABELS = listOf(
    "due" to "Due date",
    "title" to "Title",
    "time" to "Longest first",
    "priority" to "Priority"
)

private val FILTER_LABELS = listOf(
    "all" to "All",
    "due" to "Due today",
    "upcoming" to "Upcoming",
    "overdue" to "Overdue"
)

/** `src/review-sidebar.js`: the whole-note due list, estimates and row actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(
    state: ReviewUi,
    onSort: (String) -> Unit,
    onFilter: (String) -> Unit,
    onUpcomingDays: (Int) -> Unit,
    onEstimates: (Boolean) -> Unit,
    onOverride: (Int, Int, String) -> Unit,
    onGrade: (String, String) -> Unit,
    onPostpone: (String) -> Unit,
    onRemove: (String) -> Unit,
    onCalendar: () -> Unit,
    onBack: () -> Unit
) {
    val board = state.board
    var expanded by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.review_schedule_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    "Whole notes due from your review sets. Times are estimates and never change a schedule.",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onCalendar) { Text("Calendar") }
            TextButton(onClick = onBack) { Text("Back") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Due", board.counts.due.toString())
            StatTile("Overdue", board.counts.overdue.toString())
            StatTile("Upcoming", board.counts.upcoming.toString())
        }

        SectionCard("Workload") {
            Text(
                "${NoteReview.workloadLabel(board.minutes)} today · target ${NoteReview.workloadLabel(board.targetMinutes)}",
                style = MaterialTheme.typography.titleMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Show estimates", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Switch(checked = state.settings.showEstimates, onCheckedChange = onEstimates)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.settings.overrideHours.toString(),
                    onValueChange = { onOverride(it.toIntOrNull() ?: 0, state.settings.overrideMinutes, state.settings.overrideMode) },
                    label = { Text("Hours") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                OutlinedTextField(
                    value = state.settings.overrideMinutes.toString(),
                    onValueChange = { onOverride(state.settings.overrideHours, it.toIntOrNull() ?: 0, state.settings.overrideMode) },
                    label = { Text("Minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                Column {
                    FilterChip(
                        selected = state.settings.overrideMode == "add",
                        onClick = { onOverride(state.settings.overrideHours, state.settings.overrideMinutes, "add") },
                        label = { Text("Add") }
                    )
                    FilterChip(
                        selected = state.settings.overrideMode == "replace",
                        onClick = { onOverride(state.settings.overrideHours, state.settings.overrideMinutes, "replace") },
                        label = { Text("Replace") }
                    )
                }
            }
        }

        SectionCard("Order and window") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SORT_LABELS.forEach { (key, label) ->
                    FilterChip(
                        selected = state.settings.sort == key,
                        onClick = { onSort(key) },
                        label = { Text(label) }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FILTER_LABELS.forEach { (key, label) ->
                    FilterChip(
                        selected = state.settings.filter == key,
                        onClick = { onFilter(key) },
                        label = { Text(label) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Upcoming window", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                OutlinedTextField(
                    value = state.settings.upcomingDays.toString(),
                    onValueChange = { onUpcomingDays(it.toIntOrNull() ?: 14) },
                    label = { Text("Days") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
            }
        }

        if (state.loading) {
            Text("Loading notes…", style = MaterialTheme.typography.bodyMedium)
        } else if (board.rows.isEmpty()) {
            SectionCard("No notes in review") {
                Text(
                    "Import Markdown notes that set note_review: true in their frontmatter. Question and card notes are reviewed by their own queues.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        board.groups.forEach { group ->
            SectionCard("${group.label} · ${NoteReview.workloadLabel(group.minutes)}") {
                group.rows.forEach { row ->
                    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        row.set.ifBlank { null },
                                        dueLabel(row),
                                        if (state.settings.showEstimates) NoteReview.workloadLabel(row.minutes) else null,
                                        if (row.isNew) "new" else null
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            TextButton(onClick = { expanded = if (expanded == row.path) "" else row.path }) {
                                Text(if (expanded == row.path) "Hide" else "Actions")
                            }
                        }
                        if (expanded == row.path) {
                            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                NoteReview.GRADES.forEach { grade ->
                                    OutlinedButton(onClick = { onGrade(row.path, grade) }) {
                                        Text(grade.replaceFirstChar { it.uppercase() })
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                OutlinedButton(onClick = { onPostpone(row.path) }) { Text("Postpone 1 day") }
                                TextButton(onClick = { onRemove(row.path) }) { Text("Remove from review") }
                            }
                        }
                    }
                }
            }
        }

        if (board.rows.isNotEmpty()) {
            Text(
                "Grade records the whole-note review and reschedules with your interval ladder. Postpone moves it one day; removing keeps its schedule and history but hides it.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

private fun dueLabel(row: NoteReview.Row): String = when (row.status) {
    "overdue" -> "${Math.abs(row.days)}d overdue"
    "due" -> "due today"
    else -> "due ${row.due}"
}
