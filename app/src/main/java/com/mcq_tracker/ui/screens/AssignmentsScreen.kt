package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.res.pluralStringResource
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import android.content.Intent
import android.net.Uri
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
            message = assignmentsMessage(ui.messageCode, ui.message),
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

/** Row #35: opens the note an assignment came from, through the kept URI. */
private fun openNote(context: android.content.Context, uriText: String, onFailed: () -> Unit) {
    val uri = Uri.parse(uriText)
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime ?: "text/plain")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    if (runCatching { context.startActivity(view) }.isFailure) onFailed()
}

/** The status line under the header that explains the last import or write-back. */
@Composable
private fun NoteStateLine(ui: AssignmentsUi) {
    val text = when (ui.noteState) {
        "empty" -> stringResource(R.string.assignments_import_empty)
        "updated" -> stringResource(R.string.assignments_note_updated)
        "local" -> stringResource(R.string.assignments_note_local)
        "missing" -> stringResource(R.string.assignments_note_missing)
        "failed" -> stringResource(R.string.assignments_note_failed)
        else -> ""
    }
    if (ui.importedCount >= 0 && ui.noteState.isEmpty()) {
        Text(
            pluralStringResource(R.plurals.assignments_imported_count, ui.importedCount, ui.importedCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
    if (text.isNotEmpty()) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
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
    val context = LocalContext.current
    var localIssue by remember { mutableStateOf("") }
    val importFailed = stringResource(R.string.assignments_import_failed)
    val openFailed = stringResource(R.string.assignments_open_failed)
    val notePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
        if (text == null) localIssue = importFailed else vm.importFromNote(uri.toString(), text)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.assignments_gradebook), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                Text(stringResource(R.string.assignments_title), style = MaterialTheme.typography.displayLarge)
                if (empty) {
                    Text(
                        stringResource(R.string.assignments_intro),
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.assignments_back)) }
        }
        // Row #36: the module switch hides the gradebook but never deletes a row.
        if (!ui.settings.enabled) {
            SectionCard(stringResource(R.string.assignments_module_off_title)) {
                Text(
                    stringResource(R.string.assignments_module_off_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                Button(
                    onClick = { vm.setEnabled(true) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.assignments_module_on)) }
                TextButton(onClick = onSettings) { Text(stringResource(R.string.assignments_settings)) }
            }
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(
                onClick = { vm.startNew() },
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.assignments_add)) }
            OutlinedButton(
                onClick = onSettings,
                modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.assignments_settings)) }
        }
        // Row #35: a picked Markdown note becomes assignments and keeps its URI.
        OutlinedButton(
            onClick = { notePicker.launch(arrayOf("text/*", "text/markdown", "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.assignments_import_note)) }
        if (localIssue.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    localIssue,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = { localIssue = "" }) { Text(stringResource(R.string.assignments_dismiss)) }
            }
        }
        NoteStateLine(ui)
        if (ui.message.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    assignmentsMessage(ui.messageCode, ui.message),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.assignments_dismiss)) }
            }
        }
        if (empty) {
            Onboarding()
            return@Column
        }

        val work = stats.workload
        if (work.total > 0) {
            SectionCard(stringResource(R.string.assignments_workload_title)) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
                    StatTile("Today", Assignments.formatEstimate(work.todayMinutes).ifEmpty { "0m" })
                    StatTile("Next 7 days", Assignments.formatEstimate(work.weekMinutes).ifEmpty { "0m" })
                    StatTile("Overdue", if (work.overdueMinutes > 0) Assignments.formatEstimate(work.overdueMinutes) else "None")
                }
            }
        }
        if (stats.gpa != null || stats.courses.isNotEmpty()) {
            SectionCard(stringResource(R.string.assignments_gpa_title)) {
                Text(
                    stats.gpa?.let { "${(it * 100).roundToInt() / 100.0}" } ?: "—",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    if (stats.gpa == null) {
                        stringResource(R.string.assignments_gpa_empty)
                    } else {
                        "${stats.gradedCourses} graded course${if (stats.gradedCourses == 1) "" else "s"} · " +
                            "${number(stats.credits)} credits · unweighted ${format2(stats.unweightedGpa)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        Text(stringResource(R.string.assignments_courses), style = MaterialTheme.typography.titleMedium)
        if (stats.courses.isEmpty()) {
            SectionCard(stringResource(R.string.assignments_first_title)) {
                Text(
                    stringResource(R.string.assignments_courses_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else {
            stats.courses.forEach { course -> CourseCard(course) { vm.startNew(course.course) } }
        }

        Text(stringResource(R.string.assignments_tasks), style = MaterialTheme.typography.titleMedium)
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
            SectionCard(stringResource(R.string.assignments_tasks)) {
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
                    noteText = ui.notes[assignment.id].orEmpty(),
                    onDone = { vm.markSubmitted(assignment.id) },
                    onEdit = { vm.edit(assignment.id) },
                    onOpenNote = { uri -> openNote(context, uri) { localIssue = openFailed } }
                )
            }
        }
        Text(
            stringResource(R.string.assignments_boundary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun Onboarding() {
    SectionCard(stringResource(R.string.assignments_deadlines_title)) {
        Text(
            stringResource(R.string.assignments_first_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        listOf(
            Triple("01", "Capture the work", "Add a course, due date and estimate for each assignment."),
            Triple("02", "Record the score", "A scored assignment feeds the course grade and GPA immediately."),
            Triple("03", "Set the target", "Add credits and a final weight under Assignment settings to plan the final.")
        ).forEach { (number, title, copy) ->
            Text(stringResource(R.string.assignments_item_line, number, title), style = MaterialTheme.typography.titleSmall)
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
                            "  " + stringResource(
                                R.string.assignments_ungraded,
                                category.assignments - category.graded
                            ),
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
                    targetText = stringResource(
                        R.string.assignments_target_no_final,
                        number(course.target)
                    )
                course.neededFinal != null && course.neededFinal <= 0 ->
                    targetText = stringResource(
                        R.string.assignments_target_secured,
                        number(course.target),
                        numberText(course.current),
                        number(course.finalWeight)
                    )
                course.neededFinal != null ->
                    targetText = stringResource(
                        R.string.assignments_target_needed,
                        number(course.target),
                        number(course.finalWeight),
                        numberText(course.neededFinal)
                    )
                else ->
                    targetText = stringResource(
                        R.string.assignments_target_pending,
                        number(course.target),
                        number(course.finalWeight)
                    )
            }
            Text(targetText, style = MaterialTheme.typography.labelSmall, color = targetColor)
            TextButton(onClick = onAdd) { Text(stringResource(R.string.assignments_add)) }
        }
    }
}

@Composable
private fun TaskCard(
    assignment: Assignment,
    state: Assignments.DueState,
    noteText: String,
    onDone: () -> Unit,
    onEdit: () -> Unit,
    onOpenNote: (String) -> Unit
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
                if (assignment.open) TextButton(onClick = onDone) { Text(stringResource(R.string.assignments_mark_done)) }
                if (noteText.isNotEmpty()) {
                    TextButton(onClick = { onOpenNote(noteText) }) {
                        Text(stringResource(R.string.assignments_open_note))
                    }
                }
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.assignments_cancel)) }
        }
        if (ui.message.isNotEmpty()) {
            Text(
                assignmentsMessage(ui.messageCode, ui.message),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
        Field("Title", title, { title = it }, "e.g. Unit 4 problem set")
        Field("Course", course, { course = it }, "e.g. BIOL 201")
        // Row #36: the optional course registry feeds the picker beside the typed value.
        val knownCourses = (ui.settings.courses.map { it.name } + ui.assignments.map { it.course })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        if (knownCourses.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                knownCourses.forEach { name ->
                    FilterChip(
                        selected = course.equals(name, ignoreCase = true),
                        onClick = { course = name },
                        label = { Text(name) }
                    )
                }
            }
        }
        Text(stringResource(R.string.assignments_type), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Assignments.TYPES.forEach { row ->
                FilterChip(selected = type == row.id, onClick = { type = row.id }, label = { Text(row.label) })
            }
        }
        Field("Due date", due, { due = it }, "YYYY-MM-DD")
        Text(stringResource(R.string.assignments_status), style = MaterialTheme.typography.labelMedium)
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
            stringResource(R.string.assignments_weight_note),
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
                    Text(stringResource(R.string.assignments_delete))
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
    var enabled by remember(settings) { mutableStateOf(settings.enabled) }
    var folder by remember(settings) { mutableStateOf(settings.folder) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.assignments_settings), modifier = Modifier.weight(1f), style = MaterialTheme.typography.displayLarge)
            TextButton(onClick = onBack) { Text(stringResource(R.string.assignments_back)) }
        }
        if (message.isNotEmpty()) {
            Text(message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        // Row #36: the module switch and the note folder this build keeps but does not browse.
        SectionCard(stringResource(R.string.assignments_module_title)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.assignments_module_switch), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.assignments_module_switch_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Field(stringResource(R.string.assignments_folder), folder, { folder = it }, "Assignments")
            Text(
                stringResource(R.string.assignments_folder_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        SectionCard(stringResource(R.string.assignments_grading)) {
            Text(
                stringResource(R.string.assignments_settings_body),
                style = MaterialTheme.typography.bodyMedium
            )
            Field("Default target grade", target, { target = it }, "90", numeric = true)
            Field("Default final weight", finalWeight, { finalWeight = it }, "20", numeric = true)
        }
        SectionCard(stringResource(R.string.assignments_weights)) {
            Text(
                stringResource(R.string.assignments_categories_body),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            settings.categories.forEach { category ->
                Field(
                    category.label,
                    categoryWeights[category.id].orEmpty(),
                    { categoryWeights = categoryWeights + (category.id to it) },
                    stringResource(R.string.assignments_course_weight),
                    numeric = true
                )
            }
        }
        SectionCard(stringResource(R.string.assignments_courses)) {
            Text(
                stringResource(R.string.assignments_credits_body),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            if (courseNames.isEmpty()) {
                Text(
                    stringResource(R.string.assignments_no_courses),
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
                    label = { Text(stringResource(R.string.assignments_add_course)) },
                    placeholder = { Text(stringResource(R.string.assignments_course_hint)) },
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
                ) { Text(stringResource(R.string.assignments_add_button)) }
            }
        }
        SectionCard(stringResource(R.string.assignments_how_title)) {
            Text(
                stringResource(R.string.assignments_calc_body),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.assignments_final_note),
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
                        enabled = enabled,
                        folder = folder.trim().ifEmpty { "Assignments" },
                        targetGrade = target.toDoubleOrNull() ?: settings.targetGrade,
                        finalWeight = finalWeight.toDoubleOrNull() ?: settings.finalWeight,
                        categories = categories,
                        courses = courses
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.assignments_save)) }
    }
}

/**
 * The view model keeps the English sentence on the stored value, so the screen
 * swaps in the table's sentence for each known code and falls back otherwise.
 */
@Composable
private fun assignmentsMessage(code: String, english: String): String = when (code) {
    "title" -> stringResource(R.string.assignments_msg_title)
    "course" -> stringResource(R.string.assignments_msg_course)
    "save_failed" -> stringResource(R.string.assignments_msg_save_failed)
    "added" -> stringResource(R.string.assignments_msg_added)
    "saved" -> stringResource(R.string.assignments_msg_saved)
    "deleted" -> stringResource(R.string.assignments_msg_deleted)
    "settings_saved" -> stringResource(R.string.assignments_msg_settings_saved)
    else -> english
}
