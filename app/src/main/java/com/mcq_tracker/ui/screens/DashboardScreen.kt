package com.mcq_tracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.HeatWeek
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt

/**
 * Obsidian parity: At a glance, weak-spots table with "practice weakest", and
 * the twelve-week activity heatmap.
 */
@Composable
fun DashboardScreen(
    state: TrackerState,
    onPracticeWeak: (String) -> Unit,
    onExport: () -> Unit,
    onData: () -> Unit,
    onInsights: () -> Unit,
    onAssignments: () -> Unit,
    onFlashcards: () -> Unit,
    onAgent: () -> Unit
) {
    val overall = state.overall
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(McqSpacing.s16),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        item {
            SectionCard("At a glance") {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile("Accuracy", overall.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—")
                    StatTile("Attempts", overall.attempts.toString())
                    StatTile("Due", overall.due.toString())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Readiness", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Text("${overall.readiness}%", style = MaterialTheme.typography.titleMedium)
                }
                LinearProgressIndicator(
                    progress = { overall.readiness / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "${overall.attempted} of ${overall.total} questions attempted",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(
                    onClick = onInsights,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Insights: progress and errors") }
                OutlinedButton(
                    onClick = onAssignments,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Assignments & grades") }
                OutlinedButton(
                    onClick = onFlashcards,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Flashcards & decks") }
                OutlinedButton(
                    onClick = onAgent,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Study agent") }
            }
        }
        item {
            SectionCard("Weak spots") {
                if (state.skills.isEmpty()) {
                    Text(
                        "Attempt a few questions and your weakest skills appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    state.skills.take(6).forEach { row ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                row.skill,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${(row.accuracy * 100).roundToInt()}% · ${row.attempts}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
                state.weakest?.let { weakest ->
                    Button(
                        onClick = { onPracticeWeak(weakest.skill) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Practice weakest skill") }
                }
            }
        }
        item {
            SectionCard("Confidence calibration") {
                val calibration = state.calibration
                if (calibration.total == 0 && calibration.unrated.attempts == 0) {
                    Text(
                        "No confidence ratings yet. Rate how sure you are when you answer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    if (calibration.total > 0) {
                        calibration.buckets.forEach { bucket ->
                            Text(
                                "${bucket.label} · ${bucket.attempts} attempt${if (bucket.attempts == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { (bucket.accuracy ?: 0.0).toFloat() },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    bucket.accuracy?.let { " ${(it * 100).roundToInt()}%" } ?: " —",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Text(
                            "Bars show how often you were right when you chose each confidence level.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    val unrated = calibration.unrated
                    if (unrated.attempts > 0) {
                        Text(
                            "${unrated.attempts} attempt${if (unrated.attempts == 1) "" else "s"} had no confidence rating (${unrated.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—"} correct); unrated attempts are not a confidence level.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
        item {
            SectionCard("Retention trend") {
                val retention = state.retention
                if (retention.attempts == 0) {
                    Text(
                        "No repeat attempts yet. Retention shows up after you revisit a question.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    retention.weeks.forEach { week ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Week of ${week.start.take(10)}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text(
                                if (week.attempts > 0) "${week.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—"} · ${week.attempts}" else "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (week.accuracy ?: 0.0).toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        "${retention.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—"} over ${retention.attempts} review attempt${if (retention.attempts == 1) "" else "s"}. The first try on each question is excluded.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
        item {
            SectionCard("Data and backups") {
                Text(
                    "Browse local questions, cards and imported notes, export or restore a study bundle, " +
                        "and write a note copy back through the file picker.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(
                    onClick = onData,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Open data and backups") }
            }
        }
        item {
            SectionCard("Export") {
                Text(
                    "Results and attempt history as CSV, or answer-free practice and review sheets as Markdown.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Export results") }
            }
        }
        item {
            SectionCard("Activity") {
                Heatmap(state.heatmap)
                Text(
                    "Attempts over the last 12 weeks. Darker means more practice.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun Heatmap(weeks: List<HeatWeek>) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        weeks.forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                week.days.forEach { day ->
                    val color = when {
                        day.future -> Color.Transparent
                        day.level == 0 -> base
                        else -> accent.copy(alpha = 0.16f + 0.18f * day.level)
                    }
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color)
                    )
                }
            }
        }
    }
}
