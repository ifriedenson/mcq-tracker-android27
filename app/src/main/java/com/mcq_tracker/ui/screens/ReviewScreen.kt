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
    "due" to R.string.review_sort_due,
    "title" to R.string.review_sort_title,
    "time" to R.string.review_sort_time,
    "priority" to R.string.review_sort_priority
)

private val FILTER_LABELS = listOf(
    "all" to R.string.review_filter_all,
    "due" to R.string.review_filter_due,
    "upcoming" to R.string.review_filter_upcoming,
    "overdue" to R.string.review_filter_overdue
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
                    stringResource(R.string.review_body),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onCalendar) { Text(stringResource(R.string.review_open_calendar)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.review_back)) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.review_stat_due), board.counts.due.toString())
            StatTile(stringResource(R.string.review_stat_overdue), board.counts.overdue.toString())
            StatTile(stringResource(R.string.review_stat_upcoming), board.counts.upcoming.toString())
        }

        SectionCard(stringResource(R.string.review_workload_title)) {
            Text(
                stringResource(
                    R.string.review_workload_line,
                    reviewWorkload(board.minutes),
                    reviewWorkload(board.targetMinutes)
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_show_estimates), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Switch(checked = state.settings.showEstimates, onCheckedChange = onEstimates)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.settings.overrideHours.toString(),
                    onValueChange = { onOverride(it.toIntOrNull() ?: 0, state.settings.overrideMinutes, state.settings.overrideMode) },
                    label = { Text(stringResource(R.string.review_hours)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                OutlinedTextField(
                    value = state.settings.overrideMinutes.toString(),
                    onValueChange = { onOverride(state.settings.overrideHours, it.toIntOrNull() ?: 0, state.settings.overrideMode) },
                    label = { Text(stringResource(R.string.review_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                Column {
                    FilterChip(
                        selected = state.settings.overrideMode == "add",
                        onClick = { onOverride(state.settings.overrideHours, state.settings.overrideMinutes, "add") },
                        label = { Text(stringResource(R.string.review_add)) }
                    )
                    FilterChip(
                        selected = state.settings.overrideMode == "replace",
                        onClick = { onOverride(state.settings.overrideHours, state.settings.overrideMinutes, "replace") },
                        label = { Text(stringResource(R.string.review_replace)) }
                    )
                }
            }
        }

        SectionCard(stringResource(R.string.review_order_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                SORT_LABELS.forEach { (key, label) ->
                    FilterChip(
                        selected = state.settings.sort == key,
                        onClick = { onSort(key) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FILTER_LABELS.forEach { (key, label) ->
                    FilterChip(
                        selected = state.settings.filter == key,
                        onClick = { onFilter(key) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_upcoming_window), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                OutlinedTextField(
                    value = state.settings.upcomingDays.toString(),
                    onValueChange = { onUpcomingDays(it.toIntOrNull() ?: 14) },
                    label = { Text(stringResource(R.string.review_days)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
            }
        }

        if (state.loading) {
            Text(stringResource(R.string.review_loading), style = MaterialTheme.typography.bodyMedium)
        } else if (board.rows.isEmpty()) {
            SectionCard(stringResource(R.string.review_empty_title)) {
                Text(
                    stringResource(R.string.review_empty_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        board.groups.forEach { group ->
            SectionCard(
                stringResource(
                    R.string.review_group_title,
                    reviewGroupLabel(group),
                    reviewWorkload(group.minutes)
                )
            ) {
                group.rows.forEach { row ->
                    val dueText = reviewDueLabel(row)
                    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        row.set.ifBlank { null },
                                        dueText,
                                        if (state.settings.showEstimates) reviewWorkload(row.minutes) else null,
                                        if (row.isNew) stringResource(R.string.review_new) else null
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            TextButton(onClick = { expanded = if (expanded == row.path) "" else row.path }) {
                                Text(
                                    if (expanded == row.path) stringResource(R.string.review_hide)
                                    else stringResource(R.string.review_actions)
                                )
                            }
                        }
                        if (expanded == row.path) {
                            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                NoteReview.GRADES.forEach { grade ->
                                    OutlinedButton(onClick = { onGrade(row.path, grade) }) {
                                        Text(gradeLabel(grade))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                OutlinedButton(onClick = { onPostpone(row.path) }) {
                                    Text(stringResource(R.string.review_postpone))
                                }
                                TextButton(onClick = { onRemove(row.path) }) {
                                    Text(stringResource(R.string.review_remove))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (board.rows.isNotEmpty()) {
            Text(
                stringResource(R.string.review_footer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

/** Workload text in the phone language; the English label stays in the domain. */
@Composable
internal fun reviewWorkload(minutes: Double): String {
    val parts = NoteReview.workloadData(minutes)
    return when (parts[0]) {
        "none" -> stringResource(R.string.review_workload_none)
        "min" -> stringResource(R.string.review_workload_min, parts[1].toIntOrNull() ?: 0)
        "hour" -> stringResource(R.string.review_workload_hour, parts[1].toIntOrNull() ?: 0)
        else -> stringResource(
            R.string.review_workload_hour_min,
            parts[1].toIntOrNull() ?: 0,
            parts[2].toIntOrNull() ?: 0
        )
    }
}

/** Group heading: a word for overdue and today, the date otherwise. */
@Composable
internal fun reviewGroupLabel(group: NoteReview.Group): String = when (group.kind) {
    "overdue" -> stringResource(R.string.review_group_overdue)
    "due" -> stringResource(R.string.review_group_today)
    else -> group.label
}

@Composable
private fun reviewDueLabel(row: NoteReview.Row): String = when (row.status) {
    "overdue" -> stringResource(R.string.review_due_overdue, Math.abs(row.days))
    "due" -> stringResource(R.string.review_due_today)
    else -> stringResource(R.string.review_due_on, row.due)
}

@Composable
private fun gradeLabel(grade: String): String = when (grade) {
    "again" -> stringResource(R.string.review_grade_again)
    "hard" -> stringResource(R.string.review_grade_hard)
    "easy" -> stringResource(R.string.review_grade_easy)
    else -> stringResource(R.string.review_grade_good)
}
