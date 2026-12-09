package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SettingsBackup
import com.mcq_tracker.domain.SettingsRules
import java.time.LocalDate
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
    daily: DailyQuiz.Model,
    reminder: Reminder.Model,
    notificationStatus: String,
    onSave: (AppSettings) -> Unit,
    onDailyEnabled: (Boolean) -> Unit,
    onDailyCount: (Int) -> Unit,
    onDailyFreeze: (Boolean) -> Unit,
    onReminderEnabled: (Boolean) -> Unit,
    onReminderHour: (Int) -> Unit,
    onReminderOs: (Boolean) -> Unit,
    onReminderDismiss: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onReset: () -> Unit,
    onData: () -> Unit,
    onBack: () -> Unit
) {
    var intervalsText by remember(settings) { mutableStateOf(settings.intervals.joinToString(", ")) }
    var labelsText by remember(settings) { mutableStateOf(settings.confidenceLabels.joinToString(", ")) }
    var capText by remember(settings) { mutableStateOf(settings.dailyCap.toString()) }
    var targetText by remember(settings) { mutableStateOf(settings.targetSeconds.toString()) }
    var goalText by remember(settings) { mutableStateOf(settings.dailyGoalMinutes.toString()) }
    var dailyCountText by remember(daily.count) { mutableStateOf(daily.count.toString()) }
    var reminderHourText by remember(reminder.hour) { mutableStateOf(reminder.hour.toString()) }
    var showErrors by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var backupText by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf("") }
    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) {
            backupStatus = "No file was written."
            return@rememberLauncherForActivityResult
        }
        val text = backupText
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: error("No output stream")
        }
        backupStatus = if (written.isSuccess) "Settings saved to that file." else "Could not write the settings file."
    }
    val backupOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text == null) {
            backupStatus = "Could not read that file."
            return@rememberLauncherForActivityResult
        }
        val restored = SettingsBackup.parse(text)
        val next = restored.settings
        if (restored.ok && next != null) {
            onSave(next)
            saved = false
            backupStatus = "Settings restored from that file."
        } else {
            backupStatus = restored.message
        }
    }

    val intervals = SettingsRules.parseIntervals(intervalsText)
    val labels = SettingsRules.parseLabels(labelsText)
    val intervalsError = showErrors && intervals == null
    val labelsError = showErrors && labels == null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.displayLarge)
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

        SectionCard("Study goal") {
            OutlinedTextField(
                value = goalText,
                onValueChange = { goalText = it; saved = false },
                label = { Text("Daily study goal (minutes)") },
                supportingText = { Text("Focus and manually logged study count toward it. 5 to 480 minutes.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard("Daily quiz") {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Daily quiz", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Switch(checked = daily.enabled, onCheckedChange = onDailyEnabled)
            }
            OutlinedTextField(
                value = dailyCountText,
                onValueChange = { dailyCountText = it },
                label = { Text("Questions a day") },
                supportingText = { Text("1 to 50. The same day gives the same set.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Freeze missed days", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Switch(checked = daily.freezeEnabled, onCheckedChange = onDailyFreeze)
            }
            Text(
                "A freeze protects a missed day once earned; one is earned every ${daily.freezeEvery} completions, up to 3.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = { dailyCountText.toIntOrNull()?.let { onDailyCount(it.coerceIn(1, 50)) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Save daily quiz") }
        }

        SectionCard("Reminders") {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Daily study reminder", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "A quiet in-app nudge on Today, at most once a day. It sends nothing and is off by default.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(checked = reminder.enabled, onCheckedChange = onReminderEnabled)
            }
            OutlinedTextField(
                value = reminderHourText,
                onValueChange = {
                    reminderHourText = it
                    it.trim().toIntOrNull()?.let { hour -> onReminderHour(hour) }
                },
                label = { Text("Reminder hour") },
                supportingText = { Text("The local hour for the in-app nudge, from 0 to 23. Default 9.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Today's reminder",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Hide today's nudge without changing the schedule.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onReminderDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Dismiss today") }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Operating-system notifications", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Show the daily reminder as a system notification, at most once a day. Off by default; nothing is sent over the network, and the permission prompt appears only when you turn this on or press the button.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(checked = reminder.osNotifications, onCheckedChange = onReminderOs)
            }
            Text(
                notificationStatus,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onRequestNotificationPermission,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Request permission") }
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
                            targetSeconds = SettingsRules.parseTarget(targetText),
                            dailyGoalMinutes = SettingsRules.parseGoal(goalText),
                            lastCourse = settings.lastCourse,
                            reminder = settings.reminder
                        )
                    )
                    saved = true
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Save settings") }

        SectionCard("Backup and restore") {
            Text(
                "Saves the review ladder, the three confidence labels, the due cap, the time target, " +
                    "the study goal and the reminder settings as one JSON file. The daily quiz ledger " +
                    "lives in another store, so it is not part of this file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = {
                    backupText = SettingsBackup.export(settings, LocalDate.now().toString())
                    backupSaver.launch(SettingsBackup.fileName(LocalDate.now().toString()))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Export settings") }
            OutlinedButton(
                onClick = { backupOpener.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Restore settings") }
            if (backupStatus.isNotBlank()) {
                Text(backupStatus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        OutlinedButton(
            onClick = onData,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Data and study bundles") }
        Text(
            "Browse every local note, export a study bundle for the plugin, or restore one.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )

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
