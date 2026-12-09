package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class StudyToolTab(val id: String, val label: String) {
    OVERVIEW("overview", "Overview"),
    GOALS("goals", "Goals"),
    LECTURES("lectures", "Lectures"),
    CORNELL("cornell", "Cornell notes")
}

data class StudyToolsUi(
    val loading: Boolean = true,
    val tab: StudyToolTab = StudyToolTab.OVERVIEW,
    val workspace: StudyWorkspace.State = StudyWorkspace.State(),
    val message: String = "",
    /** Stable code for [message]; the English sentence stays on the stored value. */
    val messageCode: String = "",
    /** Filled value the sentence needs, for example a note title. */
    val messageArg: String = "",
    /** Count the sentence needs, for example the lectures added. */
    val messageCount: Int = 0,
    val issues: List<String> = emptyList()
)

/** `study-tools-view.js` and the local halves of `study-tools.js`. */
class StudyToolsViewModel(private val store: StudyWorkspaceStore) : ViewModel() {
    private val _state = MutableStateFlow(StudyToolsUi())
    val state: StateFlow<StudyToolsUi> = _state.asStateFlow()
    private val saveLock = Mutex()

    init {
        viewModelScope.launch {
            store.observe().collect { workspace ->
                _state.value = _state.value.copy(loading = false, workspace = workspace)
            }
        }
    }

    fun selectTab(tab: StudyToolTab) {
        _state.value = _state.value.copy(tab = tab, message = "", issues = emptyList())
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = "", issues = emptyList())
    }

    /** One message with its English text and the code the screen resolves. */
    data class Msg(
        val text: String,
        val code: String = "",
        val arg: String = "",
        val count: Int = 0
    )

    private fun say(msg: Msg) {
        _state.value = _state.value.copy(
            message = msg.text,
            messageCode = msg.code,
            messageArg = msg.arg,
            messageCount = msg.count
        )
    }

    private fun mutate(transform: (StudyWorkspace.State) -> Pair<StudyWorkspace.State, Msg?>) {
        viewModelScope.launch {
            saveLock.withLock {
                val current = _state.value.workspace
                val (next, message) = transform(current)
                if (next == current) {
                    if (message != null) say(message)
                    return@withLock
                }
                val normalized = StudyWorkspace.normalize(next)
                store.save(normalized)
                _state.value = _state.value.copy(
                    workspace = normalized,
                    message = message?.text.orEmpty(),
                    messageCode = message?.code.orEmpty(),
                    messageArg = message?.arg.orEmpty(),
                    messageCount = message?.count ?: 0
                )
            }
        }
    }

    /** Returns the created goal so the screen can clear its title field. */
    fun addGoal(title: String, course: String, target: String, due: String): Boolean {
        val now = System.currentTimeMillis()
        val goal = StudyWorkspace.createStudyGoal(title, course, target, due, now)
        if (goal == null) {
            say(Msg("Add a goal name first.", "goal_name"))
            return false
        }
        mutate { state ->
            if (state.goals.any { it.id == goal.id }) state to Msg("That goal is already saved.", "goal_dup")
            else state.copy(goals = state.goals + goal) to Msg("Goal added.", "goal_added")
        }
        return true
    }

    fun addExamGoal(today: String = LocalDate.now().toString()) {
        val plan = _state.value.workspace.plans
            .filter { it.course.isNotBlank() && it.examDate >= today }
            .minByOrNull { it.examDate }
        if (plan == null) {
            say(Msg("No upcoming exam plan is saved.", "no_plan"))
            return
        }
        val goal = StudyWorkspace.examGoalFromPlan(plan, today, System.currentTimeMillis()) ?: run {
            say(Msg("No upcoming exam plan is saved.", "no_plan"))
            return
        }
        mutate { state ->
            if (state.goals.any { it.id == goal.id }) state to Msg("That goal is already saved.", "goal_dup")
            else state.copy(goals = state.goals + goal) to Msg("Exam goal added.", "exam_goal_added")
        }
    }

    fun addGoalProgress(id: String, minutes: Int) = mutate { state ->
        val goal = state.goals.firstOrNull { it.id == id }
        if (goal == null) state to null
        else state.copy(
            goals = state.goals.map {
                if (it.id == id) it.copy(minutes = (it.minutes + minutes).coerceAtMost(StudyWorkspace.MAX_GOAL_MINUTES)) else it
            }
        ) to null
    }

    fun setGoalDone(id: String, done: Boolean) = mutate { state ->
        state.copy(
            goals = state.goals.map { goal ->
                if (goal.id != id) goal
                else if (done) goal.copy(done = true)
                else goal.copy(done = false, minutes = minOf(goal.minutes, goal.targetMinutes - 1).coerceAtLeast(0))
            }
        ) to null
    }

    fun deleteGoal(id: String) = mutate { state -> state.copy(goals = state.goals.filterNot { it.id == id }) to null }

    fun addLecture(
        course: String,
        date: String,
        title: String,
        topics: String,
        notePath: String = ""
    ): Boolean {
        val lecture = StudyWorkspace.createLecture(
            course,
            date,
            title,
            topics,
            System.currentTimeMillis(),
            notePath
        )
        if (lecture == null) {
            say(Msg("Add a course, a real date and a lecture title.", "lecture_invalid"))
            return false
        }
        mutate { state ->
            if (state.lectures.any { it.id == lecture.id }) state to Msg("That lecture is already saved.", "lecture_dup")
            else state.copy(lectures = state.lectures + lecture) to Msg("Lecture added.", "lecture_added")
        }
        return true
    }

    fun addBulkLectures(text: String) {
        val now = System.currentTimeMillis()
        val (parsed, issues) = StudyWorkspace.parseLectureLines(text, now)
        if (parsed.isEmpty()) {
            say(Msg("No lectures were added.", "lectures_none"))
            _state.value = _state.value.copy(issues = issues)
            return
        }
        viewModelScope.launch {
            saveLock.withLock {
                val current = _state.value.workspace
                val existing = current.lectures.map { it.id }.toHashSet()
                val fresh = parsed.filter { it.id !in existing }
                    .take((StudyWorkspace.MAX_LECTURES - current.lectures.size).coerceAtLeast(0))
                if (fresh.isEmpty()) {
                    say(Msg("No lectures were added.", "lectures_none"))
                    _state.value = _state.value.copy(issues = issues)
                    return@withLock
                }
                val next = StudyWorkspace.normalize(current.copy(lectures = current.lectures + fresh))
                store.save(next)
                _state.value = _state.value.copy(
                    workspace = next,
                    message = "Added ${fresh.size} lecture${if (fresh.size == 1) "" else "s"}.",
                    messageCode = "lectures_added",
                    messageCount = fresh.size,
                    issues = issues
                )
            }
        }
    }

    fun deleteLecture(id: String) = mutate { state ->
        state.copy(lectures = state.lectures.filterNot { it.id == id }) to null
    }

    fun createCornellNote(
        title: String,
        course: String,
        recall: List<Cornell.RecallItem> = emptyList()
    ): Boolean {
        val cleanTitle = StudyWorkspace.text(title)
        if (cleanTitle.isEmpty()) {
            say(Msg("Add a title first.", "note_title"))
            return false
        }
        val cleanCourse = StudyWorkspace.text(course)
        val now = System.currentTimeMillis()
        val note = StudyWorkspace.CornellNote(
            id = StudyWorkspace.idFor("cornell", listOf(cleanTitle, cleanCourse, now.toString())),
            title = cleanTitle,
            course = cleanCourse,
            source = Cornell.buildNote(cleanTitle, cleanCourse, LocalDate.now().toString(), recall),
            createdAt = now
        )
        mutate { state ->
            state.copy(cornellNotes = (state.cornellNotes + note).takeLast(StudyWorkspace.MAX_CORNELL)) to
                Msg(
                    "Created ${note.title} in the local Cornell notes list.",
                    "note_created",
                    arg = note.title
                )
        }
        return true
    }

    /** Records one graded Recall item, so a note keeps what the reader knew. */
    fun recordRecall(noteId: String, index: Int, grade: String) {
        mutate { state ->
            val next = StudyWorkspace.recordRecall(state, noteId, index, grade, System.currentTimeMillis())
            if (next == state) state to null
            else next to if (grade == "good") {
                Msg("Marked as recalled.", "recalled")
            } else {
                Msg("Queued to review again.", "review_again")
            }
        }
    }
}
