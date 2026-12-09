package com.mcq_tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * The three confidence labels, stored as 1..3; the labels come from Settings.
 * The question line is passed in, so its words come from the string table.
 */
@Composable
fun ConfidenceRow(
    selected: Int,
    enabled: Boolean,
    labels: List<String>,
    title: String,
    onSelect: (Int) -> Unit
) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(bottom = McqSpacing.s8)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            labels.take(3).forEachIndexed { index, label ->
                FilterChip(
                    selected = selected == index + 1,
                    onClick = { onSelect(index + 1) },
                    enabled = enabled,
                    label = {
                        Text(
                            label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
        }
    }
}

/** A large number with a label, used on Today and the dashboard. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
