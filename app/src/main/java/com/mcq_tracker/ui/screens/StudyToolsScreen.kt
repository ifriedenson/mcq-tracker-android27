package com.mcq_tracker.ui.screens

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.domain.StudyWorkspace.StudyGoal
import com.mcq_tracker.ui.StudyToolTab
import com.mcq_tracker.ui.StudyToolsViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate

/** `study-tools-view.js`: Overview, Goals, Lectures and Cornell notes. */
@Composable
fun StudyToolsScreen(vm: StudyToolsViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    Column(Modifier.fillMaxSize().padding(McqSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.study_tools_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    "Small, local tools that turn notes and lectures into something you can review.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
        TabRow(selectedTabIndex = StudyToolTab.entries.indexOf(ui.tab)) {
            StudyToolTab.entries.forEach { tab ->
                Tab(
                    selected = ui.tab == tab,
                    onClick = { vm.selectTab(tab) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(tab.label) }
                )
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = McqSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            if (ui.message.isNotEmpty()) {
                Text(ui.message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            when (ui.tab) {
                StudyToolTab.OVERVIEW -> Overview(ui.workspace) { vm.selectTab(it) }
                StudyToolTab.GOALS -> Goals(ui.workspace, vm)
                StudyToolTab.LECTURES -> Lectures(ui.workspace, ui.issues, vm)
                StudyToolTab.CORNELL -> CornellNotes(ui.workspace, vm)
            }
        }
    }
}

@Composable
private fun Overview(workspace: StudyWorkspace.State, openTab: (StudyToolTab) -> Unit) {
    val summary = StudyWorkspace.goalSummary(workspace.goals)
    val next = StudyWorkspace.nextLecture(workspace.lectures, LocalDate.now().toString())
    SectionCard("At a glance") {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("open goals", summary.open.toString())
            StatTile("lectures logged", workspace.lectures.size.toString())
            StatTile("Cornell notes", "Ready")
        }
    }
    SectionCard("Study goals") {
        if (summary.next != null) {
            Text(summary.next.title, style = MaterialTheme.typography.titleMedium)
            Text(
                (if (summary.next.course.isNotEmpty()) "${summary.next.course} · " else "") +
                    "${StudyWorkspace.formatStudyMinutes(summary.next.minutes)} of " +
                    StudyWorkspace.formatStudyMinutes(summary.next.targetMinutes) +
                    (if (summary.next.due.isNotEmpty()) " · due ${dateLabel(summary.next.due)}" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            LinearProgressIndicator(
                progress = { StudyWorkspace.goalPercent(summary.next) / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        } else {
            Text(
                "No open goals yet. Set one to keep a small, concrete target in view.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        TextButton(onClick = { openTab(StudyToolTab.GOALS) }) {
            Text(if (summary.next != null) "Open goals" else "Set a goal")
        }
    }
    SectionCard("Next lecture") {
        if (next != null) {
            Text(next.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${next.course} · ${dateLabel(next.date)}" + (if (next.topics.isNotEmpty()) " · ${next.topics}" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                "No upcoming lecture is logged. Add one after class or paste a whole timetable line.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        TextButton(onClick = { openTab(StudyToolTab.LECTURES) }) { Text("Open lecture log") }
    }
    SectionCard("Cornell notes") {
        Text(
            "Create a cue-first note, then use Recall mode in the block to hide the notes until you answer each cue.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Android has no vault, so the note is saved here as local Markdown you can copy. It is not written into a folder of notes.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        TextButton(onClick = { openTab(StudyToolTab.CORNELL) }) { Text("Create Cornell note") }
    }
    SectionCard("How the tools fit together") {
        listOf(
            Triple("1", "Capture", "Log a lecture after class or set one concrete study goal."),
            Triple("2", "Review", "Use Cornell cues in your notes to test recall instead of rereading."),
            Triple("3", "Continue", "Today surfaces the next lecture and open goal so you know where to start.")
        ).forEach { (number, title, copy) ->
            Text("$number · $title", style = MaterialTheme.typography.titleSmall)
            Text(copy, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        }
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

    SectionCard("Add a study goal") {
        Field("Goal", title, { title = it }, "Finish the biology unit 3 practice set")
        Field("Course", course, { course = it }, "Biology")
        Field("Target minutes", target, { target = it }, "60", numeric = true)
        Field("Due date", due, { due = it }, "YYYY-MM-DD")
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = { if (vm.addGoal(title, course, target, due)) { title = ""; course = ""; target = "60"; due = "" } },
                modifier = Modifier.heightIn(min = McqSpacing.touchMin)
            ) { Text("Add goal") }
            if (hasExam) {
                TextButton(onClick = { vm.addExamGoal(today) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text("Use next exam")
                }
            }
        }
    }

    val summary = StudyWorkspace.goalSummary(workspace.goals)
    val sorted = workspace.goals.sortedWith(
        compareBy<StudyGoal> { it.done }.thenBy { it.due.ifEmpty { "9999" } }
    )
    SectionCard("Goals") {
        if (sorted.isEmpty()) {
            Text(
                "No goals yet. A goal can be one focused study block.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Text(
            "${summary.open} open · ${summary.done} done · " +
                "${StudyWorkspace.formatStudyMinutes(summary.minutes)} of " +
                "${StudyWorkspace.formatStudyMinutes(summary.target)} logged",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        sorted.forEach { goal ->
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                Text(goal.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    (if (goal.course.isNotEmpty()) "${goal.course} · " else "") +
                        "${StudyWorkspace.formatStudyMinutes(goal.minutes)} / " +
                        StudyWorkspace.formatStudyMinutes(goal.targetMinutes) +
                        (if (goal.due.isNotEmpty()) " · due ${dateLabel(goal.due)}" else ""),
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
                        TextButton(onClick = { vm.setGoalDone(goal.id, true) }) { Text("Done") }
                    } else {
                        TextButton(onClick = { vm.setGoalDone(goal.id, false) }) { Text("Reopen") }
                    }
                    TextButton(onClick = { vm.deleteGoal(goal.id) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun Lectures(
    workspace: StudyWorkspace.State,
    issues: List<String>,
    vm: StudyToolsViewModel
) {
    val today = LocalDate.now().toString()
    var course by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var title by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf("") }
    var bulk by remember { mutableStateOf("") }

    SectionCard("Log a lecture") {
        Field("Course", course, { course = it }, "Biology")
        Field("Date", date, { date = it }, today)
        Field("Lecture", title, { title = it }, "Cellular respiration")
        Field("Topics", topics, { topics = it }, "glycolysis, Krebs cycle")
        Button(
            onClick = {
                if (vm.addLecture(course, date, title, topics)) {
                    course = ""; title = ""; topics = ""; date = today
                }
            },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text("Add lecture") }
    }

    SectionCard("Bulk add") {
        Text(
            "One lecture per line: Course | YYYY-MM-DD | Lecture title | Optional topics",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            bulk,
            { bulk = it },
            label = { Text("Pasted lectures") },
            placeholder = { Text("Biology | 2026-11-02 | Cellular respiration | glycolysis, Krebs cycle") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addBulkLectures(bulk); bulk = "" },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text("Add pasted lectures") }
        if (issues.isNotEmpty()) {
            issues.take(8).forEach { issue ->
                Text(issue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            if (issues.size > 8) {
                val hidden = issues.size - 8
                Text(
                    "And $hidden more line${if (hidden == 1) "" else "s"} that ${if (hidden == 1) "was" else "were"} not added.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    val sorted = workspace.lectures.sortedWith(
        compareByDescending<StudyWorkspace.Lecture> { it.date }.thenByDescending { it.createdAt }
    )
    SectionCard("Lecture log") {
        if (sorted.isEmpty()) {
            Text(
                "No lectures logged yet.",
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
                    " · ${if (lecture.processed) "Compiled" else "Not compiled"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row {
                TextButton(onClick = { vm.deleteLecture(lecture.id) }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun CornellNotes(workspace: StudyWorkspace.State, vm: StudyToolsViewModel) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    SectionCard("Create a Cornell note") {
        Field("Title", title, { title = it }, "Cellular respiration")
        Field("Course", course, { course = it }, "Biology")
        Button(
            onClick = { if (vm.createCornellNote(title, course)) { title = ""; course = "" } },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text("Create note") }
        Text(
            "Android has no vault. This keeps the generated Markdown in the local workspace and lets you copy it; it does not create a file or add Recall mode to a note.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    SectionCard("Block format") {
        Text(
            "Write a fenced cornell-note block in any note. Use one Cue: and Note: pair for each idea, an optional Margin: for a key term or aside, then a Summary:.",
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
        SectionCard("Local Cornell notes") {
            notes.forEach { note ->
                Text(note.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    (if (note.course.isNotEmpty()) "${note.course} · " else "") + "Local Markdown",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                TextButton(onClick = { clipboard.setText(AnnotatedString(note.source)) }) { Text("Copy note") }
            }
        }
    }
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

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

internal fun dateLabel(value: String): String {
    val date = runCatching { LocalDate.parse(value) }.getOrNull() ?: return value
    return "${MONTHS[date.monthValue - 1]} ${date.dayOfMonth}"
}
