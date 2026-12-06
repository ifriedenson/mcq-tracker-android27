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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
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
    onStartDaily: () -> Unit,
    onStartFocus: (Int, String) -> Unit,
    onPauseFocus: () -> Unit,
    onResumeFocus: () -> Unit,
    onFinishFocus: () -> Unit,
    onDiscardFocus: () -> Unit,
    onLogStudy: (String, Int, String, String) -> Unit,
    onDismissReminder: () -> Unit
) {
    val overall = state.overall
    var course by remember(state.lastCourse) { mutableStateOf(state.lastCourse) }
    var showLog by remember { mutableStateOf(false) }
    var clockNow by remember { mutableStateOf(System.currentTimeMillis()) }
    var reminderNow by remember { mutableStateOf(LocalDateTime.now()) }
    val activeFocus = state.focus
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            reminderNow = LocalDateTime.now()
        }
    }
    LaunchedEffect(activeFocus?.sessionId) {
        if (activeFocus != null) {
            while (true) {
                delay(1_000)
                clockNow = System.currentTimeMillis()
            }
        }
    }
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

        val reminder = Reminder.info(state.reminder, state.reminderCounts, reminderNow)
        if (reminder.visible) {
            SectionCard("Study reminder") {
                Text(reminder.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Local only · shown once a day from ${reminder.hour.toString().padStart(2, '0')}:00 · " +
                        if (reminder.osNotifications) "sent to the operating system when allowed" else "no notification is sent",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (reminder.counts.daily) {
                    Button(
                        onClick = onStartDaily,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Start daily quiz") }
                } else if (reminder.counts.due > 0) {
                    OutlinedButton(
                        onClick = { onQuickStart(5, null) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Start 5 minutes") }
                }
                TextButton(
                    onClick = onDismissReminder,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Dismiss today") }
            }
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

        SectionCard("Focus") {
            val focus = state.focus
            if (focus != null) {
                Text(
                    if (focus.course.isNotBlank()) "Focus · ${focus.course}" else "Focus session",
                    style = MaterialTheme.typography.titleMedium
                )
                val elapsed = FocusTimer.elapsedMs(focus, clockNow)
                val left = FocusTimer.remainingMs(focus, clockNow)
                val where = if (left > 0) "${FocusTimer.formatClock(left)} left" else "${FocusTimer.formatClock(elapsed)} elapsed"
                Text(
                    "${FocusTimer.formatClock(elapsed)} · $where",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = if (focus.runningSince != null) onPauseFocus else onResumeFocus,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(if (focus.runningSince != null) "Pause" else "Resume") }
                    OutlinedButton(
                        onClick = onFinishFocus,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text("Finish & log") }
                }
                TextButton(onClick = onDiscardFocus) { Text("Discard") }
            } else {
                val summary = state.study
                Text(
                    "${summary.todayMinutes} / ${summary.goalMinutes} min today · ${summary.streak}-day streak",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text("Course (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    listOf(15, 25, 45).forEach { minutes ->
                        val start = { onStartFocus(minutes, course) }
                        val modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        if (minutes == 25) {
                            Button(onClick = start, modifier = modifier) { Text("Start 25") }
                        } else {
                            OutlinedButton(onClick = start, modifier = modifier) { Text("Start $minutes") }
                        }
                    }
                }
                TextButton(onClick = { showLog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Log study time")
                }
                if (summary.weekMinutes > 0 || summary.todayMinutes > 0) {
                    Text(
                        "${summary.weekMinutes} min in the last 7 days · goal ${summary.goalPct}% today",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                val courses = summary.byCourse.entries
                    .filter { it.key != "No course" }
                    .sortedByDescending { it.value }
                    .take(3)
                if (courses.isNotEmpty()) {
                    Text(
                        courses.joinToString(" · ") { "${it.key}: ${it.value} min" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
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
                onClick = { onStart(SessionMode.SMART, 10, null, null) },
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

    if (showLog) {
        LogStudyDialog(
            today = state.today,
            initialCourse = state.lastCourse,
            onDismiss = { showLog = false },
            onSave = onLogStudy
        )
    }
}

@Composable
private fun LogStudyDialog(
    today: String,
    initialCourse: String,
    onDismiss: () -> Unit,
    onSave: (String, Int, String, String) -> Unit
) {
    var date by remember { mutableStateOf(today) }
    var minutes by remember { mutableStateOf("30") }
    var course by remember { mutableStateOf(initialCourse) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log study time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    "Add time you studied offline. The focus timer logs itself when you finish a session.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it; error = null },
                    label = { Text("Date") },
                    supportingText = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it; error = null },
                    label = { Text("Minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text("Course (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsedDate = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
                val parsedMinutes = minutes.trim().toIntOrNull()
                when {
                    parsedDate == null -> error = "Enter a date like 2026-12-06."
                    parsedMinutes == null || parsedMinutes <= 0 -> error = "Enter the number of minutes you studied."
                    else -> {
                        onSave(date.trim(), parsedMinutes.coerceIn(1, StudyLog.MAX_MINUTES), course, note)
                        onDismiss()
                    }
                }
            }) { Text("Save time") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
