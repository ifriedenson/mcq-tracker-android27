package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.SrsLadder
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Obsidian parity: Passage/Question tabs on phone, choices + confidence 1..5 + Submit 48dp.
 * Grading + SRS live in domain.SrsLadder (sacred logic — visuals only here).
 */
@Composable
fun PracticeScreen(onDone: () -> Unit) {
    var picked by remember { mutableStateOf<String?>(null) }
    var confidence by remember { mutableStateOf(4) }
    var submitted by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(1) }
    val choices = listOf("A · NADP+ reductase", "B · ATP synthase gradient", "C · Plastocyanin")
    val answer = "B"

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Passage") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Question") })
        }
        LazyColumn(Modifier.weight(1f).padding(McqSpacing.s16)) {
            item {
                if (tab == 0) {
                    Text("Stroma pH rises to 8 during light reactions. Thylakoid lumen stays acidic; ATP synthase uses the gradient.")
                } else {
                    Text("Q12 · Photosynthesis", style = MaterialTheme.typography.titleMedium)
                    Text("Which carrier is directly affected?")
                    choices.forEach { c ->
                        val letter = c.substring(0, 1)
                        Row(Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                            .selectable(selected = picked == letter, onClick = { picked = letter; submitted = false })
                            .padding(vertical = 4.dp)) {
                            RadioButton(selected = picked == letter, onClick = { picked = letter; submitted = false })
                            Text(c, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    Text("Confidence")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..5).forEach { n ->
                            FilterChip(selected = confidence == n, onClick = { confidence = n }, label = { Text("$n") })
                        }
                    }
                    if (submitted && picked != null) {
                        val ok = SrsLadder.grade(picked!!, answer)
                        val srs = SrsLadder.next(streak = 2, correct = ok, confidence = confidence)
                        Text(if (ok) "Correct ✓ — next review in ${srs.nextInDays}d" else "Miss — back tomorrow",
                            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        Button(
            onClick = { if (picked != null && !submitted) submitted = true else onDone() },
            enabled = picked != null,
            modifier = Modifier.fillMaxWidth().padding(McqSpacing.s16).heightIn(min = McqSpacing.touchMin)
        ) { Text(if (submitted) "Next · Review" else "Submit · 02:14 ⏸") }
    }
}
