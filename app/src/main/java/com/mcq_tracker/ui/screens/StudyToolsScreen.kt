package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.domain.StudyWorkspace.StudyGoal
import com.mcq_tracker.ui.StudyToolTab
import com.mcq_tracker.ui.StudyToolsUi
import com.mcq_tracker.ui.StudyToolsViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate

/** `study-tools-view.js`: Overview, Goals, Lectures and Cornell notes. */
@Composable
fun StudyToolsScreen(
    vm: StudyToolsViewModel,
    onBack: () -> Unit,
    onGeneratePractice: (String) -> Unit = {}
) {
    val ui by vm.state.collectAsState()
    Column(Modifier.fillMaxSize().padding(McqSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.study_tools_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    stringResource(R.string.study_tools_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.study_tools_back)) }
        }
        TabRow(selectedTabIndex = StudyToolTab.entries.indexOf(ui.tab)) {
            StudyToolTab.entries.forEach { tab ->
                Tab(
                    selected = ui.tab == tab,
                    onClick = { vm.selectTab(tab) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(tabTitle(tab)) }
                )
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = McqSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            if (ui.message.isNotEmpty()) {
                Text(
                    studyToolsMessage(ui),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            when (ui.tab) {
                StudyToolTab.OVERVIEW -> Overview(ui.workspace) { vm.selectTab(it) }
                StudyToolTab.GOALS -> Goals(ui.workspace, vm)
                StudyToolTab.LECTURES -> Lectures(ui.workspace, ui.issues, vm, onGeneratePractice)
                StudyToolTab.CORNELL -> CornellNotes(ui.workspace, vm)
            }
        }
    }
}

@Composable
private fun Overview(workspace: StudyWorkspace.State, openTab: (StudyToolTab) -> Unit) {
    val summary = StudyWorkspace.goalSummary(workspace.goals)
    val next = StudyWorkspace.nextLecture(workspace.lectures, LocalDate.now().toString())
    SectionCard(stringResource(R.string.study_tools_glance)) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.study_tools_open_goals_tile), summary.open.toString())
            StatTile(stringResource(R.string.study_tools_lectures_tile), workspace.lectures.size.toString())
            StatTile(stringResource(R.string.study_tools_cornell_tile), stringResource(R.string.study_tools_ready))
        }
    }
    SectionCard(stringResource(R.string.study_tools_goals_card)) {
        if (summary.next != null) {
            Text(summary.next.title, style = MaterialTheme.typography.titleMedium)
            Text(
                goalMeta(
                    summary.next.course,
                    StudyWorkspace.formatStudyMinutes(summary.next.minutes),
                    StudyWorkspace.formatStudyMinutes(summary.next.targetMinutes),
                    summary.next.due
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            LinearProgressIndicator(
                progress = { StudyWorkspace.goalPercent(summary.next) / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        } else {
            Text(
                stringResource(R.string.study_tools_no_open_goals),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        TextButton(onClick = { openTab(StudyToolTab.GOALS) }) {
            Text(
                if (summary.next != null) stringResource(R.string.study_tools_open_goals_action)
                else stringResource(R.string.study_tools_set_goal_action)
            )
        }
    }
    SectionCard(stringResource(R.string.study_tools_next_lecture_card)) {
        if (next != null) {
            Text(next.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${next.course} · ${dateLabel(next.date)}" + (if (next.topics.isNotEmpty()) " · ${next.topics}" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                stringResource(R.string.study_tools_no_lecture),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        TextButton(onClick = { openTab(StudyToolTab.LECTURES) }) {
            Text(stringResource(R.string.study_tools_open_lecture_log))
        }
    }
    SectionCard(stringResource(R.string.study_tools_cornell_card)) {
        Text(
            stringResource(R.string.study_tools_cornell_body),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            stringResource(R.string.study_tools_cornell_local),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        TextButton(onClick = { openTab(StudyToolTab.CORNELL) }) {
            Text(stringResource(R.string.study_tools_create_cornell))
        }
    }
    SectionCard(stringResource(R.string.study_tools_how)) {
        Text(
            stringResource(
                R.string.study_tools_step_line,
                "1",
                stringResource(R.string.study_tools_step_1_title)
            ),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            stringResource(R.string.study_tools_step_1_copy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(
                R.string.study_tools_step_line,
                "2",
                stringResource(R.string.study_tools_step_2_title)
            ),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            stringResource(R.string.study_tools_step_2_copy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(
                R.string.study_tools_step_line,
                "3",
                stringResource(R.string.study_tools_step_3_title)
            ),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            stringResource(R.string.study_tools_step_3_copy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun Goals(workspace: StudyWorkspace.State, vm: StudyToolsViewModel) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("60") }
    var due by remember { mutableStateOf("") }
    val today = LocalDate.now().toString()
    val hasExam = workspace.plans.any { it.course.isNotBlank() && it.examDate >= today }

    SectionCard(stringResource(R.string.study_tools_add_goal_card)) {
        Field(
            stringResource(R.string.study_tools_goal_label),
            title,
            { title = it },
            stringResource(R.string.study_tools_goal_hint)
        )
        Field(
            stringResource(R.string.study_tools_course_label),
            course,
            { course = it },
            stringResource(R.string.study_tools_course_hint)
        )
        Field(
            stringResource(R.string.study_tools_target_label),
            target,
            { target = it },
            stringResource(R.string.study_tools_target_hint),
            numeric = true
        )
        Field(
            stringResource(R.string.study_tools_due_label),
            due,
            { due = it },
            stringResource(R.string.study_tools_due_hint)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = { if (vm.addGoal(title, course, target, due)) { title = ""; course = ""; target = "60"; due = "" } },
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.study_tools_add_goal)) }
            if (hasExam) {
                TextButton(onClick = { vm.addExamGoal(today) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text(stringResource(R.string.study_tools_use_next_exam))
                }
            }
        }
    }

    val summary = StudyWorkspace.goalSummary(workspace.goals)
    val sorted = workspace.goals.sortedWith(
        compareBy<StudyGoal> { it.done }.thenBy { it.due.ifEmpty { "9999" } }
    )
    SectionCard(stringResource(R.string.study_tools_goals_list)) {
        if (sorted.isEmpty()) {
            Text(
                stringResource(R.string.study_tools_no_goals),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Text(
            stringResource(
                R.string.study_tools_goals_summary,
                summary.open,
                summary.done,
                StudyWorkspace.formatStudyMinutes(summary.minutes),
                StudyWorkspace.formatStudyMinutes(summary.target)
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        sorted.forEach { goal ->
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                Text(goal.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    goalMeta(
                        goal.course,
                        StudyWorkspace.formatStudyMinutes(goal.minutes),
                        StudyWorkspace.formatStudyMinutes(goal.targetMinutes),
                        goal.due
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                LinearProgressIndicator(
                    progress = { StudyWorkspace.goalPercent(goal) / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    if (!goal.done) {
                        TextButton(onClick = { vm.addGoalProgress(goal.id, 15) }) { Text("+15m") }
                        TextButton(onClick = { vm.addGoalProgress(goal.id, 30) }) { Text("+30m") }
                        TextButton(onClick = { vm.setGoalDone(goal.id, true) }) {
                            Text(stringResource(R.string.study_tools_done))
                        }
                    } else {
                        TextButton(onClick = { vm.setGoalDone(goal.id, false) }) {
                            Text(stringResource(R.string.study_tools_reopen))
                        }
                    }
                    TextButton(onClick = { vm.deleteGoal(goal.id) }) {
                        Text(stringResource(R.string.study_tools_delete))
                    }
                }
            }
        }
    }
}

@Composable
private fun Lectures(
    workspace: StudyWorkspace.State,
    issues: List<String>,
    vm: StudyToolsViewModel,
    onGeneratePractice: (String) -> Unit
) {
    val today = LocalDate.now().toString()
    var course by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var title by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf("") }
    var notePath by remember { mutableStateOf("") }
    var bulk by remember { mutableStateOf("") }
    val context = LocalContext.current

    SectionCard(stringResource(R.string.study_tools_log_lecture)) {
        Field(
            stringResource(R.string.study_tools_course_label),
            course,
            { course = it },
            stringResource(R.string.study_tools_course_hint)
        )
        Field(stringResource(R.string.study_tools_date_label), date, { date = it }, today)
        Field(
            stringResource(R.string.study_tools_lecture_label),
            title,
            { title = it },
            stringResource(R.string.study_tools_lecture_hint)
        )
        Field(
            stringResource(R.string.study_tools_topics_label),
            topics,
            { topics = it },
            stringResource(R.string.study_tools_topics_hint)
        )
        Field(
            stringResource(R.string.study_tools_note_path_label),
            notePath,
            { notePath = it },
            stringResource(R.string.study_tools_note_path_hint)
        )
        Button(
            onClick = {
                if (vm.addLecture(course, date, title, topics, notePath)) {
                    course = ""; title = ""; topics = ""; notePath = ""; date = today
                }
            },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_tools_add_lecture)) }
    }

    SectionCard(stringResource(R.string.study_tools_bulk_add)) {
        Text(
            stringResource(R.string.study_tools_bulk_rule),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            bulk,
            { bulk = it },
            label = { Text(stringResource(R.string.study_tools_pasted)) },
            placeholder = { Text(stringResource(R.string.study_tools_pasted_hint)) },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addBulkLectures(bulk); bulk = "" },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_tools_add_pasted)) }
        if (issues.isNotEmpty()) {
            issues.take(8).forEach { issue ->
                Text(issue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            if (issues.size > 8) {
                val hidden = issues.size - 8
                Text(
                    pluralStringResource(R.plurals.study_tools_more_lines, hidden, hidden),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    val sorted = workspace.lectures.sortedWith(
        compareByDescending<StudyWorkspace.Lecture> { it.date }.thenByDescending { it.createdAt }
    )
    SectionCard(stringResource(R.string.study_tools_lecture_log)) {
        if (sorted.isEmpty()) {
            Text(
                stringResource(R.string.study_tools_no_lectures),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        sorted.forEach { lecture ->
            Text(lecture.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${lecture.course} · ${dateLabel(lecture.date)}" +
                    (if (lecture.topics.isNotEmpty()) " · ${lecture.topics}" else "") +
                    " · " + if (lecture.processed) stringResource(R.string.study_tools_compiled)
                    else stringResource(R.string.study_tools_not_compiled),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row {
                if (lecture.notePath.isNotBlank()) {
                    if (lecture.topicList.isEmpty()) {
                        Text(
                            stringResource(R.string.study_tools_generate_empty),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else {
                        TextButton(onClick = {
                            onGeneratePractice(lecturePracticeText(context, lecture))
                        }) {
                            Text(stringResource(R.string.study_tools_generate_practice))
                        }
                    }
                }
                TextButton(onClick = { vm.deleteLecture(lecture.id) }) {
                    Text(stringResource(R.string.study_tools_delete))
                }
            }
        }
    }
}

@Composable
private fun CornellNotes(workspace: StudyWorkspace.State, vm: StudyToolsViewModel) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var recallText by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf<StudyWorkspace.CornellNote?>(null) }
    var saveStatus by remember { mutableStateOf("") }
    var recallNoteId by remember { mutableStateOf("") }
    var recallIndex by remember { mutableStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val note = saving
        saving = null
        if (uri == null || note == null) return@rememberLauncherForActivityResult
        saveStatus = runCatching {
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("no stream")
            stream.use { it.write(note.source.toByteArray(Charsets.UTF_8)) }
            context.getString(R.string.study_tools_saved_file)
        }.getOrElse { context.getString(R.string.study_tools_save_failed) }
    }

    SectionCard(stringResource(R.string.study_tools_create_cornell_card)) {
        Field(
            stringResource(R.string.study_tools_title_label),
            title,
            { title = it },
            stringResource(R.string.study_tools_title_hint)
        )
        Field(
            stringResource(R.string.study_tools_course_label),
            course,
            { course = it },
            stringResource(R.string.study_tools_course_hint)
        )
        OutlinedTextField(
            recallText,
            { recallText = it },
            label = { Text(stringResource(R.string.study_tools_recall_label)) },
            placeholder = { Text(stringResource(R.string.study_tools_recall_hint)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                if (vm.createCornellNote(title, course, Cornell.parseRecallLines(recallText))) {
                    title = ""
                    course = ""
                    recallText = ""
                }
            },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_tools_create_note)) }
        Text(
            stringResource(R.string.study_tools_cornell_vault_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (saveStatus.isNotEmpty()) {
            Text(
                saveStatus,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    SectionCard(stringResource(R.string.study_tools_block_format)) {
        Text(
            stringResource(R.string.study_tools_block_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            Cornell.template("Cellular respiration", "Biology"),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        )
    }

    val notes = workspace.cornellNotes.sortedByDescending { it.createdAt }.take(5)
    if (notes.isNotEmpty()) {
        SectionCard(stringResource(R.string.study_tools_local_notes)) {
            notes.forEach { note ->
                Text(note.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    (if (note.course.isNotEmpty()) "${note.course} · " else "") +
                        stringResource(R.string.study_tools_local_markdown),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Row {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(note.source)) }) {
                        Text(stringResource(R.string.study_tools_copy_note))
                    }
                    TextButton(onClick = {
                        saving = note
                        saver.launch("${note.title.take(60)}.md")
                    }) {
                        Text(stringResource(R.string.study_tools_save_note_file))
                    }
                    TextButton(onClick = {
                        recallNoteId = note.id
                        recallIndex = 0
                        revealed = false
                    }) {
                        Text(stringResource(R.string.study_tools_read_back))
                    }
                }
            }
        }
    }

    val recallNote = notes.firstOrNull { it.id == recallNoteId }
    if (recallNote != null) {
        val parsed = Cornell.parseRecall(recallNote.source)
        SectionCard(stringResource(R.string.study_tools_read_back)) {
            val items = parsed.items
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.study_tools_recall_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            } else {
                val index = recallIndex.coerceIn(0, items.size - 1)
                val item = items[index]
                val grades = StudyWorkspace.recallFor(workspace, recallNote.id)
                Text(
                    stringResource(R.string.study_tools_recall_title, index + 1, items.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(item.question, style = MaterialTheme.typography.titleMedium)
                if (revealed) {
                    Text(item.answer, style = MaterialTheme.typography.bodyMedium)
                }
                val advance = {
                    if (index + 1 < items.size) {
                        recallIndex = index + 1
                        revealed = false
                    } else {
                        recallNoteId = ""
                    }
                }
                Row {
                    if (!revealed) {
                        TextButton(onClick = { revealed = true }) {
                            Text(stringResource(R.string.study_tools_show_answer))
                        }
                    } else {
                        TextButton(onClick = {
                            vm.recordRecall(recallNote.id, index, "again")
                            advance()
                        }) { Text(stringResource(R.string.study_tools_grade_again)) }
                        TextButton(onClick = {
                            vm.recordRecall(recallNote.id, index, "good")
                            advance()
                        }) { Text(stringResource(R.string.study_tools_grade_good)) }
                    }
                    TextButton(onClick = { recallNoteId = "" }) {
                        Text(stringResource(R.string.study_tools_recall_close))
                    }
                }
                if (grades.size >= items.size) {
                    Text(
                        stringResource(R.string.study_tools_recall_done, items.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (parsed.issues.isNotEmpty()) {
                Text(
                    pluralStringResource(
                        R.plurals.study_tools_recall_issues,
                        parsed.issues.size,
                        parsed.issues.size
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** The lecture's topics as Quick add text, so the existing import path makes the questions. */
private fun lecturePracticeText(context: android.content.Context, lecture: StudyWorkspace.Lecture): String {
    val items = lecture.topicList.map { topic ->
        Cornell.RecallItem(context.getString(R.string.study_tools_lecture_question, topic), topic)
    }
    return Cornell.practiceText(items, lecture.course, lecture.title)
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    numeric: Boolean = false
) {
    OutlinedTextField(
        value,
        onChange,
        label = { Text(label) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder) },
        singleLine = true,
        keyboardOptions = if (numeric) {
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
            )
        } else androidx.compose.foundation.text.KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun tabTitle(tab: StudyToolTab): String = when (tab) {
    StudyToolTab.OVERVIEW -> stringResource(R.string.study_tools_tab_overview)
    StudyToolTab.GOALS -> stringResource(R.string.study_tools_tab_goals)
    StudyToolTab.LECTURES -> stringResource(R.string.study_tools_tab_lectures)
    StudyToolTab.CORNELL -> stringResource(R.string.study_tools_tab_cornell)
}

@Composable
private fun goalMeta(course: String, minutes: String, target: String, due: String): String {
    val base = stringResource(R.string.study_tools_goal_line, minutes, target)
    val withCourse = if (course.isNotEmpty()) "$course · $base" else base
    return if (due.isNotEmpty()) {
        withCourse + " · " + stringResource(R.string.study_tools_due, dateLabel(due))
    } else {
        withCourse
    }
}

private val DATE_FORMAT = java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.getDefault())

internal fun dateLabel(value: String): String {
    val date = runCatching { LocalDate.parse(value) }.getOrNull() ?: return value
    return date.format(DATE_FORMAT)
}

/**
 * The view model keeps the English sentence on the stored value, so the screen
 * swaps in the table's sentence for each known code and falls back otherwise.
 */
@Composable
private fun studyToolsMessage(ui: StudyToolsUi): String = when (ui.messageCode) {
    "goal_name" -> stringResource(R.string.study_tools_msg_goal_name)
    "goal_dup" -> stringResource(R.string.study_tools_msg_goal_dup)
    "goal_added" -> stringResource(R.string.study_tools_msg_goal_added)
    "no_plan" -> stringResource(R.string.study_tools_msg_no_plan)
    "exam_goal_added" -> stringResource(R.string.study_tools_msg_exam_goal_added)
    "lecture_invalid" -> stringResource(R.string.study_tools_msg_lecture_invalid)
    "lecture_dup" -> stringResource(R.string.study_tools_msg_lecture_dup)
    "lecture_added" -> stringResource(R.string.study_tools_msg_lecture_added)
    "lectures_none" -> stringResource(R.string.study_tools_msg_lectures_none)
    "lectures_added" -> pluralStringResource(
        R.plurals.study_tools_msg_lectures_added,
        ui.messageCount,
        ui.messageCount
    )
    "note_title" -> stringResource(R.string.study_tools_msg_note_title)
    "note_created" -> stringResource(R.string.study_tools_msg_note_created, ui.messageArg)
    "recalled" -> stringResource(R.string.study_tools_msg_recalled)
    "review_again" -> stringResource(R.string.study_tools_msg_review_again)
    else -> ui.message
}
