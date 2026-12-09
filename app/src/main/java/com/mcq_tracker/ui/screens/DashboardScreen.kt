package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
import com.mcq_tracker.domain.Analytics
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
            SectionCard(stringResource(R.string.dashboard_at_glance)) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile(
                        stringResource(R.string.dashboard_accuracy),
                        overall.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—"
                    )
                    StatTile(stringResource(R.string.dashboard_attempts), overall.attempts.toString())
                    StatTile(stringResource(R.string.dashboard_due), overall.due.toString())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.dashboard_readiness), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Text("${overall.readiness}%", style = MaterialTheme.typography.titleMedium)
                }
                LinearProgressIndicator(
                    progress = { overall.readiness / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.dashboard_attempted, overall.attempted, overall.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(
                    onClick = onInsights,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_insights)) }
                OutlinedButton(
                    onClick = onAssignments,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_assignments)) }
                OutlinedButton(
                    onClick = onFlashcards,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_flashcards)) }
                OutlinedButton(
                    onClick = onAgent,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_agent)) }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_weak)) {
                if (state.skills.isEmpty()) {
                    Text(
                        stringResource(R.string.dashboard_weak_empty),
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
                    ) { Text(stringResource(R.string.dashboard_practice_weakest)) }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_calibration)) {
                val calibration = state.calibration
                if (calibration.total == 0 && calibration.unrated.attempts == 0) {
                    Text(
                        stringResource(R.string.dashboard_calibration_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    if (calibration.total > 0) {
                        calibration.buckets.forEach { bucket ->
                            Text(
                                pluralStringResource(
                                    R.plurals.dashboard_bucket,
                                    bucket.attempts,
                                    bucketText(bucket),
                                    bucket.attempts
                                ),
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
                            stringResource(R.string.dashboard_bars_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    val unrated = calibration.unrated
                    if (unrated.attempts > 0) {
                                                Text(
                            pluralStringResource(
                                R.plurals.dashboard_unrated,
                                unrated.attempts,
                                unrated.attempts,
                                unrated.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_retention)) {
                val retention = state.retention
                if (retention.attempts == 0) {
                    Text(
                        stringResource(R.string.dashboard_retention_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    retention.weeks.forEach { week ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.dashboard_week_of, week.start.take(10)),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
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
                        pluralStringResource(
                            R.plurals.dashboard_retention_line,
                            retention.attempts,
                            retention.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—",
                            retention.attempts
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_data_title)) {
                Text(
                    stringResource(R.string.dashboard_data_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(
                    onClick = onData,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_open_data)) }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_export_title)) {
                Text(
                    stringResource(R.string.dashboard_export_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.dashboard_export_button)) }
            }
        }
        item {
            SectionCard(stringResource(R.string.dashboard_activity)) {
                Heatmap(state.heatmap)
                Text(
                    stringResource(R.string.dashboard_activity_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

/** Shows the calibration bucket by key; the stored label stays for exports. */
@Composable
private fun bucketText(bucket: Analytics.CalibrationBucket): String = when (bucket.id) {
    "guessing" -> stringResource(R.string.insights_bucket_guessing)
    "unsure" -> stringResource(R.string.insights_bucket_unsure)
    "confident" -> stringResource(R.string.insights_bucket_confident)
    "unrated" -> stringResource(R.string.insights_bucket_unrated)
    else -> bucket.label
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
