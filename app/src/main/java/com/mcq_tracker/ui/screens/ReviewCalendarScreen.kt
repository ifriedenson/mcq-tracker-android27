package com.mcq_tracker.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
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
import java.util.Locale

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
                    stringResource(R.string.review_calendar_body),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.review_calendar_back)) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.review_calendar_notes_due), forecast.totals.notes.toString())
            StatTile(stringResource(R.string.review_calendar_cards_due), forecast.totals.cards.toString())
            StatTile(stringResource(R.string.review_calendar_next7), forecast.next7.total.toString())
            StatTile(
                stringResource(R.string.review_calendar_estimated_work),
                reviewWorkload(forecast.next7.minutes)
            )
        }

        SectionCard(stringResource(R.string.review_calendar_card_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(onClick = { cursor = cursor.minusMonths(1) }) {
                    Text(stringResource(R.string.review_calendar_prev_month))
                }
                OutlinedButton(onClick = {
                    cursor = YearMonth.from(LocalDate.parse(today))
                    selected = today
                }) { Text(stringResource(R.string.review_calendar_today)) }
                OutlinedButton(onClick = { cursor = cursor.plusMonths(1) }) {
                    Text(stringResource(R.string.review_calendar_next_month))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.review_calendar_week_start), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = state.settings.weekStartsOn == "monday",
                    onClick = { onWeekStart("monday") },
                    label = { Text(stringResource(R.string.review_calendar_monday)) }
                )
                FilterChip(
                    selected = state.settings.weekStartsOn == "sunday",
                    onClick = { onWeekStart("sunday") },
                    label = { Text(stringResource(R.string.review_calendar_sunday)) }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.review_calendar_minutes_per_note),
                    style = MaterialTheme.typography.bodyMedium
                )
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
                ReviewCalendar.monthLabel(cursor.year, cursor.monthValue, Locale.getDefault()),
                style = MaterialTheme.typography.titleMedium
            )
            Row(Modifier.fillMaxWidth()) {
                ReviewCalendar.weekLabels(state.settings.weekStartsOn, Locale.getDefault()).forEach { label ->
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
                        val cellLabel = stringResource(R.string.a11y_day_reviews, cell.key, cell.total)
                        Box(
                            Modifier.weight(1f)
                                .height(56.dp)
                                .clip(shape)
                                .background(background)
                                .then(
                                    if (cell.isToday) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape)
                                    else Modifier
                                )
                                .semantics {
                                    contentDescription = cellLabel
                                    role = Role.Button
                                }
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
                                        stringResource(
                                            R.string.review_calendar_cell,
                                            cell.total,
                                            reviewWorkload(cell.minutes)
                                        ),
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

        SectionCard(ReviewCalendar.dayLabel(selected, Locale.getDefault())) {
            Text(
                if (selectedDay != null && selectedDay.total > 0) {
                    pluralStringResource(
                        R.plurals.review_calendar_items,
                        selectedDay.total,
                        selectedDay.total,
                        reviewWorkload(selectedDay.minutes)
                    )
                } else {
                    stringResource(R.string.review_calendar_no_work)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (selectedDay == null || selectedDay.total == 0) {
                Text(
                    stringResource(R.string.review_calendar_empty),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                (selectedDay.notes + selectedDay.cards).forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s2)) {
                        Text(entry.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOf(
                                if (entry.kind == "note") {
                                    stringResource(R.string.review_calendar_note, entry.set)
                                } else {
                                    stringResource(
                                        R.string.review_calendar_card,
                                        entry.deck.ifBlank { stringResource(R.string.review_calendar_deck) }
                                    )
                                },
                                if (entry.isNew) stringResource(R.string.review_calendar_new)
                                else stringResource(R.string.review_calendar_due, entry.due),
                                reviewWorkload(entry.minutes)
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }

        Text(
            stringResource(R.string.review_calendar_footer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}
