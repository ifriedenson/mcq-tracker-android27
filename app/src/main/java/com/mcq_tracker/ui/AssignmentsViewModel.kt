package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.AssignmentNoteStore
import com.mcq_tracker.data.AssignmentsStore
import com.mcq_tracker.domain.AssignmentNotes
import com.mcq_tracker.domain.Assignments
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class AssignmentFilter(val id: String, val label: String) {
    OPEN("open", "Open"),
    ALL("all", "All"),
    GRADED("graded", "Graded")
}

data class AssignmentsUi(
    val loading: Boolean = true,
    val assignments: List<Assignments.Assignment> = emptyList(),
    val settings: Assignments.Settings = Assignments.Settings(),
    val filter: AssignmentFilter = AssignmentFilter.OPEN,
    val editingId: String? = null,
    val editorCourse: String = "",
    val message: String = "",
    /** Stable code for [message]; the English sentence stays in it for tests and exports. */
    val messageCode: String = "",
    /** Assignment id to the note it came from; a row without an entry is local only. */
    val notes: Map<String, String> = emptyMap(),
    /** How many tasks the last note import added; -1 until an import runs. */
    val importedCount: Int = -1,
    /** `updated`, `local`, `missing` or `failed` after a done toggle that had a note. */
    val noteState: String = ""
) {
    val stats: Assignments.Stats
        get() = Assignments.stats(assignments, settings, LocalDate.now().toString())

    val visibleTasks: List<Assignments.Assignment>
        get() = Assignments.tasksForFilter(assignments, filter.id)

    val editing: Assignments.Assignment?
        get() = editingId?.let { id -> assignments.firstOrNull { it.id == id } }
}

/** `assignments-view.js` and the local halves of `assignments.js`. */
class AssignmentsViewModel(
    private val store: AssignmentsStore,
    private val noteStore: AssignmentNoteStore? = null,
    /** Reads the note behind a kept URI; the screen supplies the content resolver. */
    private val readNote: (String) -> String? = { null },
    /** Writes the rewritten note back through the kept URI; true when it was saved. */
    private val writeNote: (String, String) -> Boolean = { _, _ -> false }
) : ViewModel() {
    private val _state = MutableStateFlow(AssignmentsUi())
    val state: StateFlow<AssignmentsUi> = _state.asStateFlow()
    private val saveLock = Mutex()
    private val newId = "new"

    private companion object {
        /** The course name used when an imported note names none. */
        const val UNNAMED_COURSE = "Imported notes"
    }

    init {
        viewModelScope.launch {
            combine(store.observeAssignments(), store.observeSettings()) { assignments, settings ->
                assignments to settings
            }.collect { (assignments, settings) ->
                _state.value = _state.value.copy(
                    loading = false,
                    assignments = assignments,
                    settings = settings,
                    notes = noteStore?.all().orEmpty()
                )
            }
        }
    }

    fun selectFilter(filter: AssignmentFilter) {
        _state.value = _state.value.copy(filter = filter, message = "")
    }

    fun startNew(course: String = "") {
        _state.value = _state.value.copy(editingId = newId, editorCourse = course, message = "")
    }

    fun edit(id: String) {
        _state.value = _state.value.copy(editingId = id, editorCourse = "", message = "")
    }

    fun cancelEdit() {
        _state.value = _state.value.copy(editingId = null, editorCourse = "", message = "")
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = "", importedCount = -1, noteState = "")
    }

    fun noteUri(id: String): String = _state.value.notes[id].orEmpty()

    /**
     * Row #35: a picked Markdown note becomes one assignment per checkbox line, and
     * every row keeps the note's URI so a later done toggle can be written back.
     */
    fun importFromNote(uri: String, text: String) {
        val tasks = AssignmentNotes.parseTasks(text)
        if (tasks.isEmpty()) {
            _state.value = _state.value.copy(importedCount = 0, noteState = "empty")
            return
        }
        val course = AssignmentNotes.noteCourse(text)
            .ifBlank { AssignmentNotes.noteTitle(text) }
            .ifBlank { UNNAMED_COURSE }
        viewModelScope.launch {
            saveLock.withLock {
                val now = System.currentTimeMillis()
                val seen = _state.value.assignments
                    .map { it.title.trim().lowercase() to it.course.trim().lowercase() }
                    .toMutableSet()
                var added = 0
                for (task in tasks) {
                    if (!seen.add(task.title.trim().lowercase() to course.trim().lowercase())) continue
                    val row = Assignments.createAssignment(
                        task.title, course, "homework", task.due,
                        if (task.done) "submitted" else "todo",
                        "", "", "1", "",
                        id = "a-${now.toString(36)}-${(added).toString(36)}-${UUID.randomUUID().toString().take(4)}",
                        now = now
                    ) ?: continue
                    store.saveAssignment(row)
                    noteStore?.put(row.id, uri)
                    added++
                }
                _state.value = _state.value.copy(
                    notes = noteStore?.all().orEmpty(),
                    importedCount = added,
                    noteState = ""
                )
            }
        }
    }

    fun save(
        title: String,
        course: String,
        type: String,
        due: String,
        status: String,
        points: String,
        earned: String,
        weight: String,
        estimate: String
    ) {
        if (title.trim().isEmpty()) {
            _state.value = _state.value.copy(message = "Give the assignment a title.", messageCode = "title")
            return
        }
        if (course.trim().isEmpty()) {
            _state.value = _state.value.copy(message = "Add a course so the grade can be calculated.", messageCode = "course")
            return
        }
        val current = _state.value
        val existing = current.editing
        val now = System.currentTimeMillis()
        val next = if (existing == null) {
            Assignments.createAssignment(
                title, course, type, due, status, points, earned, weight, estimate,
                id = "a-${now.toString(36)}-${UUID.randomUUID().toString().take(5)}",
                now = now
            )
        } else {
            Assignments.updateAssignment(
                existing, title, course, type, due, status, points, earned, weight, estimate, now
            )
        }
        if (next == null) {
            _state.value = current.copy(
                message = "Could not save the assignment. Check the title and course.",
                messageCode = "save_failed"
            )
            return
        }
        viewModelScope.launch {
            saveLock.withLock {
                store.saveAssignment(next)
                _state.value = _state.value.copy(
                    editingId = null,
                    editorCourse = "",
                    message = if (existing == null) "Assignment added." else "Assignment saved.",
                    messageCode = if (existing == null) "added" else "saved"
                )
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            saveLock.withLock {
                store.deleteAssignment(id)
                _state.value = _state.value.copy(
                    editingId = null,
                    editorCourse = "",
                    message = "Assignment deleted.",
                    messageCode = "deleted"
                )
            }
        }
    }

    fun markSubmitted(id: String) {
        val assignment = _state.value.assignments.firstOrNull { it.id == id } ?: return
        val next = assignment.copy(status = "submitted", updatedAt = System.currentTimeMillis())
        viewModelScope.launch {
            saveLock.withLock {
                store.saveAssignment(next)
                val uri = noteStore?.uriFor(id).orEmpty()
                val state = when {
                    uri.isBlank() -> "local"
                    else -> {
                        val original = readNote(uri)
                        val rewritten = original?.let { AssignmentNotes.rewriteDone(it, assignment.title, true) }
                        when {
                            original == null -> "missing"
                            rewritten == null -> "local"
                            writeNote(uri, rewritten) -> "updated"
                            else -> "failed"
                        }
                    }
                }
                _state.value = _state.value.copy(message = "", noteState = state)
            }
        }
    }

    /** Row #36: the module switch writes through the same settings row as the weights. */
    fun setEnabled(enabled: Boolean) {
        val next = _state.value.settings.copy(enabled = enabled)
        viewModelScope.launch {
            saveLock.withLock {
                store.saveSettings(next)
                _state.value = _state.value.copy(settings = next)
            }
        }
    }

    fun saveSettings(settings: Assignments.Settings) {
        viewModelScope.launch {
            saveLock.withLock {
                store.saveSettings(settings)
                _state.value = _state.value.copy(message = "Assignment settings saved.", messageCode = "settings_saved")
            }
        }
    }
}
