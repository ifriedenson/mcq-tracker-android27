package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.ui.HiddenItem
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Port of `src/study-status-modal.js`: search, an optional course filter and
 * rows grouped Excluded, Suspended, Buried, Known, each with Restore.
 *
 * The plugin's "Open" button is omitted because the app has no note viewer;
 * that is part of the open note-browser gap, not of this screen.
 */
@Composable
fun HiddenItemsScreen(
    items: List<HiddenItem>,
    onRestore: (String) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("all") }
    val courses = remember(items) {
        items.map { it.course.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val visible = items.filter { item ->
        if (course != "all" && item.course != course) false
        else {
            val needle = query.trim().lowercase()
            needle.isEmpty() || listOf(item.title, item.type, item.course, item.meta, item.summary)
                .any { it.lowercase().contains(needle) }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.hidden_items_title), style = MaterialTheme.typography.displayLarge)
        Text(
            "Known items return when their snooze ends. Buried items return tomorrow. Suspended and excluded items stay in the app but are skipped by every practice queue until you restore them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        if (items.isEmpty()) {
            SectionCard("Nothing hidden") {
                Text(
                    "Nothing is hidden right now. Use Known, Bury, Suspend or Exclude on a practice result.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Button(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Back") }
            return@Column
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search title, course or type") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (courses.size > 1) {
            Column {
                Text("Course", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    FilterChip(
                        selected = course == "all",
                        onClick = { course = "all" },
                        label = { Text("All courses") }
                    )
                    courses.take(4).forEach { name ->
                        FilterChip(
                            selected = course == name,
                            onClick = { course = name },
                            label = { Text(name) }
                        )
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            Text(
                "No hidden items match that search or course.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }

        StudyStatus.HIDDEN_ORDER.forEach { status ->
            val rows = visible.filter { it.status == status }
            if (rows.isEmpty()) return@forEach
            SectionCard("${StudyStatus.label(status)} (${rows.size})") {
                rows.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            val bits = listOf(item.type, item.meta, item.summary).filter { it.isNotBlank() }
                            Text(
                                bits.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                        TextButton(
                            onClick = { onRestore(item.id) },
                            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                        ) { Text("Restore") }
                    }
                }
            }
        }

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Done") }
    }
}
