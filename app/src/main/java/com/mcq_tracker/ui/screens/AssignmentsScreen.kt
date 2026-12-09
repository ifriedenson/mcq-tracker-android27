package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.Assignments.Assignment
import com.mcq_tracker.domain.Assignments.CourseConfig
import com.mcq_tracker.domain.Assignments.CourseResult
import com.mcq_tracker.domain.Assignments.Settings
import com.mcq_tracker.ui.AssignmentFilter
import com.mcq_tracker.ui.AssignmentsUi
import com.mcq_tracker.ui.AssignmentsViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import kotlin.math.roundToInt

private fun numberText(value: Double?): String =
    if (value == null) "—" else "${(value * 10).roundToInt() / 10.0}%"

private fun number(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString() else value.toString()

private fun format2(value: Double?): String =
    if (value == null) "—" else ((value * 100).roundToInt() / 100.0).toString()

/** `assignments-view.js`: gradebook, courses, workload, GPA, tasks and settings. */
@Composable
fun AssignmentsScreen(vm: AssignmentsViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    if (settingsOpen) {
        AssignmentSettingsScreen(
            settings = ui.settings,
            message = ui.message,
            onSave = { vm.saveSettings(it); settingsOpen = false },
            onBack = { settingsOpen = false }
        )
        return
    }
    if (ui.editingId != null) {
        AssignmentEditor(ui, vm, onBack = { vm.cancelEdit() })
        return
    }
    Gradebook(ui, vm, onBack, onSettings = { settingsOpen = true })
}

@Composable
private fun Gradebook(
    ui: AssignmentsUi,
    vm: AssignmentsViewModel,
    onBack: () -> Unit,
    onSettings: () -> Unit
) {
    val stats = ui.stats
    val empty = stats.summary.total == 0 && stats.courses.isEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gradebook", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Text(stringResource(R.string.assignments_title), style = MaterialTheme.typography.displayLarge)
                if (empty) {
                    Text(
                        "Add a deadline, a score and a course target; the gradebook does the rest.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Text(
                        "${stats.summary.open} open · ${stats.summary.overdue} overdue · " +
                            "${stats.summary.graded} graded · ${stats.courses.size} course${if (stats.courses.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = { vm.startNew() },
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("Add assignment") }
            OutlinedButton(
                onClick = onSettings,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text("Assignment settings") }
        }
        if (ui.message.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ui.message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
            }
        }
        if (empty) {
            Onboarding()
            return@Column
        }

        val work = stats.workload
        if (work.total > 0) {
            SectionCard("Estimated workload") {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
                    StatTile("Today", Assignments.formatEstimate(work.todayMinutes).ifEmpty { "0m" })
                    StatTile("Next 7 days", Assignments.formatEstimate(work.weekMinutes).ifEmpty { "0m" })
                    StatTile("Overdue", if (work.overdueMinutes > 0) Assignments.formatEstimate(work.overdueMinutes) else "None")
                }
            }
        }
        if (stats.gpa != null || stats.courses.isNotEmpty()) {
            SectionCard("Credit-weighted GPA") {
                Text(
                    stats.gpa?.let { "${(it * 100).roundToInt() / 100.0}" } ?: "—",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    if (stats.gpa == null) {
                        "No graded work yet. Add a score to an assignment to calculate GPA."
                    } else {
                        "${stats.gradedCourses} graded course${if (stats.gradedCourses == 1) "" else "s"} · " +
                            "${number(stats.credits)} credits · unweighted ${format2(stats.unweightedGpa)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        Text("Courses", style = MaterialTheme.typography.titleMedium)
        if (stats.courses.isEmpty()) {
            SectionCard("Add your first assignment") {
                Text(
                    "Assignments are ordinary notes with a due date, course, category weight and optional score. Use Add assignment above to start.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else {
            stats.courses.forEach { course -> CourseCard(course) { vm.startNew(course.course) } }
        }

        Text("Tasks", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            AssignmentFilter.entries.forEach { filter ->
                FilterChip(
                    selected = ui.filter == filter,
                    onClick = { vm.selectFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
        }
        val rows = ui.visibleTasks
        if (rows.isEmpty()) {
            SectionCard("Tasks") {
                Text(
                    if (ui.filter == AssignmentFilter.GRADED) "No graded assignments yet."
                    else "No open tasks. Add an assignment or switch to All.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else {
            rows.forEach { assignment ->
                val state = Assignments.dueState(assignment, LocalDate.now().toString())
                TaskCard(
                    assignment,
                    state,
                    onDone = { vm.markSubmitted(assignment.id) },
                    onEdit = { vm.edit(assignment.id) }
                )
            }
        }
        Text(
            "These are local assignment records, not notes. Opening an assignment as a Markdown note, writing its Tasks checkbox and importing existing assignment notes all need a vault.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun Onboarding() {
    SectionCard("One place for every deadline") {
        Text(
            "Add your first assignment above. Each one is an ordinary note, so it stays searchable and works with your other notes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        listOf(
            Triple("01", "Capture the work", "Add a course, due date and estimate for each assignment."),
            Triple("02", "Record the score", "A scored assignment feeds the course grade and GPA immediately."),
            Triple("03", "Set the target", "Add credits and a final weight under Assignment settings to plan the final.")
        ).forEach { (number, title, copy) ->
            Text("$number · $title", style = MaterialTheme.typography.titleSmall)
            Text(copy, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun CourseCard(course: CourseResult, onAdd: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(course.course, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${number(course.credits)} credit${if (course.credits == 1.0) "" else "s"} · " +
                            "${course.graded} graded of ${course.total}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(course.letter, style = MaterialTheme.typography.headlineSmall)
                    Text(numberText(course.current), style = MaterialTheme.typography.labelSmall)
                }
            }
            course.categories.filter { it.assignments > 0 || it.weight > 0 }.forEach { category ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${category.label} ${number(category.weight)}%", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(numberText(category.percent), style = MaterialTheme.typography.bodySmall)
                    if (category.graded < category.assignments) {
                        Text(
                            "  ${category.assignments - category.graded} ungraded",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
            val targetText: String
            val targetColor = MaterialTheme.colorScheme.onSurfaceVariant
            when {
                course.current != null && course.neededFinal == null ->
                    targetText = "Target ${number(course.target)}% · set a final weight below 100% to calculate the final score."
                course.neededFinal != null && course.neededFinal <= 0 ->
                    targetText = "Target ${number(course.target)}% already secured. Current ${numberText(course.current)} with a final worth ${number(course.finalWeight)}%."
                course.neededFinal != null ->
                    targetText = "Target ${number(course.target)}% · final worth ${number(course.finalWeight)}% · you need ${numberText(course.neededFinal)} on the final."
                else ->
                    targetText = "Target ${number(course.target)}% · final worth ${number(course.finalWeight)}% · add a graded assignment to see what you need."
            }
            Text(targetText, style = MaterialTheme.typography.labelSmall, color = targetColor)
            TextButton(onClick = onAdd) { Text("Add assignment") }
        }
    }
}

@Composable
private fun TaskCard(
    assignment: Assignment,
    state: Assignments.DueState,
    onDone: () -> Unit,
    onEdit: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(assignment.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(assignment.statusLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                listOfNotNull(
                    assignment.course.ifEmpty { null },
                    assignment.typeLabel,
                    if (assignment.due.isEmpty()) "No due date" else state.label,
                    if (assignment.estimate > 0) "~${Assignments.formatEstimate(assignment.estimate)}" else null,
                    assignment.percent?.let(::numberText)
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = if (state.id == "overdue") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                if (assignment.open) TextButton(onClick = onDone) { Text("Mark done") }
                TextButton(onClick = onEdit) { Text(if (assignment.percent == null) "Grade" else "Edit grade") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentEditor(ui: AssignmentsUi, vm: AssignmentsViewModel, onBack: () -> Unit) {
    val existing = ui.editing
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var course by remember(existing?.id) { mutableStateOf(existing?.course ?: ui.editorCourse) }
    var type by remember(existing?.id) { mutableStateOf(existing?.type ?: "homework") }
    var due by remember(existing?.id) { mutableStateOf(existing?.due?.ifEmpty { LocalDate.now().toString() } ?: LocalDate.now().toString()) }
    var status by remember(existing?.id) { mutableStateOf(existing?.status ?: "todo") }
    var points by remember(existing?.id) { mutableStateOf(existing?.points?.let(::number) ?: "100") }
    var earned by remember(existing?.id) { mutableStateOf(existing?.earned?.let(::number).orEmpty()) }
    var weight by remember(existing?.id) { mutableStateOf(existing?.weight?.let(::number) ?: "1") }
    var estimate by remember(existing?.id) { mutableStateOf(existing?.estimate?.takeIf { it > 0 }?.toString().orEmpty()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (existing == null) "New assignment" else "Edit assignment",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displayLarge
            )
            TextButton(onClick = onBack) { Text("Cancel") }
        }
        if (ui.message.isNotEmpty()) {
            Text(ui.message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        Field("Title", title, { title = it }, "e.g. Unit 4 problem set")
        Field("Course", course, { course = it }, "e.g. BIOL 201")
        Text("Type", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Assignments.TYPES.forEach { row ->
                FilterChip(selected = type == row.id, onClick = { type = row.id }, label = { Text(row.label) })
            }
        }
        Field("Due date", due, { due = it }, "YYYY-MM-DD")
        Text("Status", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Assignments.STATUSES.forEach { row ->
                FilterChip(selected = status == row.id, onClick = { status = row.id }, label = { Text(row.label) })
            }
        }
        Field("Points possible", points, { points = it }, "100", numeric = true)
        Field("Points earned (when graded)", earned, { earned = it }, "e.g. 87", numeric = true)
        Field("Weight inside its category", weight, { weight = it }, "1", numeric = true)
        Field("Time estimate (minutes)", estimate, { estimate = it }, "e.g. 45", numeric = true)
        Text(
            "Category weights (homework, quizzes, tests, exams) are under Assignment settings. Weight here only orders assignments within one category. A time estimate is optional; 0 or blank means no estimate.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = { vm.save(title, course, type, due, status, points, earned, weight, estimate) },
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(if (existing == null) "Create assignment" else "Save changes") }
            if (existing != null) {
                OutlinedButton(onClick = { vm.delete(existing.id) }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    numeric: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        keyboardOptions = if (numeric) {
            KeyboardOptions(keyboardType = KeyboardType.Decimal)
        } else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AssignmentSettingsScreen(
    settings: Settings,
    message: String,
    onSave: (Settings) -> Unit,
    onBack: () -> Unit
) {
    var target by remember(settings) { mutableStateOf(number(settings.targetGrade)) }
    var finalWeight by remember(settings) { mutableStateOf(number(settings.finalWeight)) }
    var categoryWeights by remember(settings) {
        mutableStateOf(settings.categories.associate { it.id to number(it.weight) })
    }
    var courseNames by remember(settings) { mutableStateOf(settings.courses.map { it.name }) }
    var credits by remember(settings) {
        mutableStateOf(settings.courses.associate { it.name to number(it.credits) })
    }
    var targets by remember(settings) {
        mutableStateOf(settings.courses.associate { it.name to (it.target?.let(::number) ?: "") })
    }
    var finals by remember(settings) {
        mutableStateOf(settings.courses.associate { it.name to (it.finalWeight?.let(::number) ?: "") })
    }
    var newCourse by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Assignment settings", modifier = Modifier.weight(1f), style = MaterialTheme.typography.displayLarge)
            TextButton(onClick = onBack) { Text("Back") }
        }
        if (message.isNotEmpty()) {
            Text(message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        SectionCard("Grading") {
            Text(
                "Assignments are local records. The grade is calculated locally from scores, category weights and course targets; nothing is uploaded.",
                style = MaterialTheme.typography.bodyMedium
            )
            Field("Default target grade", target, { target = it }, "90", numeric = true)
            Field("Default final weight", finalWeight, { finalWeight = it }, "20", numeric = true)
        }
        SectionCard("Category weights") {
            Text(
                "Categories are weighted across the course. Inside a category, each assignment's own weight orders it; a missing assignment counts as zero and ungraded work is left out until it has a score.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            settings.categories.forEach { category ->
                Field(
                    category.label,
                    categoryWeights[category.id].orEmpty(),
                    { categoryWeights = categoryWeights + (category.id to it) },
                    "Percentage of the course grade",
                    numeric = true
                )
            }
        }
        SectionCard("Courses") {
            Text(
                "Credits make the GPA credit-weighted. A target and final weight here override the defaults for that course. A blank target or final weight uses the Grading value.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            if (courseNames.isEmpty()) {
                Text(
                    "No courses yet. Add one below, or create an assignment with a course name.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            courseNames.forEach { name ->
                Text(name, style = MaterialTheme.typography.titleSmall)
                Field("Credits", credits[name].orEmpty(), { credits = credits + (name to it) }, "3", numeric = true)
                Field("Target %", targets[name].orEmpty(), { targets = targets + (name to it) }, "optional", numeric = true)
                Field("Final %", finals[name].orEmpty(), { finals = finals + (name to it) }, "optional", numeric = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    newCourse,
                    { newCourse = it },
                    label = { Text("Add a course") },
                    placeholder = { Text("e.g. CHEM 101") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        val name = newCourse.trim()
                        if (name.isNotEmpty() && courseNames.none { it.equals(name, ignoreCase = true) }) {
                            courseNames = courseNames + name
                            credits = credits + (name to "3")
                            targets = targets + (name to "")
                            finals = finals + (name to "")
                            newCourse = ""
                        }
                    }
                ) { Text("Add") }
            }
        }
        SectionCard("How grades are calculated") {
            Text(
                "Within a category, graded assignments are averaged using their weight. Categories are then averaged using the category weights above. Missing work counts as zero; submitted but ungraded work is left out. A course with no grades yet shows no grade instead of zero.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "The final calculation assumes your current grade carries through the rest of the non-final work. It is an estimate, not a promise from your school's gradebook.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Button(
            onClick = {
                val categories = settings.categories.map { category ->
                    category.copy(weight = categoryWeights[category.id]?.toDoubleOrNull() ?: category.weight)
                }
                val courses = courseNames.map { name ->
                    val base = settings.courses.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    CourseConfig(
                        name = name,
                        courseId = base?.courseId.orEmpty(),
                        aliases = base?.aliases.orEmpty(),
                        credits = credits[name]?.toDoubleOrNull() ?: 3.0,
                        target = targets[name]?.trim()?.toDoubleOrNull(),
                        finalWeight = finals[name]?.trim()?.toDoubleOrNull()
                    )
                }
                onSave(
                    settings.copy(
                        targetGrade = target.toDoubleOrNull() ?: settings.targetGrade,
                        finalWeight = finalWeight.toDoubleOrNull() ?: settings.finalWeight,
                        categories = categories,
                        courses = courses
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Save settings") }
    }
}
