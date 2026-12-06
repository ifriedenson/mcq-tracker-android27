package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt

/**
 * Obsidian parity: Today = the live due/new counts, readiness, the 5-minute
 * quick session (due pool when anything is due, else the whole pool), mixed
 * review, the weakest skill, settings and the import entry point.
 */
@Composable
fun TodayScreen(
    state: TrackerState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
    onHidden: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit,
    onReview: () -> Unit,
    onPomodoro: () -> Unit,
    onWhatsNew: () -> Unit,
    onStartDaily: () -> Unit
) {
    val overall = state.overall
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today", style = MaterialTheme.typography.displayLarge)
                Text(state.today, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }

        if (state.hiddenCount > 0) {
            TextButton(onClick = onHidden) { Text("Hidden items (${state.hiddenCount})") }
        }

        if (state.loading) {
            LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        if (state.dailyStatus.enabled) {
            SectionCard("Daily quiz") {
                val daily = state.dailyStatus
                Text(
                    if (daily.done) "Today is complete" else "${daily.count} question${if (daily.count == 1) "" else "s"} today",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Streak ${daily.streak} day${if (daily.streak == 1) "" else "s"} · best ${daily.best}" +
                        (if (daily.freezeEnabled) " · ${daily.freezes} freeze${if (daily.freezes == 1) "" else "s"}" else "") +
                        (if (daily.done) " · finish once counts once" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = onStartDaily,
                    enabled = daily.count > 0,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(if (daily.done) "Practice again" else "Start daily quiz") }
            }
        }

        if (overall.total == 0) {
            SectionCard("No questions yet") {
                Text(
                    "Import your question notes. Each question is one Markdown note, the same format MCQ Tracker reads in Obsidian.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Or load the two sample questions to try a session first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = onImport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Import notes") }
                OutlinedButton(
                    onClick = onImport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Samples and paste") }
            }
            return@Column
        }

        SectionCard("At a glance") {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                StatTile("Due", overall.due.toString())
                StatTile("New", overall.newCount.toString())
                StatTile("Questions", overall.total.toString())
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
                overall.accuracy?.let { "Accuracy ${(it * 100).roundToInt()}% over ${overall.attempts} attempts" }
                    ?: "No attempts yet — start a session to begin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            if (overall.heldByCap > 0) {
                Text(
                    "${overall.heldByCap} due held back by the daily cap; still due, waiting for another day.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        if (state.allHidden) {
            SectionCard("All questions are hidden") {
                Text(
                    "Hidden items are not in the practice queue. Restore them whenever you want them back.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onHidden,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Manage hidden items") }
            }
        } else {
            Button(
                onClick = { onQuickStart(5, null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start 5 minutes") }
            OutlinedButton(
                onClick = { onStart(SessionMode.MIXED, 10, null, null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start mixed review") }
            if (overall.due > 0) {
                OutlinedButton(
                    onClick = { onStart(SessionMode.DUE, 50, null, null) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Review due only (${overall.due})") }
            }
            OutlinedButton(
                onClick = onTimedTest,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Timed test") }
            TextButton(onClick = onFilters, modifier = Modifier.fillMaxWidth()) {
                Text("Filters and presets")
            }
            TextButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) {
                Text("Review schedule")
            }
            TextButton(onClick = onPomodoro, modifier = Modifier.fillMaxWidth()) {
                Text("Pomodoro timer")
            }
            TextButton(onClick = onWhatsNew, modifier = Modifier.fillMaxWidth()) {
                Text("What's new")
            }
        }

        state.weakest?.let { weakest ->
            SectionCard("Weak spot") {
                Text(
                    "${weakest.skill} · ${(weakest.accuracy * 100).roundToInt()}% over ${weakest.attempts} attempts",
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedButton(
                    onClick = { onStart(SessionMode.WEAK, 10, null, weakest.skill) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Practice weakest skill") }
            }
        }

        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Text("Import more notes")
        }
        Spacer(Modifier.padding(bottom = McqSpacing.s8))
    }
}
