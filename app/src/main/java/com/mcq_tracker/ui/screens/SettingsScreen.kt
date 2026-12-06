package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.SettingsRules
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * The practice settings the engine reads, laid out like the plugin's Review and
 * Practice tabs (`src/settings-tab.js:284-334` and `:500-511`):
 * a day ladder, three confidence labels, the due-queue cap and the time target.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit
) {
    var intervalsText by remember(settings) { mutableStateOf(settings.intervals.joinToString(", ")) }
    var labelsText by remember(settings) { mutableStateOf(settings.confidenceLabels.joinToString(", ")) }
    var capText by remember(settings) { mutableStateOf(settings.dailyCap.toString()) }
    var targetText by remember(settings) { mutableStateOf(settings.targetSeconds.toString()) }
    var showErrors by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    val intervals = SettingsRules.parseIntervals(intervalsText)
    val labels = SettingsRules.parseLabels(labelsText)
    val intervalsError = showErrors && intervals == null
    val labelsError = showErrors && labels == null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Settings", style = MaterialTheme.typography.displayLarge)
        Text(
            "These values are read by every session: the ladder schedules reviews, the labels name the three confidence buttons, and the cap holds due overflow for another day.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard("Review") {
            OutlinedTextField(
                value = intervalsText,
                onValueChange = { intervalsText = it; saved = false },
                label = { Text("Review intervals (days)") },
                supportingText = {
                    Text(
                        if (intervalsError) "Enter at least one positive whole number, separated by commas."
                        else "Days until review after the 1st, 2nd, 3rd… correct answer in a row. A miss always returns in 1 day."
                    )
                },
                isError = intervalsError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = labelsText,
                onValueChange = { labelsText = it; saved = false },
                label = { Text("Confidence labels") },
                supportingText = {
                    Text(
                        if (labelsError) "Enter exactly three labels, lowest to highest, separated by commas."
                        else "Three comma-separated labels, lowest to highest."
                    )
                },
                isError = labelsError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = capText,
                onValueChange = { capText = it; saved = false },
                label = { Text("Due queue daily cap") },
                supportingText = { Text("0 means no cap. Up to 500 due questions per day; overflow stays due and waits.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard("Practice") {
            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it; saved = false },
                label = { Text("Default time target (seconds)") },
                supportingText = {
                    Text("Used when a note has no target_seconds property. 0 turns the target off; the clock still counts up.")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "A note's own target_seconds always wins.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        if (saved) {
            Text("Saved.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        Button(
            onClick = {
                showErrors = true
                if (intervals != null && labels != null) {
                    onSave(
                        AppSettings(
                            intervals = intervals,
                            confidenceLabels = labels,
                            dailyCap = SettingsRules.parseCap(capText),
                            targetSeconds = SettingsRules.parseTarget(targetText)
                        )
                    )
                    saved = true
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Save settings") }

        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(
                onClick = {
                    onReset()
                    showErrors = false
                    saved = false
                },
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("Reset defaults") }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("Back") }
        }

        Text(
            "Defaults: ${AppSettings.DEFAULT_INTERVALS.joinToString(", ")} days · " +
                AppSettings.DEFAULT_LABELS.joinToString(", ") + " · no cap.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}
