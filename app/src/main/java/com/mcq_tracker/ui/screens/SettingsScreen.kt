package com.mcq_tracker.ui.screens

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.mcq_tracker.R
import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.ModulePresets
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SettingsBackup
import com.mcq_tracker.domain.SettingsRules
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate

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
    onSync: () -> Unit,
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
    // The six module switches, written by the Save button or by a preset.
    var modules by remember(settings) { mutableStateOf(settings.modules) }
    var presetChanged by remember { mutableStateOf(emptyList<String>()) }
    var presetUnchanged by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var backupText by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf("") }
    val savedMessage = stringResource(R.string.settings_backup_saved)
    val noFileMessage = stringResource(R.string.settings_backup_no_file)
    val writeFailedMessage = stringResource(R.string.settings_backup_write_failed)
    val readFailedMessage = stringResource(R.string.settings_backup_read_failed)
    val restoredMessage = stringResource(R.string.settings_backup_restored)

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) {
            backupStatus = noFileMessage
            return@rememberLauncherForActivityResult
        }
        val text = backupText
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: error("No output stream")
        }
        backupStatus = if (written.isSuccess) savedMessage else writeFailedMessage
    }
    val backupOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text == null) {
            backupStatus = readFailedMessage
            return@rememberLauncherForActivityResult
        }
        val restored = SettingsBackup.parse(text)
        val next = restored.settings
        if (restored.ok && next != null) {
            onSave(next)
            saved = false
            backupStatus = restoredMessage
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
            stringResource(R.string.settings_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(stringResource(R.string.settings_modules_title)) {
            Text(
                stringResource(R.string.settings_modules_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            for (module in ModulePresets.MODULES) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(moduleLabel(module.id), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            moduleDescription(module.id),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = ModulePresets.on(modules, module.id),
                        onCheckedChange = { on ->
                            modules = ModulePresets.with(modules, module.id, on)
                            presetChanged = emptyList()
                            presetUnchanged = false
                            saved = false
                        }
                    )
                }
            }
            Text(
                stringResource(R.string.settings_modules_saved),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(stringResource(R.string.settings_preset_title)) {
            Text(
                stringResource(R.string.settings_preset_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            for (preset in ModulePresets.PRESETS) {
                OutlinedButton(
                    onClick = {
                        val flags = ModulePresets.presetFlags(preset.id) ?: return@OutlinedButton
                        val diff = ModulePresets.changed(modules, flags)
                        modules = flags
                        presetChanged = diff
                        presetUnchanged = diff.isEmpty()
                        saved = false
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(presetLabel(preset.id)) }
            }
            when {
                presetUnchanged -> Text(
                    stringResource(R.string.settings_preset_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                presetChanged.isNotEmpty() -> Text(
                    stringResource(
                        R.string.settings_preset_applied,
                        presetChanged.joinToString(", ") { context.getString(moduleLabelRes(it)) }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        SectionCard(stringResource(R.string.settings_review_title)) {
            OutlinedTextField(
                value = intervalsText,
                onValueChange = { intervalsText = it; saved = false },
                label = { Text(stringResource(R.string.settings_intervals_label)) },
                supportingText = {
                    Text(
                        stringResource(
                            if (intervalsError) R.string.settings_intervals_error else R.string.settings_intervals_help
                        )
                    )
                },
                isError = intervalsError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = labelsText,
                onValueChange = { labelsText = it; saved = false },
                label = { Text(stringResource(R.string.settings_labels_label)) },
                supportingText = {
                    Text(
                        stringResource(
                            if (labelsError) R.string.settings_labels_error else R.string.settings_labels_help
                        )
                    )
                },
                isError = labelsError,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = capText,
                onValueChange = { capText = it; saved = false },
                label = { Text(stringResource(R.string.settings_cap_label)) },
                supportingText = { Text(stringResource(R.string.settings_cap_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard(stringResource(R.string.settings_practice_title)) {
            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it; saved = false },
                label = { Text(stringResource(R.string.settings_target_label)) },
                supportingText = { Text(stringResource(R.string.settings_target_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                stringResource(R.string.settings_target_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }

        SectionCard(stringResource(R.string.settings_goal_title)) {
            OutlinedTextField(
                value = goalText,
                onValueChange = { goalText = it; saved = false },
                label = { Text(stringResource(R.string.settings_goal_label)) },
                supportingText = { Text(stringResource(R.string.settings_goal_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard(stringResource(R.string.settings_daily_title)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_daily_enabled), style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Switch(checked = daily.enabled, onCheckedChange = onDailyEnabled)
            }
            OutlinedTextField(
                value = dailyCountText,
                onValueChange = { dailyCountText = it },
                label = { Text(stringResource(R.string.settings_daily_count_label)) },
                supportingText = { Text(stringResource(R.string.settings_daily_count_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_daily_freeze), style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Switch(checked = daily.freezeEnabled, onCheckedChange = onDailyFreeze)
            }
            Text(
                stringResource(R.string.settings_daily_freeze_help, daily.freezeEvery),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = { dailyCountText.toIntOrNull()?.let { onDailyCount(it.coerceIn(1, 50)) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_daily_save)) }
        }

        SectionCard(stringResource(R.string.settings_reminders_title)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_reminder_enabled), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.settings_reminder_enabled_help),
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
                label = { Text(stringResource(R.string.settings_reminder_hour_label)) },
                supportingText = { Text(stringResource(R.string.settings_reminder_hour_help)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                stringResource(R.string.settings_today_reminder),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.settings_dismiss_help),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onReminderDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_dismiss_today)) }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_os_label), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.settings_os_help),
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
            ) { Text(stringResource(R.string.settings_request_permission)) }
        }

        if (saved) {
            Text(
                stringResource(R.string.settings_saved),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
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
                            reminder = settings.reminder,
                            modules = modules
                        )
                    )
                    saved = true
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.settings_save)) }

        SectionCard(stringResource(R.string.settings_backup_title)) {
            Text(
                stringResource(R.string.settings_backup_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = {
                    backupText = SettingsBackup.export(settings.copy(modules = modules), LocalDate.now().toString())
                    backupSaver.launch(SettingsBackup.fileName(LocalDate.now().toString()))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_backup_export)) }
            OutlinedButton(
                onClick = { backupOpener.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_backup_restore)) }
            if (backupStatus.isNotBlank()) {
                Text(backupStatus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard(stringResource(R.string.settings_sync_title)) {
            Text(
                stringResource(R.string.settings_sync_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedButton(
                onClick = onSync,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_sync_button)) }
        }

        OutlinedButton(
            onClick = onData,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.settings_data_button)) }
        Text(
            stringResource(R.string.settings_data_help),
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
            ) { Text(stringResource(R.string.settings_reset)) }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.settings_back)) }
        }

        Text(
            stringResource(
                R.string.settings_defaults,
                AppSettings.DEFAULT_INTERVALS.joinToString(", "),
                AppSettings.DEFAULT_LABELS.joinToString(", ")
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

/** The registry's label and description, so the six modules read from the table. */
@Composable
private fun moduleLabel(id: String): String = stringResource(moduleLabelRes(id))

@Composable
private fun moduleDescription(id: String): String = stringResource(moduleDescriptionRes(id))

@Composable
private fun presetLabel(id: String): String = stringResource(
    when (id) {
        "ap" -> R.string.settings_preset_ap
        "sat" -> R.string.settings_preset_sat
        "university" -> R.string.settings_preset_university
        "language" -> R.string.settings_preset_language
        "stem" -> R.string.settings_preset_stem
        "flashcards" -> R.string.settings_preset_flashcards
        "off" -> R.string.settings_preset_off
        else -> R.string.settings_preset_title
    }
)

private fun moduleLabelRes(id: String): Int = when (id) {
    "mcq" -> R.string.settings_module_mcq
    "cards" -> R.string.settings_module_cards
    "calendar" -> R.string.settings_module_calendar
    "assignments" -> R.string.settings_module_assignments
    "ai" -> R.string.settings_module_ai
    "reference" -> R.string.settings_module_reference
    else -> R.string.settings_modules_title
}

private fun moduleDescriptionRes(id: String): Int = when (id) {
    "mcq" -> R.string.settings_module_mcq_desc
    "cards" -> R.string.settings_module_cards_desc
    "calendar" -> R.string.settings_module_calendar_desc
    "assignments" -> R.string.settings_module_assignments_desc
    "ai" -> R.string.settings_module_ai_desc
    "reference" -> R.string.settings_module_reference_desc
    else -> R.string.settings_modules_help
}
