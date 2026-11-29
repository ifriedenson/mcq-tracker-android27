package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.ui.tokens.McqSpacing

/** Obsidian parity: At-a-glance + heatmap + weak-spots table + Practice weakest button. */
@Composable
fun DashboardScreen() {
    LazyVerticalGrid(columns = GridCells.Adaptive(320.dp),
        contentPadding = PaddingValues(McqSpacing.s16),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
        item {
            Card { Column(Modifier.padding(McqSpacing.s16)) {
                Text("At a glance", style = MaterialTheme.typography.titleMedium)
                Text("Grades 82% · Health ok · Due 14 · Readiness 68%")
                LinearProgressIndicator(progress = 0.68f, modifier = Modifier.fillMaxWidth())
            } }
        }
        item {
            Card { Column(Modifier.padding(McqSpacing.s16)) {
                Text("Weak spots", style = MaterialTheme.typography.titleMedium)
                Text("reasoning 61% · 1:48 ↓ Practice")
                Text("recall 88% · 0:42")
                Button(onClick = {}) { Text("Practice weakest skill") }
            } }
        }
    }
}
