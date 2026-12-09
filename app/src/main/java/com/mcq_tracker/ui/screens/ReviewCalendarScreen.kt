package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.NoteReview
import com.mcq_tracker.domain.ReviewCalendar
import com.mcq_tracker.ui.ReviewCalendarUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import java.time.YearMonth

/** `src/review-calendar-view.js`: month grid, selected-day panel and month navigation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewCalendarScreen(
    state: ReviewCalendarUi,
    onWeekStart: (String) -> Unit,
    onNoteMinutes: (Double) -> Unit,
    onBack: () -> Unit
) {
    val forecast = state.forecast
    val today = forecast.today
    var cursor by remember(today) { mutableStateOf(YearMonth.from(LocalDate.parse(today))) }
    var selected by remember(today) { mutableStateOf(today) }
    var minutesText by remember(state.settings.noteMinutes) {
        mutableStateOf(if (state.settings.noteMinutes % 1.0 == 0.0) state.settings.noteMinutes.toInt().toString() else state.settings.noteMinutes.toString())
    }
    val selectedDay = forecast.days.firstOrNull { it.date == selected }

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.review_calendar_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    "Due whole notes from their own next_review properties. Separate from classes and exams.",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text("Back") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Notes due", forecast.totals.notes.toString())
            StatTile("Cards due", forecast.totals.cards.toString())
            StatTile("Next 7 days", forecast.next7.total.toString())
            StatTile("Estimated work", NoteReview.workloadLabel(forecast.next7.minutes))
        }

        SectionCard("Calendar") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = { cursor = cursor.minusMonths(1) }) { Text("Previous month") }
                OutlinedButton(onClick = {
                    cursor = YearMonth.from(LocalDate.parse(today))
                    selected = today
                }) { Text("Today") }
                OutlinedButton(onClick = { cursor = cursor.plusMonths(1) }) { Text("Next month") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Week starts on", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = state.settings.weekStartsOn == "monday",
                    onClick = { onWeekStart("monday") },
                    label = { Text("Monday") }
                )
                FilterChip(
                    selected = state.settings.weekStartsOn == "sunday",
                    onClick = { onWeekStart("sunday") },
                    label = { Text("Sunday") }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Minutes per note", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = {
                        minutesText = it
                        it.toDoubleOrNull()?.let(onNoteMinutes)
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(96.dp)
                )
            }

            Text(
                ReviewCalendar.monthLabel(cursor.year, cursor.monthValue),
                style = MaterialTheme.typography.titleMedium
            )
            Row(Modifier.fillMaxWidth()) {
                ReviewCalendar.weekLabels(state.settings.weekStartsOn).forEach { label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f).padding(vertical = McqSpacing.s4),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            val cells = ReviewCalendar.cells(
                forecast,
                cursor.year,
                cursor.monthValue,
                state.settings.weekStartsOn,
                today
            )
            cells.chunked(7).forEach { week ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)
                ) {
                    week.forEach { cell ->
                        val shape = RoundedCornerShape(6.dp)
                        val density = (cell.total / 4f).coerceIn(0f, 1f)
                        val background = when {
                            cell.key == selected -> MaterialTheme.colorScheme.primaryContainer
                            cell.total > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f + 0.18f * density)
                            else -> Color.Transparent
                        }
                        Box(
                            Modifier.weight(1f)
                                .height(56.dp)
                                .clip(shape)
                                .background(background)
                                .then(
                                    if (cell.isToday) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape)
                                    else Modifier
                                )
                                .clickable { selected = cell.key }
                                .padding(McqSpacing.s4)
                        ) {
                            Column {
                                Text(
                                    cell.day.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (cell.inMonth) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.outline
                                )
                                if (cell.total > 0) {
                                    Text(
                                        "${cell.total} · ${NoteReview.workloadLabel(cell.minutes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SectionCard(ReviewCalendar.dayLabel(selected)) {
            Text(
                if (selectedDay != null && selectedDay.total > 0) {
                    "${selectedDay.total} item${if (selectedDay.total == 1) "" else "s"} · ${NoteReview.workloadLabel(selectedDay.minutes)}"
                } else {
                    "No work due"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (selectedDay == null || selectedDay.total == 0) {
                Text(
                    "No notes or cards due on this day.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                (selectedDay.notes + selectedDay.cards).forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s2)) {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOf(
                                if (entry.kind == "note") "Note · ${entry.set}" else "Card · ${entry.deck.ifBlank { "Deck" }}",
                                if (entry.isNew) "new" else "due ${entry.due}",
                                NoteReview.workloadLabel(entry.minutes)
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }

        Text(
            "Counts and minutes are estimates from the note's own schedule and never reschedule anything. Opening a note is not available: the app has no note viewer.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}
