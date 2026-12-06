package com.mcq_tracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.ui.StudyTab
import com.mcq_tracker.ui.StudyUi
import com.mcq_tracker.ui.StudyViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate

/**
 * The core of the plugin's 21-tab Study workspace: the section picker, the
 * four fully local tabs (Feynman, topic planner, subjects, tasks) and their
 * empty states. Vault-, card-, AI- and audio-backed tabs are not rendered as
 * empty screens; they are a stated boundary in `docs/parity-gaps.md`.
 */
@Composable
fun StudyScreen(state: StudyUi, vm: StudyViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text("Study workspace", style = MaterialTheme.typography.displayLarge)
        Text(
            "Four local sections work without a vault: explain a concept, plan topic passes, track subjects and keep the next study task visible.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        if (state.message.isNotBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(McqSpacing.s12), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
                }
            }
        }
        ScrollableTabRow(selectedTabIndex = state.tab.ordinal, edgePadding = 0.dp) {
            StudyTab.entries.forEach { tab ->
                Tab(
                    selected = state.tab == tab,
                    onClick = { vm.selectTab(tab) },
                    text = { Text(tab.label) }
                )
            }
        }
        when (state.tab) {
            StudyTab.FEYNMAN -> FeynmanSection(state, vm)
            StudyTab.PLANNER -> PlannerSection(state, vm)
            StudyTab.SUBJECTS -> SubjectsSection(state, vm)
            StudyTab.TASKS -> TasksSection(state, vm)
            StudyTab.DEEP_NOTES -> DeepNotesSection(state, vm)
            StudyTab.VOCABULARY -> VocabularySection(state, vm)
        }
    }
}

@Composable
private fun FeynmanSection(state: StudyUi, vm: StudyViewModel) {
    var topic by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    SectionCard("Start a Feynman cycle") {
        Text(
            "Explain a concept in four steps, then score your explanation. Nothing leaves this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(topic, { topic = it }, label = { Text("Concept") }, placeholder = { Text("Cellular respiration") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(course, { course = it }, label = { Text("Course") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                vm.startFeynman(topic, course)
                topic = ""
                course = ""
            },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text("Start cycle") }
    }

    val sessions = StudyWorkspace.savedFeynman(state.workspace.feynman)
    if (sessions.isEmpty()) {
        EmptyState(
            "Start with one concept",
            listOf(
                "Name a concept you can already explain roughly.",
                "Work through the four prompts without looking it up.",
                "Score the explanation and drill the weakest dimension."
            )
        )
        return
    }
    val active = sessions.firstOrNull { it.id == state.activeSessionId } ?: sessions.first()
    val scores = active.scores
    var clarity by remember(active.id, active.completed) { mutableStateOf(if (scores.clarity > 0) scores.clarity else 3) }
    var accuracy by remember(active.id, active.completed) { mutableStateOf(if (scores.accuracy > 0) scores.accuracy else 3) }
    var simplicity by remember(active.id, active.completed) { mutableStateOf(if (scores.simplicity > 0) scores.simplicity else 3) }

    if (active.completed) {
        val average = StudyWorkspace.feynmanAverage(active.scores)
        val weak = StudyWorkspace.feynmanWeakPoints(active.scores)
        SectionCard(active.topic) {
            Text(
                "${active.course.ifBlank { "No course" }} · Complete",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text("Average score: ${formatOne(average)}/5", style = MaterialTheme.typography.titleMedium)
            Text(
                if (weak.isEmpty()) "No weak dimension recorded. Start another cycle for a new concept."
                else "Review: ${weak.joinToString(", ") { StudyWorkspace.SCORE_LABELS[listOf("clarity", "accuracy", "simplicity").indexOf(it)] }}",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(onClick = { vm.reopenFeynman(active.id) }) { Text("Open for editing") }
        }
    } else {
        val step = active.step.coerceIn(0, StudyWorkspace.FEYNMAN_STEPS.lastIndex)
        val key = StudyWorkspace.feynmanStepKey(step)
        var answer by remember(active.id, step) { mutableStateOf(active.answers[key].orEmpty()) }
        SectionCard(active.topic) {
            Text(
                "${active.course.ifBlank { "No course" }} · Step ${step + 1} of ${StudyWorkspace.FEYNMAN_STEPS.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text("Step ${step + 1}: ${StudyWorkspace.FEYNMAN_STEPS[step]}", style = MaterialTheme.typography.titleMedium)
            Text(StudyWorkspace.FEYNMAN_PROMPTS[step], style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            OutlinedTextField(
                answer,
                { answer = it },
                label = { Text("Feynman explanation") },
                placeholder = { Text("Write your explanation in your own words.") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            if (step == StudyWorkspace.FEYNMAN_STEPS.lastIndex) {
                Text("Score this explanation", style = MaterialTheme.typography.titleSmall)
                ScorePicker("Clarity", clarity) { clarity = it }
                ScorePicker("Accuracy", accuracy) { accuracy = it }
                ScorePicker("Simplicity", simplicity) { simplicity = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (step > 0) {
                    OutlinedButton(onClick = { vm.goBackFeynman(active.id, answer) }) { Text("Back") }
                }
                Button(
                    onClick = {
                        vm.advanceFeynman(
                            active.id,
                            answer,
                            StudyWorkspace.scores(clarity, accuracy, simplicity)
                        )
                    },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(if (step == StudyWorkspace.FEYNMAN_STEPS.lastIndex) "Finish and score" else "Next step")
                }
            }
        }
    }

    SectionCard("Saved cycles") {
        sessions.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.topic, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    val average = StudyWorkspace.feynmanAverage(session.scores)
                    Text(
                        "${session.course.ifBlank { "" } + if (session.course.isBlank()) "" else " · "}" +
                            (if (session.completed) "Complete" else "Step ${session.step + 1} of ${StudyWorkspace.FEYNMAN_STEPS.size}") +
                            if (average > 0) " · ${formatOne(average)}/5" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = { vm.openSession(session.id) }) {
                    Text(if (session.id == active.id) "Open" else "Review")
                }
                TextButton(onClick = { vm.deleteFeynman(session.id) }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun ScorePicker(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            for (score in 1..5) {
                FilterChip(
                    selected = value == score,
                    onClick = { onChange(score) },
                    label = { Text("$score") }
                )
            }
        }
    }
}

@Composable
private fun PlannerSection(state: StudyUi, vm: StudyViewModel) {
    var course by remember { mutableStateOf("") }
    var exam by remember { mutableStateOf("") }
    var buffer by remember { mutableStateOf("2") }
    var target by remember { mutableStateOf("3") }
    var topics by remember { mutableStateOf("") }
    val plans = state.workspace.plans.sortedBy { it.examDate.ifEmpty { "9999-12-31" } }
    SectionCard(if (plans.isEmpty()) "New topic plan" else "New topic plan") {
        Text(
            "Plan repeated passes over a course's topics. Buffer days stay free before the exam.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(course, { course = it }, label = { Text("Course") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(exam, { exam = it }, label = { Text("Exam date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(buffer, { buffer = it }, label = { Text("Buffer days") }, modifier = Modifier.weight(1f))
            OutlinedTextField(target, { target = it }, label = { Text("Passes per topic") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
            topics,
            { topics = it },
            label = { Text("Topics (one per line)") },
            placeholder = { Text("Cell structure\nRespiration\nPhotosynthesis") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                vm.createPlan(course, exam, buffer, target, topics)
                course = ""
                exam = ""
                topics = ""
            },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text("Create plan") }
    }

    if (plans.isEmpty()) {
        EmptyState(
            "Turn an exam date into a plan",
            listOf(
                "Set the exam date and keep a buffer before it.",
                "Add one topic per line and choose the number of passes.",
                "Tick off passes as you complete them; the day grid follows."
            )
        )
        return
    }
    val plan = plans.firstOrNull { it.id == state.activePlanId } ?: plans.first()
    val summary = StudyWorkspace.planSummary(plan, LocalDate.now().toString())
    SectionCard(plan.course) {
        Text(
            "${summary.allocation.daysLeft} day${if (summary.allocation.daysLeft == 1L) "" else "s"} left" +
                if (summary.allocation.examDate.isNotEmpty()) " · exam ${summary.allocation.examDate}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            "${summary.progress.passes} of ${summary.progress.target} passes · ${summary.allocation.bufferDays} buffer day${if (summary.allocation.bufferDays == 1) "" else "s"}",
            style = MaterialTheme.typography.titleMedium
        )
        LinearProgressIndicator(
            progress = { summary.progress.percent / 100f },
            modifier = Modifier.fillMaxWidth()
        )
        if (summary.allocation.examDate.isNotEmpty() && summary.progress.percent < 100) {
            Text(
                summary.nextDay?.let { "Next allocation: ${it.date} — ${it.topics.joinToString(", ")}" }
                    ?: "No study day fits before the buffer. Move the exam date or shorten the buffer.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    var newTopic by remember(plan.id) { mutableStateOf("") }
    var newTarget by remember(plan.id) { mutableStateOf(plan.targetPasses.toString()) }
    SectionCard("Add a topic") {
        OutlinedTextField(newTopic, { newTopic = it }, label = { Text("Add topic") }, placeholder = { Text("Krebs cycle") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(newTarget, { newTarget = it }, label = { Text("Target passes") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addTopic(plan.id, newTopic, newTarget)
            newTopic = ""
        }) { Text("Add topic") }
    }

    SectionCard("Topics") {
        if (plan.topics.isEmpty()) {
            Text("No topics yet. Add the first one above.", style = MaterialTheme.typography.bodyMedium)
        }
        plan.topics.forEach { topic ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(topic.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${topic.passes} / ${topic.targetPasses} passes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    LinearProgressIndicator(
                        progress = { if (topic.targetPasses > 0) topic.passes.toFloat() / topic.targetPasses else 0f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (topic.passes < topic.targetPasses) {
                    TextButton(onClick = { vm.addPass(plan.id, topic.id) }) { Text("+1 pass") }
                }
                TextButton(onClick = { vm.removeTopic(plan.id, topic.id) }) { Text("Remove") }
            }
        }
    }

    SectionCard("Day-level allocation") {
        if (summary.allocation.days.isEmpty()) {
            Text("No study days fit before the buffer.", style = MaterialTheme.typography.bodyMedium)
        } else {
            summary.allocation.days.take(14).forEach { day ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
                    Text(day.date, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text(if (day.topics.isEmpty()) "Free" else day.topics.joinToString(", "), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(2f))
                }
            }
            if (summary.allocation.days.size > 14) {
                Text("+${summary.allocation.days.size - 14} more days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text("Switch plan", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                plans.forEach { entry ->
                    FilterChip(
                        selected = entry.id == plan.id,
                        onClick = { vm.openPlan(entry.id) },
                        label = { Text(if (entry.id == plan.id) "${entry.course} (open)" else entry.course) }
                    )
                }
            }
            TextButton(onClick = { vm.deletePlan(plan.id) }) { Text("Delete plan") }
        }
    }
}

@Composable
private fun SubjectsSection(state: StudyUi, vm: StudyViewModel) {
    var name by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("#7c9cf5") }
    SectionCard("Add a subject") {
        OutlinedTextField(name, { name = it }, label = { Text("Subject") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(folder, { folder = it }, label = { Text("Folder") }, placeholder = { Text("Courses/Biology") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(color, { color = it }, label = { Text("Color") }, placeholder = { Text("#7c9cf5") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addSubject(name, folder, color)
            name = ""
            folder = ""
            color = "#7c9cf5"
        }) { Text("Add subject") }
    }

    val subjects = state.workspace.subjects
    if (subjects.isEmpty()) {
        EmptyState(
            "Add the courses you are tracking",
            listOf(
                "Give each subject a name and a folder.",
                "Pick a colour for course chips and dashboards.",
                "Add projects or absences from this tab later."
            )
        )
        return
    }

    var filter by remember { mutableStateOf("") }
    SectionCard("Subjects") {
        OutlinedTextField(filter, { filter = it }, label = { Text("Search subjects") }, modifier = Modifier.fillMaxWidth())
        val rows = StudyWorkspace.subjectRows(state.workspace).filter {
            "${it.subject.name} ${it.subject.folder} ${it.subject.projects.joinToString(" ") { project -> project.title }}"
                .lowercase()
                .contains(filter.lowercase())
        }
        if (rows.isEmpty()) {
            Text("No subject matches that search.", style = MaterialTheme.typography.bodyMedium)
        }
        rows.forEach { row ->
            val subject = row.subject
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(parseColor(subject.color), CircleShape))
                Text(subject.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = McqSpacing.s8))
                TextButton(onClick = { vm.deleteSubject(subject.id) }) { Text("Delete") }
            }
            Text(
                "${row.absences} absence${if (row.absences == 1) "" else "s"} · ${row.openProjects} open project${if (row.openProjects == 1) "" else "s"}" +
                    if (subject.folder.isNotBlank()) " · ${subject.folder}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            row.nextProject?.let {
                Text("Next project: ${it.title} · due ${it.due}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            subject.projects.take(8).forEach { project ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${if (project.done) "✓" else "○"} ${project.title}${if (project.due.isNotBlank()) " · due ${project.due}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { vm.toggleProject(subject.id, project.id) }) {
                        Text(if (project.done) "Reopen" else "Done")
                    }
                    TextButton(onClick = { vm.deleteProject(subject.id, project.id) }) { Text("Delete") }
                }
            }
        }
    }

    var projectSubject by remember(subjects) { mutableStateOf(subjects.first().id) }
    var projectTitle by remember { mutableStateOf("") }
    var projectDue by remember { mutableStateOf("") }
    SectionCard("Add a project") {
        Text(
            "Projects are local to the subject and never create notes. Mark one done when it is submitted.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        SubjectChoice(subjects, projectSubject) { projectSubject = it }
        OutlinedTextField(projectTitle, { projectTitle = it }, label = { Text("Project") }, placeholder = { Text("Cell lab report") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(projectDue, { projectDue = it }, label = { Text("Due (optional, YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addProject(projectSubject, projectTitle, projectDue)
            projectTitle = ""
            projectDue = ""
        }) { Text("Add project") }
    }

    var absenceSubject by remember(subjects) { mutableStateOf(subjects.first().name) }
    var absenceDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var absenceReason by remember { mutableStateOf("") }
    SectionCard("Log an absence") {
        SubjectChoice(subjects, absenceSubject, useName = true) { absenceSubject = it }
        OutlinedTextField(absenceDate, { absenceDate = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(absenceReason, { absenceReason = it }, label = { Text("Reason (optional)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addAbsence(absenceSubject, absenceDate, absenceReason)
            absenceReason = ""
        }) { Text("Add absence") }
    }

    val absences = state.workspace.absences.sortedByDescending { it.date }
    if (absences.isNotEmpty()) {
        SectionCard("Absences") {
            absences.take(12).forEach { absence ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${absence.subject} · ${absence.date}", style = MaterialTheme.typography.bodyMedium)
                        if (absence.reason.isNotBlank()) {
                            Text(absence.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    TextButton(onClick = { vm.deleteAbsence(absence.id) }) { Text("Delete") }
                }
            }
        }
    }
    Text(
        "Lecture counts and attendance need the plugin's lecture log, which is not part of this batch.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun SubjectChoice(
    subjects: List<StudyWorkspace.Subject>,
    selected: String,
    useName: Boolean = false,
    onSelect: (String) -> Unit
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        subjects.forEach { subject ->
            val value = if (useName) subject.name else subject.id
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(subject.name) }
            )
        }
    }
}

@Composable
private fun TasksSection(state: StudyUi, vm: StudyViewModel) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(LocalDate.now().toString()) }
    var tags by remember { mutableStateOf("") }
    SectionCard("Add a study task") {
        Text(
            "Tasks are local and never write to a note. A due date keeps the queue honest; tags are optional.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(title, { title = it }, label = { Text("Task") }, placeholder = { Text("Review cell respiration") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(course, { course = it }, label = { Text("Course") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(due, { due = it }, label = { Text("Due (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(tags, { tags = it }, label = { Text("Tags (optional)") }, placeholder = { Text("#math, exam") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addTask(title, course, due, tags)
            title = ""
            course = ""
            tags = ""
        }) { Text("Add task") }
    }

    var genOpen by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Generate exam tasks", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { genOpen = !genOpen }) { Text(if (genOpen) "Close" else "Open") }
            }
            if (genOpen) {
                var genCourse by remember { mutableStateOf("") }
                var genExam by remember { mutableStateOf("") }
                var genTopics by remember { mutableStateOf("") }
                var genPasses by remember { mutableStateOf("2") }
                Text(
                    "Spreads repeated topic passes over the days before the exam. Tasks are previews of work, not scheduled cards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedTextField(genCourse, { genCourse = it }, label = { Text("Course") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genExam, { genExam = it }, label = { Text("Exam date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genTopics, { genTopics = it }, label = { Text("Topics (one per line)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genPasses, { genPasses = it }, label = { Text("Passes") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { vm.generateExamTasks(genCourse, genExam, genTopics, genPasses) }) { Text("Generate tasks") }
            }
        }
    }

    val tasks = state.workspace.tasks
    if (tasks.isEmpty()) {
        EmptyState(
            "Keep the next study action visible",
            listOf(
                "Add a manual task, or generate passes from an exam date.",
                "The queue sorts open work by due date.",
                "Mark work done without touching any note."
            )
        )
        return
    }
    val summary = StudyWorkspace.taskSummary(tasks, LocalDate.now().toString())
    SectionCard("Task queue") {
        Text(
            "${summary.open} open · ${summary.overdue} overdue · ${summary.dueToday} due today · ${summary.done} done",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        StudyWorkspace.orderedTasks(tasks).forEach { task ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "${if (task.course.isNotBlank()) "${task.course} · " else ""}${task.due.ifBlank { "No due date" }}" +
                            if (task.source == "exam") " · exam plan" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (task.tags.isNotEmpty()) {
                        Text(task.tags.joinToString(" ") { "#$it" }, style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(onClick = { vm.toggleTask(task.id) }) { Text(if (task.done) "Reopen" else "Done") }
                TextButton(onClick = { vm.deleteTask(task.id) }) { Text("Delete") }
            }
        }
    }
    Text(
        "Remind, mirror-to-note, tag rename and the vault checklist are note- or OS-backed and are a documented boundary for this batch.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun DeepNotesSection(state: StudyUi, vm: StudyViewModel) {
    var topic by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    SectionCard("Start a guided Socratic session") {
        Text(
            "Five local prompts move from a claim to assumptions, evidence, a counterexample and synthesis. No model is called.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, placeholder = { Text("Natural selection") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(course, { course = it }, label = { Text("Course") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.startDeepNotes(topic, course)
            topic = ""
            course = ""
        }) { Text("Start session") }
    }

    val sessions = StudyWorkspace.savedDeepNotes(state.workspace.deepNotes)
    if (sessions.isEmpty()) {
        EmptyState(
            "Interrogate one idea",
            listOf(
                "Start with a claim you want to test.",
                "Move through five local Socratic prompts.",
                "Finish at synthesis; no model is called."
            )
        )
        return
    }
    val active = sessions.firstOrNull { it.id == state.activeDeepNotesId } ?: sessions.first()
    if (active.completed) {
        SectionCard(active.topic) {
            Text(
                (if (active.course.isNotBlank()) "${active.course} · " else "") + "Complete",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text("You reached synthesis. Review the answers below or start another session.", style = MaterialTheme.typography.bodyMedium)
            StudyWorkspace.SOCRATIC_STEPS.forEach { step ->
                val answer = active.answers[step.key].orEmpty()
                if (answer.isNotBlank()) {
                    Text(step.title, style = MaterialTheme.typography.titleSmall)
                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    } else {
        val step = active.step.coerceIn(0, StudyWorkspace.SOCRATIC_STEPS.lastIndex)
        val current = StudyWorkspace.SOCRATIC_STEPS[step]
        var answer by remember(active.id, step) { mutableStateOf(active.answers[current.key].orEmpty()) }
        SectionCard(active.topic) {
            Text(
                (if (active.course.isNotBlank()) "${active.course} · " else "") +
                    "Step ${step + 1} of ${StudyWorkspace.SOCRATIC_STEPS.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text("Step ${step + 1}: ${current.title}", style = MaterialTheme.typography.titleMedium)
            Text(current.prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            OutlinedTextField(
                answer,
                { answer = it },
                label = { Text("Deep Notes answer") },
                placeholder = { Text("Write your answer in your own words.") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (step > 0) {
                    OutlinedButton(onClick = { vm.goBackDeepNotes(active.id, answer) }) { Text("Back") }
                }
                Button(onClick = { vm.advanceDeepNotes(active.id, answer) }) {
                    Text(if (step == StudyWorkspace.SOCRATIC_STEPS.lastIndex) "Finish session" else "Next prompt")
                }
            }
        }
    }

    SectionCard("Saved sessions") {
        sessions.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.topic, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        (if (session.course.isNotBlank()) "${session.course} · " else "") +
                            if (session.completed) "Complete" else "Step ${session.step + 1} of ${StudyWorkspace.SOCRATIC_STEPS.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = { vm.openDeepNotes(session.id) }) {
                    Text(if (session.id == active.id) "Open" else "Review")
                }
                TextButton(onClick = { vm.deleteDeepNotes(session.id) }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun VocabularySection(state: StudyUi, vm: StudyViewModel) {
    var term by remember { mutableStateOf("") }
    var definition by remember { mutableStateOf("") }
    var example by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    var media by remember { mutableStateOf("") }
    SectionCard("Add a word") {
        Text(
            "The dictionary is local. Review ratings move each word along a simple 1/3/7/21-day ladder; no note or card schedule is changed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(term, { term = it }, label = { Text("Term") }, placeholder = { Text("osmosis") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(definition, { definition = it }, label = { Text("Definition") }, placeholder = { Text("Movement of water across a membrane") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(example, { example = it }, label = { Text("Example (optional)") }, placeholder = { Text("Water enters the cell.") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(language, { language = it }, label = { Text("Language (optional)") }, placeholder = { Text("Biology") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(media, { media = it }, label = { Text("Media (optional)") }, placeholder = { Text("![[diagram.png]]") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.addVocab(term, definition, example, language, media)
            term = ""
            definition = ""
            example = ""
            language = ""
            media = ""
        }) { Text("Add word") }
    }

    val words = state.workspace.vocabulary
    if (words.isEmpty()) {
        EmptyState(
            "Start a local word bank",
            listOf(
                "Add a term, definition and optional example.",
                "Bulk import a list when you have one.",
                "Review each word on a simple 1/3/7/21-day ladder."
            )
        )
    }

    var bulkOpen by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bulk import a word list", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { bulkOpen = !bulkOpen }) { Text(if (bulkOpen) "Close" else "Open") }
            }
            if (bulkOpen) {
                var lines by remember { mutableStateOf("") }
                Text(
                    "One word per line: term | definition | optional example | optional media (a vault embed, link or file path).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedTextField(
                    lines,
                    { lines = it },
                    label = { Text("Words") },
                    placeholder = { Text("ATP | energy currency | ATP powers the cell.") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    vm.importVocab(lines)
                    lines = ""
                }) { Text("Import words") }
            }
        }
    }

    if (words.isEmpty()) {
        Text(
            "The read-only glossary and WordNet lookup read vault notes; they are a documented boundary for this batch.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }

    val summary = StudyWorkspace.vocabSummary(words, LocalDate.now().toString())
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(McqSpacing.s12), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
            VocabStat(summary.total.toString(), "words")
            VocabStat(summary.due.toString(), "due")
            VocabStat(summary.fresh.toString(), "new")
            VocabStat(summary.learned.toString(), "reviewed")
            VocabStat(if (summary.accuracy > 0) "${summary.accuracy}%" else "—", "accuracy")
        }
    }

    var filter by remember { mutableStateOf("") }
    SectionCard("Dictionary") {
        OutlinedTextField(
            filter,
            { filter = it },
            label = { Text("Search vocabulary") },
            placeholder = { Text("Search terms, definitions and examples") },
            modifier = Modifier.fillMaxWidth()
        )
        val visible = StudyWorkspace.orderedVocab(words).filter {
            "${it.term} ${it.definition} ${it.example} ${it.language} ${it.media}".lowercase().contains(filter.lowercase())
        }
        if (visible.isEmpty()) {
            Text("No word matches that search.", style = MaterialTheme.typography.bodyMedium)
        }
        visible.forEach { word ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(McqSpacing.s2)) {
                    Text(word.term, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    if (word.definition.isNotBlank()) {
                        Text(word.definition, style = MaterialTheme.typography.bodySmall)
                    }
                    if (word.example.isNotBlank()) {
                        Text("Example: ${word.example}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (word.media.isNotBlank()) {
                        Text("Media: ${word.media}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    val statsText = if (word.reviews > 0) {
                        "${word.reviews} review${if (word.reviews == 1) "" else "s"} · ${word.correct}/${word.reviews} correct · streak ${word.streak}" +
                            (if (word.lapses > 0) " · ${word.lapses} lapse${if (word.lapses == 1) "" else "s"}" else "") +
                            " · due ${word.due.ifBlank { "now" }}"
                    } else {
                        "New"
                    }
                    Text(
                        (if (word.language.isNotBlank()) "${word.language} · " else "") + statsText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Column {
                    Row {
                        TextButton(onClick = { vm.reviewVocab(word.id, "again") }) { Text("Again") }
                        TextButton(onClick = { vm.reviewVocab(word.id, "good") }) { Text("Good") }
                        TextButton(onClick = { vm.reviewVocab(word.id, "easy") }) { Text("Easy") }
                    }
                    TextButton(onClick = { vm.deleteVocab(word.id) }) { Text("Delete") }
                }
            }
        }
    }
    Text(
        "The read-only glossary and WordNet lookup read vault notes; they are a documented boundary for this batch.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun VocabStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun EmptyState(title: String, steps: List<String>) {
    SectionCard(title) {
        steps.forEachIndexed { index, step ->
            Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun parseColor(value: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(Color(0xFF7C9CF5))

private fun formatOne(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else String.format("%.1f", value)
