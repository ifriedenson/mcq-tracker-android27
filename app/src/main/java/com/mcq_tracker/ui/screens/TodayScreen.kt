package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.ReadingPlan
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.domain.TodayDashboard
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.domain.Frq
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Obsidian parity for `src/today-view.js`: live counts, the plugin's ordered
 * dashboard cards and the links into practice, cards, assignments and the
 * local study workspace. Calendar-only cards stay absent rather than showing
 * an invented class or exam.
 */
@Composable
fun TodayScreen(
    state: TrackerState,
    readingNotice: String?,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onStartIds: (List<String>, String) -> Unit,
    onReviewCards: (List<String>) -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
    onHidden: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit,
    onReview: () -> Unit,
    onPomodoro: () -> Unit,
    onWhatsNew: () -> Unit,
    onAssignments: () -> Unit,
    onFlashcards: () -> Unit,
    onNewCard: () -> Unit,
    onStudy: () -> Unit,
    onStartDaily: () -> Unit,
    onStartFocus: (Int, String) -> Unit,
    onPauseFocus: () -> Unit,
    onResumeFocus: () -> Unit,
    onFinishFocus: () -> Unit,
    onDiscardFocus: () -> Unit,
    onLogStudy: (String, Int, String, String) -> Unit,
    onAddReading: (String, (Boolean, String) -> Unit) -> Unit,
    onUpdateReading: (String, Int) -> Unit,
    onDeleteReading: (String) -> Unit,
    onDismissReminder: () -> Unit,
    onClearReadingNotice: () -> Unit,
    onMixedReview: () -> Unit = {},
    onOpenFrq: () -> Unit = {}
) {
    val overall = state.overall
    val today = state.today
    val header = TodayDashboard.header(state.questions, today)
    val cards = TodayDashboard.flashcardCounts(state.cards, state.cardSettings.enabled, today, LocalDateTime.now())
    val due = TodayDashboard.dueQueue(
        state.questions,
        state.cards,
        state.cardSettings.enabled,
        today,
        state.dailyCap
    )
    val tasks = TodayDashboard.tasks(
        state.questions,
        state.cards,
        state.cardSettings.enabled,
        state.assignments,
        today
    )
    val plan = TodayDashboard.studyPlan(
        state.workspace.plans,
        state.questions,
        state.cards,
        state.assignments,
        state.workspace.lectures,
        state.readingPlans,
        today
    )
    val nextExam = TodayDashboard.nextExam(state.workspace.plans, today)
    val readingRows = state.readingPlans.filter { it.todayChunk > 0 || it.behindPages > 0 }.take(4)
    val study = state.study
    var course by remember(state.lastCourse) { mutableStateOf(state.lastCourse) }
    var showLog by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showReadings by remember { mutableStateOf(false) }
    var clockNow by remember { mutableStateOf(System.currentTimeMillis()) }
    var reminderNow by remember { mutableStateOf(LocalDateTime.now()) }
    val activeFocus = state.focus
    val uriHandler = LocalUriHandler.current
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
                Text(stringResource(R.string.today_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    runCatching {
                        LocalDate.parse(today).format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))
                    }.getOrDefault(today),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }
        Text(header.text, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onHidden) { Text("Hidden items") }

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

        if (header.visible == 0 && header.hidden == 0) {
            StarterChecklist(
                questions = state.questions.size,
                cards = state.cards,
                onImport = onImport,
                onFlashcards = onFlashcards
            )
        } else if (header.visible == 0) {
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
        }

        if (plan != null) {
            SectionCard("Study plan") {
                Text(
                    if (plan.daysLeft == 0) "Exam today" else "Next exam in ${plan.daysLeft} day${if (plan.daysLeft == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(plan.course, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${plan.readiness?.let { "Readiness $it%" } ?: "Readiness not set"} · ${plan.due} due · " +
                        "${plan.fresh} new · ${plan.cardsDue} cards",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(plan.evidence.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                if (plan.workItems.isNotEmpty()) {
                    Text(plan.workItems.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = { if (plan.poolIds.isNotEmpty()) onStartIds(plan.poolIds, "Study plan") },
                        enabled = plan.poolIds.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text("Start 10 min") }
                    OutlinedButton(
                        onClick = { if (plan.cramIds.isNotEmpty()) onStartIds(plan.cramIds, "Cram 10 min") },
                        enabled = plan.cramIds.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text("Cram 10 min") }
                }
                TextButton(onClick = onStudy, modifier = Modifier.fillMaxWidth()) { Text("Open topic planner") }
            }
        }

        if (readingRows.isNotEmpty()) {
            SectionCard("Readings") {
                for (row in readingRows) {
                    Text(
                        row.course.ifBlank { "Reading plan" },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(row.title.ifBlank { "Reading" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (row.todayChunk > 0) "Today: ${row.todayChunk} pages" else "No pages scheduled today") +
                            (if (row.behindPages > 0) " · ${row.behindPages} behind" else "") +
                            (if (row.dueDate.isNotBlank()) " · due ${row.dueDate}" else ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${row.read}/${row.pages} pages · ${ReadingPlan.statusLabel(row.status)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                OutlinedButton(onClick = { showReadings = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage reading plans")
                }
            }
        }

        val frq = Frq.section(state.frqPrompts, today)
        if (frq.dueCount > 0) {
            SectionCard(Frq.TITLE) {
                Text(
                    "${frq.dueCount} free-response prompt${if (frq.dueCount == 1) "" else "s"} due",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(Frq.META, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                frq.due.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                            Text(entry.scoreLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        TextButton(onClick = onOpenFrq) { Text("Practice") }
                    }
                }
                if (frq.upcoming > 0) {
                    Text(
                        "${frq.upcoming} more scheduled for later this week.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Button(
                    onClick = onOpenFrq,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(Frq.OPEN_PRACTICE)
                }
            }
        } else if (state.frqPrompts.isEmpty()) {
            // Without a vault there is no note to scan for AP FRQ prompts, so this
            // card is also the way in: it opens the screen that creates the first one.
            SectionCard(Frq.TITLE) {
                Text("No free-response prompts yet", style = MaterialTheme.typography.titleMedium)
                Text(Frq.META, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Button(
                    onClick = onOpenFrq,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(Frq.NEW_PROMPT)
                }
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

        if (tasks.isNotEmpty()) {
            SectionCard("Tasks") {
                for (task in tasks) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, style = MaterialTheme.typography.bodyLarge)
                            Text(task.meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        if (task.kind == "review") {
                            if (state.overall.due > 0) {
                                Button(
                                    onClick = { onQuickStart(5, null) },
                                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                                ) { Text("Start 5 minutes") }
                            }
                        } else {
                            TextButton(
                                onClick = onAssignments,
                                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                            ) { Text("Open") }
                        }
                    }
                }
                val work = TodayDashboard.workload(state.assignments, today)
                if (work.total > 0) {
                    Text(
                        "Estimated workload · today ${Assignments.formatEstimate(work.todayMinutes).ifEmpty { "0m" }} · " +
                            "next 7 days ${Assignments.formatEstimate(work.weekMinutes).ifEmpty { "0m" }}" +
                            (if (work.overdueMinutes > 0) " · overdue ${Assignments.formatEstimate(work.overdueMinutes)}" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = onAssignments, modifier = Modifier.fillMaxWidth()) { Text("Open Assignments") }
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
                Text(
                    "${study.todayMinutes} / ${study.goalMinutes} min today · ${study.streak}-day streak",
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
                if (study.weekMinutes > 0 || study.todayMinutes > 0) {
                    Text(
                        "${study.weekMinutes} min in the last 7 days · goal ${study.goalPct}% today",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                val courses = study.byCourse.entries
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

        if (due.shown.total > 0) {
            SectionCard("Due across modules") {
                val parts = ArrayList<String>()
                if (due.shown.questions > 0) parts += "${due.shown.questions} question${if (due.shown.questions == 1) "" else "s"}"
                if (due.shown.cardTotal > 0) parts += "${due.shown.cardTotal} flashcard${if (due.shown.cardTotal == 1) "" else "s"}"
                Text(
                    parts.joinToString(" · ") + " due or new" +
                        (if (due.deferred > 0) " · ${due.deferred} held by the daily cap" else ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                for (item in due.items) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            Text(item.meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Text(if (item.isNew) "New" else "Due", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    if (due.shown.questions > 0) {
                        OutlinedButton(
                            onClick = {
                                onStartIds(
                                    due.all.filter { it.type == TodayDashboard.ItemType.QUESTION }.map { it.id },
                                    "today"
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text("Practice ${due.shown.questions}") }
                    }
                    if (due.shown.cardTotal > 0) {
                        OutlinedButton(
                            onClick = {
                                onReviewCards(due.all.filter { it.type != TodayDashboard.ItemType.QUESTION }.map { it.id })
                            },
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text("Review ${due.shown.cardTotal}") }
                    }
                }
                if (due.shown.questions > 0 && due.shown.cardTotal > 0) {
                    Button(
                        onClick = onMixedReview,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text("Start mixed review") }
                }
                TextButton(onClick = { showQueue = true }, modifier = Modifier.fillMaxWidth()) { Text("Open due queue") }
            }
        }

        if (cards.enabled) {
            SectionCard("Flashcards") {
                Text(
                    if (cards.dueOrNew > 0) "Ready to review" else "All caught up",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    if (cards.dueOrNew > 0) "${cards.dueOrNew} flashcard${if (cards.dueOrNew == 1) "" else "s"} due or new"
                    else "${cards.total} flashcard${if (cards.total == 1) "" else "s"} in your decks",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Flashcards and vocabulary share the same review schedule as your questions.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    "AI-graded typed answers are not enabled in this build.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = onFlashcards,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(if (cards.dueOrNew > 0) "Review flashcards" else "Open flashcards") }
                    if (cards.dueOrNew > 0) {
                        OutlinedButton(
                            onClick = onNewCard,
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text("New flashcard") }
                    }
                }
            }
        }

        if (nextExam != null) {
            SectionCard("Next up") {
                Text("Next exam", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline)
                Text(nextExam.course, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${nextExam.examDay} · ${if (nextExam.daysLeft == 0) "today" else "in ${nextExam.daysLeft} day${if (nextExam.daysLeft == 1) "" else "s"}"}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (nextExam.resourceTitle.isNotBlank()) {
                    Text(
                        "Saved resource: ${nextExam.resourceTitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    TextButton(onClick = {
                        if (nextExam.resourceUrl.isNotBlank()) uriHandler.openUri(nextExam.resourceUrl)
                    }) { Text("Open resource") }
                }
            }
        }

        if (overall.total > 0) {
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
        }

        if (overall.total > 0 && header.visible > 0) {
            Button(
                onClick = { onQuickStart(5, null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start 5 minutes") }
            OutlinedButton(
                onClick = { onStart(SessionMode.SMART, 10, null, null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Start smart review") }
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

        TextButton(onClick = { showReadings = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Reading plans (${state.readingPlans.size})")
        }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Text("Import more notes")
        }
        Spacer(Modifier.padding(bottom = McqSpacing.s8))
    }

    if (showQueue) {
        DueQueueDialog(
            state = state,
            onClose = { showQueue = false },
            onStartIds = { ids ->
                showQueue = false
                onStartIds(ids, "the due queue")
            },
            onReviewCards = { ids ->
                showQueue = false
                onReviewCards(ids)
            }
        )
    }
    if (showReadings) {
        ReadingPlansDialog(
            rows = state.readingPlans,
            notice = readingNotice,
            onClearNotice = onClearReadingNotice,
            onAdd = onAddReading,
            onUpdate = onUpdateReading,
            onDelete = onDeleteReading,
            onClose = { showReadings = false }
        )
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
private fun StarterChecklist(
    questions: Int,
    cards: List<com.mcq_tracker.domain.Flashcards.Card>,
    onImport: () -> Unit,
    onFlashcards: () -> Unit
) {
    val reviewed = cards.count { it.attempts > 0 }
    val picked = questions > 0 || cards.isNotEmpty()
    val generated = questions > 0
    val reviewedDone = reviewed >= 5
    SectionCard("Get started in 3 steps") {
        Text(
            "One short loop: import a file, generate questions, review flashcards.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text("${if (picked) "\u2713 " else ""}1. Pick a PDF", style = MaterialTheme.typography.bodyLarge)
        Text("Choose a lecture PDF to study.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Button(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text("Import a file")
        }
        Text("${if (generated) "\u2713 " else ""}2. Generate questions", style = MaterialTheme.typography.bodyLarge)
        Text("Turn your material into quiz questions.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Text(
            "AI generation needs a configured provider; import an existing question file instead.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text("${if (reviewedDone) "\u2713 " else ""}3. Review 5 flashcards", style = MaterialTheme.typography.bodyLarge)
        Text(
            if (reviewedDone) "$reviewed reviewed — nice work." else "${minOf(reviewed, 5)} of 5 reviewed",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Button(onClick = onFlashcards, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text("Open flashcards")
        }
    }
}

@Composable
private fun DueQueueDialog(
    state: TrackerState,
    onClose: () -> Unit,
    onStartIds: (List<String>) -> Unit,
    onReviewCards: (List<String>) -> Unit
) {
    val queue = TodayDashboard.dueQueue(
        state.questions,
        state.cards,
        state.cardSettings.enabled,
        state.today,
        state.dailyCap,
        limit = 100
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Due across modules") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    "${queue.shown.total} item${if (queue.shown.total == 1) "" else "s"} due or new · " +
                        "${queue.shown.questions} question${if (queue.shown.questions == 1) "" else "s"} · " +
                        "${queue.shown.cardTotal} card${if (queue.shown.cardTotal == 1) "" else "s"}" +
                        (if (queue.deferred > 0) " · ${queue.deferred} held for another day by the daily cap" else ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (queue.items.isEmpty()) {
                    Text(
                        "Nothing is due across the enabled modules. New cards and questions will appear here.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                for (item in queue.items) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            Text(item.meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            Text(
                                if (item.isNew) "New" else if (item.dueDate.isNotBlank()) "Due ${item.dueDate}" else "Due",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        TextButton(onClick = {
                            if (item.type == TodayDashboard.ItemType.QUESTION) onStartIds(listOf(item.id))
                            else onReviewCards(listOf(item.id))
                        }) { Text(if (item.type == TodayDashboard.ItemType.QUESTION) "Practice" else "Review") }
                    }
                }
                if (queue.shown.questions > 0 && queue.shown.cardTotal > 0) {
                    Text(
                        "Mixed question-and-card review is not available; the two practice screens stay separate.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (queue.shown.questions > 0) {
                    TextButton(onClick = {
                        onStartIds(queue.all.filter { it.type == TodayDashboard.ItemType.QUESTION }.map { it.id })
                    }) { Text("Practice questions") }
                }
                if (queue.shown.cardTotal > 0) {
                    TextButton(onClick = {
                        onReviewCards(queue.all.filter { it.type != TodayDashboard.ItemType.QUESTION }.map { it.id })
                    }) { Text("Review cards") }
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

@Composable
private fun ReadingPlansDialog(
    rows: List<ReadingPlan.Row>,
    notice: String?,
    onClearNotice: () -> Unit,
    onAdd: (String, (Boolean, String) -> Unit) -> Unit,
    onUpdate: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onClose: () -> Unit
) {
    var source by remember {
        mutableStateOf(
            "title: Biology chapter 4\npages: 40\nstart: ${LocalDate.now()}\n" +
                "target: ${LocalDate.now().plusDays(14)}\ndays: mon-fri\nread: 0"
        )
    }
    var progressFor by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Reading plans") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (rows.isEmpty()) {
                    Text("No reading plans yet.", style = MaterialTheme.typography.bodyMedium)
                }
                for (row in rows) {
                    val rowCourse = row.course.ifBlank { "Reading plan" }
                    Text(row.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$rowCourse · ${row.read}/${row.pages} pages · ${ReadingPlan.statusLabel(row.status)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        TextButton(onClick = {
                            progressFor = row.id
                            progress = row.read.toString()
                        }) { Text("Update progress") }
                        TextButton(onClick = { onDelete(row.id) }) { Text("Delete") }
                    }
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    TextButton(onClick = onClearNotice) { Text("Dismiss message") }
                }
                if (progressFor != null) {
                    OutlinedTextField(
                        value = progress,
                        onValueChange = { progress = it; error = "" },
                        label = { Text("Pages read") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        val pages = progress.trim().toIntOrNull()
                        if (pages == null || pages < 0) error = "Enter the pages read so far."
                        else {
                            onUpdate(progressFor!!, pages)
                            progressFor = null
                        }
                    }) { Text("Save progress") }
                }
                Text("New plan", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it; error = "" },
                    label = { Text("reading-plan block") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Use title, pages, start, target, days and read. Add due, author, course, exam or off when needed.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
                Button(onClick = {
                    onAdd(source) { ok, message -> if (!ok) error = message }
                }) { Text("Add reading plan") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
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
