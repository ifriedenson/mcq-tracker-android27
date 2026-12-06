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
    onInsights: () -> Unit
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
