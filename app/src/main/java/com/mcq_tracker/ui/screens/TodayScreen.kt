package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.ClassCalendar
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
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
    onOpenFrq: () -> Unit = {},
    calendar: ClassCalendar.Settings = ClassCalendar.Settings(),
    onSaveCalendar: (ClassCalendar.Settings) -> Unit = {},
    examResources: Map<String, List<TodayDashboard.ExamResource>> = emptyMap(),
    onAttachExamResource: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onRemoveExamResource: (String, String, String) -> Unit = { _, _, _ -> }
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
    val moreExams = TodayDashboard.upcomingExams(state.workspace.plans, today).drop(1)
    val readingRows = state.readingPlans.filter { it.todayChunk > 0 || it.behindPages > 0 }.take(4)
    val study = state.study
    var course by remember(state.lastCourse) { mutableStateOf(state.lastCourse) }
    var showLog by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showReadings by remember { mutableStateOf(false) }
    var clockNow by remember { mutableStateOf(System.currentTimeMillis()) }
    var showCalendar by remember { mutableStateOf(false) }
    var attachTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val pendingGrades = TodayDashboard.pendingGrades(state.cards)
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
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.today_settings))
            }
        }
        Text(header.text, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onHidden) { Text(stringResource(R.string.today_hidden_items)) }

        if (state.loading) {
            LinearProgressIndicator(progress = { 0f }, modifier = Modifier.fillMaxWidth())
            return@Column
        }

        val reminder = Reminder.info(state.reminder, state.reminderCounts, reminderNow)
        if (reminder.visible) {
            SectionCard(stringResource(R.string.today_study_reminder)) {
                Text(reminder.text, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        if (reminder.osNotifications) R.string.today_reminder_note_os
                        else R.string.today_reminder_note_local,
                        reminder.hour.toString().padStart(2, '0')
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (reminder.counts.daily) {
                    Button(
                        onClick = onStartDaily,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_start_daily)) }
                } else if (reminder.counts.due > 0) {
                    OutlinedButton(
                        onClick = { onQuickStart(5, null) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_start_five)) }
                }
                TextButton(
                    onClick = onDismissReminder,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.today_dismiss_today)) }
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
            SectionCard(stringResource(R.string.today_all_hidden)) {
                Text(
                    stringResource(R.string.today_all_hidden_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onHidden,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.today_manage_hidden)) }
            }
        }

        if (plan != null) {
            SectionCard(stringResource(R.string.today_study_plan)) {
                Text(
                    if (plan.daysLeft == 0) stringResource(R.string.today_exam_today)
                    else pluralStringResource(R.plurals.today_exam_in_days, plan.daysLeft, plan.daysLeft),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(plan.course, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.today_plan_summary,
                        plan.readiness?.let { stringResource(R.string.today_readiness_pct, it) }
                            ?: stringResource(R.string.today_readiness_unset),
                        plan.due,
                        plan.fresh,
                        plan.cardsDue
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(plan.evidence.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                if (plan.workItems.isNotEmpty()) {
                    Text(plan.workItems.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = { if (plan.poolIds.isNotEmpty()) onStartIds(plan.poolIds, "session_study_plan") },
                        enabled = plan.poolIds.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_start_ten)) }
                    OutlinedButton(
                        onClick = { if (plan.cramIds.isNotEmpty()) onStartIds(plan.cramIds, "session_cram") },
                        enabled = plan.cramIds.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_cram_ten)) }
                }
                TextButton(onClick = onStudy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.today_open_planner)) }
            }
        }

        ClassCalendarCard(calendar, today, onEdit = { showCalendar = true })
        if (showCalendar) {
            ClassCalendarDialog(
                initial = calendar,
                onDismiss = { showCalendar = false },
                onSave = {
                    onSaveCalendar(it)
                    showCalendar = false
                }
            )
        }

        if (readingRows.isNotEmpty()) {
            SectionCard(stringResource(R.string.today_readings)) {
                for (row in readingRows) {
                    Text(
                        row.course.ifBlank { stringResource(R.string.today_reading_plan) },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(row.title.ifBlank { stringResource(R.string.today_reading) }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (row.todayChunk > 0) stringResource(R.string.today_reading_today_pages, row.todayChunk)
                        else stringResource(R.string.today_reading_no_pages)) +
                            (if (row.behindPages > 0) stringResource(R.string.today_reading_behind, row.behindPages) else "") +
                            (if (row.dueDate.isNotBlank()) stringResource(R.string.today_reading_due, row.dueDate) else ""),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.today_reading_progress, row.read, row.pages, ReadingPlan.statusLabel(row.status)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                OutlinedButton(onClick = { showReadings = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.today_manage_readings))
                }
            }
        }

        val frq = Frq.section(state.frqPrompts, today)
        if (frq.dueCount > 0) {
            SectionCard(Frq.TITLE) {
                Text(
                    pluralStringResource(R.plurals.today_frq_due, frq.dueCount, frq.dueCount),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(Frq.META, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                frq.due.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                            Text(entry.scoreLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        TextButton(onClick = onOpenFrq) { Text(stringResource(R.string.today_practice)) }
                    }
                }
                if (frq.upcoming > 0) {
                    Text(
                        stringResource(R.string.today_frq_more, frq.upcoming),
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
                Text(stringResource(R.string.today_frq_none), style = MaterialTheme.typography.titleMedium)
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
            SectionCard(stringResource(R.string.today_daily_quiz)) {
                val daily = state.dailyStatus
                Text(
                    if (daily.done) stringResource(R.string.today_daily_complete)
                    else pluralStringResource(R.plurals.today_daily_count, daily.count, daily.count),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    pluralStringResource(R.plurals.today_daily_streak, daily.streak, daily.streak, daily.best) +
                        (if (daily.freezeEnabled) {
                            pluralStringResource(R.plurals.today_daily_freezes, daily.freezes, daily.freezes)
                        } else "") +
                        (if (daily.done) stringResource(R.string.today_daily_once) else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = onStartDaily,
                    enabled = daily.count > 0,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        if (daily.done) stringResource(R.string.today_practice_again)
                        else stringResource(R.string.today_start_daily)
                    )
                }
            }
        }

        if (tasks.isNotEmpty()) {
            SectionCard(stringResource(R.string.today_tasks)) {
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
                                ) { Text(stringResource(R.string.today_start_five)) }
                            }
                        } else {
                            TextButton(
                                onClick = onAssignments,
                                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                            ) { Text(stringResource(R.string.today_open)) }
                        }
                    }
                }
                // Row #36: the module switch hides the workload line too.
                val work = if (state.assignmentSettings.enabled) {
                    TodayDashboard.workload(state.assignments, today)
                } else {
                    null
                }
                if (work != null && work.total > 0) {
                    Text(
                        stringResource(
                            R.string.today_workload,
                            Assignments.formatEstimate(work.todayMinutes).ifEmpty { "0m" },
                            Assignments.formatEstimate(work.weekMinutes).ifEmpty { "0m" }
                        ) +
                            (if (work.overdueMinutes > 0) {
                                stringResource(
                                    R.string.today_workload_overdue,
                                    Assignments.formatEstimate(work.overdueMinutes)
                                )
                            } else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = onAssignments, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.today_open_assignments))
                }
            }
        }

        SectionCard(stringResource(R.string.today_focus)) {
            val focus = state.focus
            if (focus != null) {
                Text(
                    if (focus.course.isNotBlank()) stringResource(R.string.today_focus_course, focus.course)
                    else stringResource(R.string.today_focus_session),
                    style = MaterialTheme.typography.titleMedium
                )
                val elapsed = FocusTimer.elapsedMs(focus, clockNow)
                val left = FocusTimer.remainingMs(focus, clockNow)
                val where = if (left > 0) stringResource(R.string.today_focus_left, FocusTimer.formatClock(left))
                else stringResource(R.string.today_focus_elapsed, FocusTimer.formatClock(elapsed))
                Text(
                    stringResource(R.string.today_focus_clock, FocusTimer.formatClock(elapsed), where),
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = if (focus.runningSince != null) onPauseFocus else onResumeFocus,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            if (focus.runningSince != null) stringResource(R.string.today_pause)
                            else stringResource(R.string.today_resume)
                        )
                    }
                    OutlinedButton(
                        onClick = onFinishFocus,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_finish_log)) }
                }
                TextButton(onClick = onDiscardFocus) { Text(stringResource(R.string.today_discard)) }
            } else {
                Text(
                    stringResource(R.string.today_study_summary, study.todayMinutes, study.goalMinutes, study.streak),
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text(stringResource(R.string.today_course_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    listOf(15, 25, 45).forEach { minutes ->
                        val start = { onStartFocus(minutes, course) }
                        val modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        if (minutes == 25) {
                            Button(onClick = start, modifier = modifier) { Text(stringResource(R.string.today_start_25)) }
                        } else {
                            OutlinedButton(onClick = start, modifier = modifier) {
                                Text(stringResource(R.string.today_start_minutes, minutes))
                            }
                        }
                    }
                }
                TextButton(onClick = { showLog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.today_log_study))
                }
                if (study.weekMinutes > 0 || study.todayMinutes > 0) {
                    Text(
                        stringResource(R.string.today_week_minutes, study.weekMinutes, study.goalPct),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                val courses = study.byCourse.entries
                    .filter { it.key != "No course" }
                    .sortedByDescending { it.value }
                    .take(3)
                if (courses.isNotEmpty()) {
                    val courseParts = ArrayList<String>()
                    for (entry in courses) {
                        courseParts += stringResource(R.string.today_course_minutes, entry.key, entry.value)
                    }
                    Text(
                        courseParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }

        if (due.shown.total > 0) {
            SectionCard(stringResource(R.string.today_due_modules)) {
                val parts = ArrayList<String>()
                if (due.shown.questions > 0) {
                    parts += pluralStringResource(
                        R.plurals.today_questions_count, due.shown.questions, due.shown.questions
                    )
                }
                if (due.shown.cardTotal > 0) {
                    parts += pluralStringResource(
                        R.plurals.today_cards_count, due.shown.cardTotal, due.shown.cardTotal
                    )
                }
                Text(
                    parts.joinToString(" · ") + stringResource(R.string.today_due_or_new) +
                        (if (due.deferred > 0) stringResource(R.string.today_held_by_cap, due.deferred) else ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                for (item in due.items) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            Text(item.meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Text(
                            if (item.isNew) stringResource(R.string.today_new) else stringResource(R.string.today_due),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    if (due.shown.questions > 0) {
                        OutlinedButton(
                            onClick = {
                                onStartIds(
                                    due.all.filter { it.type == TodayDashboard.ItemType.QUESTION }.map { it.id },
                                    "session_today"
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text(stringResource(R.string.today_practice_count, due.shown.questions)) }
                    }
                    if (due.shown.cardTotal > 0) {
                        OutlinedButton(
                            onClick = {
                                onReviewCards(due.all.filter { it.type != TodayDashboard.ItemType.QUESTION }.map { it.id })
                            },
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text(stringResource(R.string.today_review_count, due.shown.cardTotal)) }
                    }
                }
                if (due.shown.questions > 0 && due.shown.cardTotal > 0) {
                    Button(
                        onClick = onMixedReview,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_start_mixed)) }
                }
                TextButton(onClick = { showQueue = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.today_open_queue))
                }
            }
        }

        if (cards.enabled) {
            SectionCard(stringResource(R.string.today_flashcards)) {
                Text(
                    stringResource(if (cards.dueOrNew > 0) R.string.today_ready else R.string.today_caught_up),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    if (cards.dueOrNew > 0) {
                        pluralStringResource(R.plurals.today_cards_due, cards.dueOrNew, cards.dueOrNew)
                    } else {
                        pluralStringResource(R.plurals.today_cards_total, cards.total, cards.total)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.today_flashcards_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (pendingGrades.isNotEmpty()) {
                    Text(
                        pluralStringResource(
                            R.plurals.today_pending_grades,
                            pendingGrades.size,
                            pendingGrades.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Text(
                    stringResource(R.string.today_pending_ai_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(
                        onClick = onFlashcards,
                        modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            if (cards.dueOrNew > 0) stringResource(R.string.today_review_flashcards)
                            else stringResource(R.string.today_open_flashcards)
                        )
                    }
                    if (cards.dueOrNew > 0) {
                        OutlinedButton(
                            onClick = onNewCard,
                            modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                        ) { Text(stringResource(R.string.today_new_flashcard)) }
                    }
                }
            }
        }

        if (nextExam != null) {
            SectionCard(stringResource(R.string.today_next_up)) {
                Text(
                    stringResource(R.string.today_next_exam),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(nextExam.course, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (nextExam.daysLeft == 0) stringResource(R.string.today_exam_day_today, nextExam.examDay)
                    else pluralStringResource(
                        R.plurals.today_exam_day_in,
                        nextExam.daysLeft,
                        nextExam.examDay,
                        nextExam.daysLeft
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (nextExam.resourceTitle.isNotBlank()) {
                    Text(
                        stringResource(R.string.today_saved_resource, nextExam.resourceTitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    TextButton(onClick = {
                        if (nextExam.resourceUrl.isNotBlank()) uriHandler.openUri(nextExam.resourceUrl)
                    }) { Text(stringResource(R.string.today_open_resource)) }
                }
                TodayDashboard.ExamResources
                    .forExam(examResources, nextExam.course, nextExam.examDay)
                    .forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                item.title,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            if (item.url.isNotBlank()) {
                                TextButton(onClick = { uriHandler.openUri(item.url) }) {
                                    Text(stringResource(R.string.today_open_resource))
                                }
                            }
                        }
                    }
                TextButton(onClick = { attachTarget = nextExam.course to nextExam.examDay }) {
                    Text(stringResource(R.string.today_attach_resource))
                }
            }
        }

        if (moreExams.isNotEmpty() || frq.due.isNotEmpty()) {
            SectionCard(stringResource(R.string.today_exam_carousel)) {
                moreExams.forEach { exam ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(exam.course, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (exam.daysLeft == 0) stringResource(R.string.today_exam_day_today, exam.examDay)
                                else pluralStringResource(
                                    R.plurals.today_exam_day_in,
                                    exam.daysLeft,
                                    exam.examDay,
                                    exam.daysLeft
                                ),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (exam.resourceUrl.isNotBlank()) {
                            TextButton(onClick = { uriHandler.openUri(exam.resourceUrl) }) {
                                Text(stringResource(R.string.today_open_resource))
                            }
                        }
                    }
                    TodayDashboard.ExamResources
                        .forExam(examResources, exam.course, exam.examDay)
                        .forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.title,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                if (item.url.isNotBlank()) {
                                    TextButton(onClick = { uriHandler.openUri(item.url) }) {
                                        Text(stringResource(R.string.today_open_resource))
                                    }
                                }
                            }
                        }
                    TextButton(onClick = { attachTarget = exam.course to exam.examDay }) {
                        Text(stringResource(R.string.today_attach_resource))
                    }
                }
                frq.due.firstOrNull()?.let { entry ->
                    Text(
                        stringResource(R.string.today_frq_next, entry.title),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        entry.course.ifBlank { Frq.META },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Button(
                        onClick = onOpenFrq,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.today_frq_start)) }
                }
            }
        }

        if (overall.total > 0) {
            SectionCard(stringResource(R.string.today_at_a_glance)) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile(stringResource(R.string.today_due), overall.due.toString())
                    StatTile(stringResource(R.string.today_new), overall.newCount.toString())
                    StatTile(stringResource(R.string.today_questions), overall.total.toString())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.today_readiness), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.today_percent, overall.readiness), style = MaterialTheme.typography.titleMedium)
                }
                LinearProgressIndicator(
                    progress = { overall.readiness / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    overall.accuracy?.let {
                        stringResource(R.string.today_accuracy, (it * 100).roundToInt(), overall.attempts)
                    } ?: stringResource(R.string.today_no_attempts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                if (overall.heldByCap > 0) {
                    Text(
                        stringResource(R.string.today_held_back, overall.heldByCap),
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
            ) { Text(stringResource(R.string.today_start_five)) }
            OutlinedButton(
                onClick = { onStart(SessionMode.SMART, 10, null, null) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.today_start_smart)) }
            if (overall.due > 0) {
                OutlinedButton(
                    onClick = { onStart(SessionMode.DUE, 50, null, null) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.today_review_due_only, overall.due)) }
            }
            OutlinedButton(
                onClick = onTimedTest,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.today_timed_test)) }
            TextButton(onClick = onFilters, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.today_filters))
            }
            TextButton(onClick = onReview, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.today_review_schedule))
            }
            TextButton(onClick = onPomodoro, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.today_pomodoro))
            }
            TextButton(onClick = onWhatsNew, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.today_whats_new))
            }
        }

        state.weakest?.let { weakest ->
            SectionCard(stringResource(R.string.today_weak_spot)) {
                Text(
                    stringResource(
                        R.string.today_weak_line,
                        weakest.skill,
                        (weakest.accuracy * 100).roundToInt(),
                        weakest.attempts
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedButton(
                    onClick = { onStart(SessionMode.WEAK, 10, null, weakest.skill) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.today_practice_weakest)) }
            }
        }

        TextButton(onClick = { showReadings = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.today_reading_plans_count, state.readingPlans.size))
        }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.today_import_more))
        }
        Spacer(Modifier.padding(bottom = McqSpacing.s8))
    }

    if (showQueue) {
        DueQueueDialog(
            state = state,
            onClose = { showQueue = false },
            onStartIds = { ids ->
                showQueue = false
                onStartIds(ids, "session_due_queue")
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
    attachTarget?.let { (targetCourse, targetDay) ->
        AttachExamResourceDialog(
            course = targetCourse,
            examDay = targetDay,
            attached = TodayDashboard.ExamResources.forExam(examResources, targetCourse, targetDay),
            suggestions = TodayDashboard.ExamResources.suggestions(examResources, targetCourse, targetDay),
            onAttach = { title, url ->
                onAttachExamResource(targetCourse, targetDay, title, url)
                attachTarget = null
            },
            onRemove = { url -> onRemoveExamResource(targetCourse, targetDay, url) },
            onClose = { attachTarget = null }
        )
    }
}

/**
 * Attaches one resource to a dated exam. The official AP link stays on the card
 * whether or not anything is attached here, so this only adds to it.
 */
@Composable
private fun AttachExamResourceDialog(
    course: String,
    examDay: String,
    attached: List<TodayDashboard.ExamResource>,
    suggestions: List<TodayDashboard.ExamResource>,
    onAttach: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    onClose: () -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.today_attach_resource)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(course, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.today_attach_hint, examDay),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (attached.isNotEmpty()) {
                    attached.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { onRemove(item.url) }) {
                                Text(stringResource(R.string.today_remove_resource))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.today_attach_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.today_attach_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (suggestions.isNotEmpty()) {
                    Text(
                        stringResource(R.string.today_attach_existing),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    suggestions.take(4).forEach { item ->
                        TextButton(onClick = { title = item.title; url = item.url }) {
                            Text(item.title)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAttach(title, url) },
                enabled = title.isNotBlank() || url.isNotBlank()
            ) { Text(stringResource(R.string.today_attach_save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.today_attach_cancel)) }
        }
    )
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
    SectionCard(stringResource(R.string.today_starter_title)) {
        Text(
            stringResource(R.string.today_starter_body),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            (if (picked) "\u2713 " else "") + stringResource(R.string.today_starter_step1),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            stringResource(R.string.today_starter_step1_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Button(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text(stringResource(R.string.today_import_file))
        }
        Text(
            (if (generated) "\u2713 " else "") + stringResource(R.string.today_starter_step2),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            stringResource(R.string.today_starter_step2_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(R.string.today_starter_step2_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            (if (reviewedDone) "\u2713 " else "") + stringResource(R.string.today_starter_step3),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            if (reviewedDone) stringResource(R.string.today_starter_done, reviewed)
            else stringResource(R.string.today_starter_progress, minOf(reviewed, 5)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Button(onClick = onFlashcards, modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)) {
            Text(stringResource(R.string.today_open_flashcards))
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
        title = { Text(stringResource(R.string.today_due_modules)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    stringResource(
                        R.string.today_queue_summary,
                        queue.shown.total,
                        queue.shown.questions,
                        queue.shown.cardTotal
                    ) + (if (queue.deferred > 0) stringResource(R.string.today_queue_held, queue.deferred) else ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (queue.items.isEmpty()) {
                    Text(
                        stringResource(R.string.today_queue_empty),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                for (item in queue.items) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            Text(item.meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            Text(
                                if (item.isNew) stringResource(R.string.today_new)
                                else if (item.dueDate.isNotBlank()) stringResource(R.string.today_due_date, item.dueDate)
                                else stringResource(R.string.today_due),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        TextButton(onClick = {
                            if (item.type == TodayDashboard.ItemType.QUESTION) onStartIds(listOf(item.id))
                            else onReviewCards(listOf(item.id))
                        }) {
                            Text(
                                if (item.type == TodayDashboard.ItemType.QUESTION) stringResource(R.string.today_practice)
                                else stringResource(R.string.today_review)
                            )
                        }
                    }
                }
                if (queue.shown.questions > 0 && queue.shown.cardTotal > 0) {
                    Text(
                        stringResource(R.string.today_queue_mixed_note),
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
                    }) { Text(stringResource(R.string.today_practice_questions)) }
                }
                if (queue.shown.cardTotal > 0) {
                    TextButton(onClick = {
                        onReviewCards(queue.all.filter { it.type != TodayDashboard.ItemType.QUESTION }.map { it.id })
                    }) { Text(stringResource(R.string.today_review_cards)) }
                }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.today_close)) } }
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
    val pagesError = stringResource(R.string.today_pages_error)
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.today_reading_plans)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (rows.isEmpty()) {
                    Text(stringResource(R.string.today_readings_empty), style = MaterialTheme.typography.bodyMedium)
                }
                for (row in rows) {
                    Text(row.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            R.string.today_reading_progress,
                            row.read,
                            row.pages,
                            ReadingPlan.statusLabel(row.status)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                        TextButton(onClick = {
                            progressFor = row.id
                            progress = row.read.toString()
                        }) { Text(stringResource(R.string.today_update_progress)) }
                        TextButton(onClick = { onDelete(row.id) }) { Text(stringResource(R.string.today_delete)) }
                    }
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    TextButton(onClick = onClearNotice) { Text(stringResource(R.string.today_dismiss_message)) }
                }
                if (progressFor != null) {
                    OutlinedTextField(
                        value = progress,
                        onValueChange = { progress = it; error = "" },
                        label = { Text(stringResource(R.string.today_pages_read)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        val pages = progress.trim().toIntOrNull()
                        if (pages == null || pages < 0) error = pagesError
                        else {
                            onUpdate(progressFor!!, pages)
                            progressFor = null
                        }
                    }) { Text(stringResource(R.string.today_save_progress)) }
                }
                Text(stringResource(R.string.today_new_plan), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it; error = "" },
                    label = { Text(stringResource(R.string.today_plan_block)) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.today_plan_block_help),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
                Button(onClick = {
                    onAdd(source) { ok, message -> if (!ok) error = message }
                }) { Text(stringResource(R.string.today_add_plan)) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.today_close)) } }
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
    val dateError = stringResource(R.string.today_date_error)
    val minutesError = stringResource(R.string.today_minutes_error)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.today_log_study)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    stringResource(R.string.today_log_body),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it; error = null },
                    label = { Text(stringResource(R.string.today_date)) },
                    supportingText = { Text(stringResource(R.string.today_date_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it; error = null },
                    label = { Text(stringResource(R.string.today_minutes)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text(stringResource(R.string.today_course_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.today_note_optional)) },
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
                    parsedDate == null -> error = dateError
                    parsedMinutes == null || parsedMinutes <= 0 -> error = minutesError
                    else -> {
                        onSave(date.trim(), parsedMinutes.coerceIn(1, StudyLog.MAX_MINUTES), course, note)
                        onDismiss()
                    }
                }
            }) { Text(stringResource(R.string.today_save_time)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.today_cancel)) } }
    )
}

/**
 * The class calendar from `study-plan.js`: the next class, the term overview and
 * the way in to edit the term, because Android has no school feed to read one from.
 */
@Composable
private fun ClassCalendarCard(
    settings: ClassCalendar.Settings,
    today: String,
    onEdit: () -> Unit
) {
    val overview = ClassCalendar.overview(settings, today)
    SectionCard(stringResource(R.string.today_class_calendar)) {
        when {
            overview.total == 0 && !settings.enabled ->
                Text(stringResource(R.string.today_class_empty), style = MaterialTheme.typography.bodyMedium)
            overview.total == 0 ->
                Text(stringResource(R.string.today_class_no_sessions), style = MaterialTheme.typography.bodyMedium)
            !settings.enabled ->
                Text(stringResource(R.string.today_class_off), style = MaterialTheme.typography.bodyMedium)
            else -> {
                val next = overview.next
                if (next == null) {
                    Text(stringResource(R.string.today_class_over), style = MaterialTheme.typography.titleMedium)
                } else if (next.course.isBlank()) {
                    Text(
                        stringResource(R.string.today_class_next, classDayLabel(next.date)),
                        style = MaterialTheme.typography.titleMedium
                    )
                } else {
                    Text(
                        stringResource(R.string.today_class_next_course, next.course, classDayLabel(next.date)),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    stringResource(R.string.today_class_overview, overview.total, overview.remaining, overview.weeksLeft),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (overview.holidayCount > 0) {
                    Text(
                        pluralStringResource(R.plurals.today_class_holidays, overview.holidayCount, overview.holidayCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
        TextButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.today_class_edit))
        }
    }
}

@Composable
private fun ClassCalendarDialog(
    initial: ClassCalendar.Settings,
    onDismiss: () -> Unit,
    onSave: (ClassCalendar.Settings) -> Unit
) {
    var enabled by remember { mutableStateOf(initial.enabled) }
    var course by remember { mutableStateOf(initial.course) }
    var start by remember { mutableStateOf(initial.termStart) }
    var end by remember { mutableStateOf(initial.termEnd) }
    var days by remember { mutableStateOf(initial.days.toSet()) }
    var minutes by remember { mutableStateOf(initial.minutes.toString()) }
    var holidays by remember { mutableStateOf(ClassCalendar.encodeHolidays(initial.holidays)) }
    val parsedStart = ClassCalendar.parse(start)
    val parsedEnd = ClassCalendar.parse(end)
    val badTerm = parsedStart != null && parsedEnd != null && parsedEnd.isBefore(parsedStart)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.today_class_calendar)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.today_class_show), modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text(stringResource(R.string.today_class_course)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    label = { Text(stringResource(R.string.today_class_start)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    label = { Text(stringResource(R.string.today_class_end)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.today_class_days), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                ) {
                    DayOfWeek.entries.forEach { day ->
                        val name = day.name
                        FilterChip(
                            selected = name in days,
                            onClick = { days = if (name in days) days - name else days + name },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) }
                        )
                    }
                }
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it },
                    label = { Text(stringResource(R.string.today_class_minutes)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = holidays,
                    onValueChange = { holidays = it },
                    label = { Text(stringResource(R.string.today_class_holidays_field)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (badTerm) {
                    Text(
                        stringResource(R.string.today_class_bad_term),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !badTerm,
                onClick = {
                    onSave(
                        ClassCalendar.Settings(
                            enabled = enabled,
                            course = course.trim(),
                            termStart = start.trim(),
                            termEnd = end.trim(),
                            days = days.sortedBy { ClassCalendar.parseDay(it)?.value ?: 8 },
                            minutes = minutes.toIntOrNull() ?: initial.minutes,
                            holidays = ClassCalendar.parseHolidays(holidays)
                        )
                    )
                }
            ) { Text(stringResource(R.string.today_class_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.today_class_cancel)) }
        }
    )
}

private fun classDayLabel(date: String): String = runCatching {
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
}.getOrDefault(date)
