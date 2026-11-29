package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.ui.tokens.McqSpacing

/** Obsidian parity: Today = due/new counts + Start 5 min + Start mixed review entry. */
@Composable
fun TodayScreen(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
        Text("Today", style = MaterialTheme.typography.displayLarge)
        Card { Column(Modifier.padding(McqSpacing.s16)) {
            Text("Due 14 · New 6 · Next exam in 21d")
            Text("Readiness 68%", style = MaterialTheme.typography.titleMedium)
        } }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text("Start 5 minutes")
        }
        OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text("Start mixed review")
        }
    }
}
