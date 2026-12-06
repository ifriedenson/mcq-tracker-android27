package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.domain.StudyWorkspace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

enum class StudyTab(val label: String) {
    FEYNMAN("Feynman"),
    PLANNER("Topic planner"),
    SUBJECTS("Subjects"),
    TASKS("Tasks"),
    DEEP_NOTES("Deep Notes"),
    VOCABULARY("Vocabulary")
}

data class StudyUi(
    val loading: Boolean = true,
    val tab: StudyTab = StudyTab.FEYNMAN,
    val workspace: StudyWorkspace.State = StudyWorkspace.State(),
    val activeSessionId: String = "",
    val activeDeepNotesId: String = "",
    val activePlanId: String = "",
    val message: String = ""
)

/**
 * The Study workspace's four local tabs. The plugin keeps every action behind
 * its own module switch; the app does not yet have that module registry, so the
 * tabs are always present and the remaining seventeen tabs are a documented
 * boundary rather than empty screens.
 */
class StudyViewModel(private val store: StudyWorkspaceStore) : ViewModel() {
    private val _state = MutableStateFlow(StudyUi())
    val state: StateFlow<StudyUi> = _state.asStateFlow()
    private val saveLock = Mutex()

    init {
        viewModelScope.launch {
            store.observe().collect { workspace ->
                val current = _state.value
                val sessions = StudyWorkspace.savedFeynman(workspace.feynman)
                val deep = StudyWorkspace.savedDeepNotes(workspace.deepNotes)
                val plans = workspace.plans.sortedBy { it.examDate.ifEmpty { "9999-12-31" } }
                val sessionId = current.activeSessionId.takeIf { id -> sessions.any { it.id == id } }
                    ?: (sessions.firstOrNull { !it.completed } ?: sessions.firstOrNull())?.id.orEmpty()
                val deepId = current.activeDeepNotesId.takeIf { id -> deep.any { it.id == id } }
                    ?: (deep.firstOrNull { !it.completed } ?: deep.firstOrNull())?.id.orEmpty()
                val planId = current.activePlanId.takeIf { id -> plans.any { it.id == id } }
                    ?: plans.firstOrNull()?.id.orEmpty()
                _state.value = current.copy(
                    loading = false,
                    workspace = workspace,
                    activeSessionId = sessionId,
                    activeDeepNotesId = deepId,
                    activePlanId = planId
                )
            }
        }
    }

    fun selectTab(tab: StudyTab) {
        _state.value = _state.value.copy(tab = tab, message = "")
    }

    fun clearMessage() {
        _state.value = _state.value.copy(message = "")
    }

    fun openSession(id: String) {
        _state.value = _state.value.copy(activeSessionId = id, message = "")
    }

    fun openPlan(id: String) {
        _state.value = _state.value.copy(activePlanId = id, message = "")
    }

    fun openDeepNotes(id: String) {
        _state.value = _state.value.copy(activeDeepNotesId = id, message = "")
    }

    private fun mutate(transform: (StudyWorkspace.State) -> Pair<StudyWorkspace.State, String?>) {
        viewModelScope.launch {
            saveLock.withLock {
                val current = _state.value.workspace
                val (next, message) = transform(current)
                if (next == current) {
                    if (message != null) _state.value = _state.value.copy(message = message)
                    return@withLock
                }
                val normalized = StudyWorkspace.normalize(next)
                store.save(normalized)
                _state.value = _state.value.copy(workspace = normalized, message = message.orEmpty())
            }
        }
    }

    /* ---- Feynman ---------------------------------------------------------- */

    fun startFeynman(topic: String, course: String) {
        val now = System.currentTimeMillis()
        val session = StudyWorkspace.createFeynman(topic, course, now)
        if (session == null) {
            _state.value = _state.value.copy(message = "Add a concept first.")
            return
        }
        mutate { state ->
            state.copy(feynman = (state.feynman + session).takeLast(StudyWorkspace.MAX_FEYNMAN)) to "Cycle started."
        }
        _state.value = _state.value.copy(activeSessionId = session.id)
    }

    fun advanceFeynman(sessionId: String, answer: String, scores: StudyWorkspace.Scores) {
        if (answer.trim().isEmpty()) {
            _state.value = _state.value.copy(message = "Write an explanation before moving on.")
            return
        }
        val now = System.currentTimeMillis()
        mutate { state ->
            val session = state.feynman.firstOrNull { it.id == sessionId }
                ?: return@mutate state to "That cycle is no longer saved."
            val step = session.step.coerceIn(0, StudyWorkspace.FEYNMAN_STEPS.lastIndex)
            val key = StudyWorkspace.feynmanStepKey(step)
            val answers = session.answers + (key to answer)
            val last = step == StudyWorkspace.FEYNMAN_STEPS.lastIndex
            val updated = session.copy(
                step = if (last) StudyWorkspace.FEYNMAN_STEPS.size else step + 1,
                answers = answers,
                scores = if (last) scores else session.scores,
                completed = last,
                updatedAt = now
            )
            state.copy(feynman = state.feynman.map { if (it.id == sessionId) updated else it }) to
                if (last) "Cycle complete. Weak dimensions are ready to drill." else "Saved. Keep going."
        }
    }

    fun goBackFeynman(sessionId: String, answer: String) {
        val now = System.currentTimeMillis()
        mutate { state ->
            val session = state.feynman.firstOrNull { it.id == sessionId }
                ?: return@mutate state to "That cycle is no longer saved."
            val step = session.step.coerceIn(0, StudyWorkspace.FEYNMAN_STEPS.lastIndex)
            if (step == 0) return@mutate state to ""
            val key = StudyWorkspace.feynmanStepKey(step)
            val updated = session.copy(
                step = step - 1,
                answers = session.answers + (key to answer),
                updatedAt = now
            )
            state.copy(feynman = state.feynman.map { if (it.id == sessionId) updated else it }) to ""
        }
    }

    fun reopenFeynman(sessionId: String) {
        val now = System.currentTimeMillis()
        mutate { state ->
            val session = state.feynman.firstOrNull { it.id == sessionId }
                ?: return@mutate state to "That cycle is no longer saved."
            val updated = session.copy(
                step = StudyWorkspace.FEYNMAN_STEPS.lastIndex,
                completed = false,
                updatedAt = now
            )
            state.copy(feynman = state.feynman.map { if (it.id == sessionId) updated else it }) to "Editing the saved explanation."
        }
    }

    fun deleteFeynman(sessionId: String) {
        mutate { state ->
            val session = state.feynman.firstOrNull { it.id == sessionId }
                ?: return@mutate state to ""
            state.copy(feynman = state.feynman.filterNot { it.id == sessionId }) to "Deleted “${session.topic}”."
        }
    }

    /* ---- Deep Notes ------------------------------------------------------- */

    fun startDeepNotes(topic: String, course: String) {
        val session = StudyWorkspace.createDeepNotes(topic, course, System.currentTimeMillis())
        if (session == null) {
            _state.value = _state.value.copy(message = "Add a topic first.")
            return
        }
        mutate { state ->
            state.copy(deepNotes = (state.deepNotes + session).takeLast(StudyWorkspace.MAX_SOCRATIC)) to "Session started."
        }
        _state.value = _state.value.copy(activeDeepNotesId = session.id)
    }

    fun advanceDeepNotes(sessionId: String, answer: String) {
        if (answer.trim().isEmpty()) {
            _state.value = _state.value.copy(message = "Write an answer before moving on.")
            return
        }
        val now = System.currentTimeMillis()
        mutate { state ->
            val session = state.deepNotes.firstOrNull { it.id == sessionId }
                ?: return@mutate state to "That session is no longer saved."
            val step = session.step.coerceIn(0, StudyWorkspace.SOCRATIC_STEPS.lastIndex)
            val key = StudyWorkspace.deepNotesStepKey(step)
            val answers = session.answers + (key to answer)
            val last = step == StudyWorkspace.SOCRATIC_STEPS.lastIndex
            val updated = session.copy(
                step = if (last) StudyWorkspace.SOCRATIC_STEPS.size else step + 1,
                answers = answers,
                completed = last,
                updatedAt = now
            )
            state.copy(deepNotes = state.deepNotes.map { if (it.id == sessionId) updated else it }) to
                if (last) "Session complete." else "Saved. Next prompt."
        }
    }

    fun goBackDeepNotes(sessionId: String, answer: String) {
        val now = System.currentTimeMillis()
        mutate { state ->
            val session = state.deepNotes.firstOrNull { it.id == sessionId }
                ?: return@mutate state to "That session is no longer saved."
            val step = session.step.coerceIn(0, StudyWorkspace.SOCRATIC_STEPS.lastIndex)
            if (step == 0) return@mutate state to ""
            val key = StudyWorkspace.deepNotesStepKey(step)
            val updated = session.copy(
                step = step - 1,
                answers = session.answers + (key to answer),
                updatedAt = now
            )
            state.copy(deepNotes = state.deepNotes.map { if (it.id == sessionId) updated else it }) to ""
        }
    }

    fun deleteDeepNotes(sessionId: String) {
        mutate { state ->
            val session = state.deepNotes.firstOrNull { it.id == sessionId }
                ?: return@mutate state to ""
            state.copy(deepNotes = state.deepNotes.filterNot { it.id == sessionId }) to "Deleted “${session.topic}”."
        }
        if (_state.value.activeDeepNotesId == sessionId) {
            _state.value = _state.value.copy(activeDeepNotesId = "")
        }
    }

    /* ---- Vocabulary ------------------------------------------------------- */

    fun addVocab(term: String, definition: String, example: String, language: String, media: String) {
        val word = StudyWorkspace.createVocab(
            term = term,
            definition = definition,
            example = example,
            language = language,
            media = media,
            now = System.currentTimeMillis()
        )
        if (word == null) {
            _state.value = _state.value.copy(message = "Add a term first.")
            return
        }
        mutate { state ->
            state.copy(vocabulary = (state.vocabulary + word).takeLast(StudyWorkspace.MAX_VOCAB)) to "Word added."
        }
    }

    fun importVocab(text: String) {
        val parsed = StudyWorkspace.parseVocabLines(text, System.currentTimeMillis())
        if (parsed.words.isEmpty()) {
            _state.value = _state.value.copy(message = "No valid lines. Use term | definition.")
            return
        }
        mutate { state ->
            val next = (state.vocabulary + parsed.words).takeLast(StudyWorkspace.MAX_VOCAB)
            state.copy(vocabulary = next) to
                "Imported ${parsed.words.size} word${if (parsed.words.size == 1) "" else "s"}." +
                if (parsed.issues.isNotEmpty()) " ${parsed.issues.first()}" else ""
        }
    }

    fun reviewVocab(wordId: String, grade: String) {
        val today = LocalDate.now().toString()
        mutate { state ->
            val word = state.vocabulary.firstOrNull { it.id == wordId }
                ?: return@mutate state to ""
            val next = StudyWorkspace.reviewVocab(word, grade, today) ?: return@mutate state to ""
            state.copy(vocabulary = state.vocabulary.map { if (it.id == wordId) next else it }) to
                "Rated ${word.term} ${grade.lowercase()}."
        }
    }

    fun deleteVocab(wordId: String) {
        mutate { state ->
            val word = state.vocabulary.firstOrNull { it.id == wordId }
                ?: return@mutate state to ""
            state.copy(vocabulary = state.vocabulary.filterNot { it.id == wordId }) to "Deleted “${word.term}”."
        }
    }

    /* ---- Topic planner ---------------------------------------------------- */

    fun createPlan(course: String, examDate: String, bufferDays: String, targetPasses: String, topics: String) {
        val plan = StudyWorkspace.createPlan(
            course = course,
            examDate = examDate,
            bufferDays = bufferDays.toIntOrNull() ?: 2,
            targetPasses = targetPasses.toIntOrNull() ?: 3,
            topicNames = topics.split('\n'),
            now = System.currentTimeMillis()
        )
        if (plan == null) {
            _state.value = _state.value.copy(message = "Add a course and an exam date first.")
            return
        }
        mutate { state ->
            state.copy(plans = (state.plans + plan).takeLast(StudyWorkspace.MAX_PLANS)) to "Plan created."
        }
        _state.value = _state.value.copy(activePlanId = plan.id)
    }

    fun addTopic(planId: String, name: String, targetPasses: String) {
        val topicName = StudyWorkspace.text(name)
        if (topicName.isEmpty()) {
            _state.value = _state.value.copy(message = "Add a topic name first.")
            return
        }
        mutate { state ->
            val plan = state.plans.firstOrNull { it.id == planId }
                ?: return@mutate state to "That plan is no longer saved."
            if (plan.topics.size >= StudyWorkspace.MAX_TOPICS) return@mutate state to "This plan already has 80 topics."
            val target = (targetPasses.toIntOrNull() ?: plan.targetPasses).coerceIn(1, 20)
            val topic = StudyWorkspace.Topic(
                id = StudyWorkspace.idFor("topic", listOf(topicName, plan.topics.size.toString())),
                name = topicName,
                targetPasses = target
            )
            state.copy(plans = state.plans.map { if (it.id == planId) it.copy(topics = it.topics + topic) else it }) to "Topic added."
        }
    }

    fun addPass(planId: String, topicId: String) {
        mutate { state ->
            val plan = state.plans.firstOrNull { it.id == planId } ?: return@mutate state to ""
            state.copy(
                plans = state.plans.map { entry ->
                    if (entry.id != planId) entry else entry.copy(
                        topics = entry.topics.map { topic ->
                            if (topic.id == topicId) topic.copy(passes = (topic.passes + 1).coerceAtMost(topic.targetPasses)) else topic
                        }
                    )
                }
            ) to ""
        }
    }

    fun removeTopic(planId: String, topicId: String) {
        mutate { state ->
            state.copy(
                plans = state.plans.map { plan ->
                    if (plan.id == planId) plan.copy(topics = plan.topics.filterNot { it.id == topicId }) else plan
                }
            ) to ""
        }
    }

    fun deletePlan(planId: String) {
        mutate { state ->
            state.copy(plans = state.plans.filterNot { it.id == planId }) to "Plan deleted."
        }
        if (_state.value.activePlanId == planId) _state.value = _state.value.copy(activePlanId = "")
    }

    /* ---- Subjects --------------------------------------------------------- */

    fun addSubject(name: String, folder: String, color: String) {
        val subject = StudyWorkspace.createSubject(name, folder, color, System.currentTimeMillis())
        if (subject == null) {
            _state.value = _state.value.copy(message = "Add a subject name first.")
            return
        }
        mutate { state ->
            state.copy(subjects = (state.subjects + subject).takeLast(StudyWorkspace.MAX_SUBJECTS)) to "Subject added."
        }
    }

    fun deleteSubject(subjectId: String) {
        mutate { state ->
            val subject = state.subjects.firstOrNull { it.id == subjectId } ?: return@mutate state to ""
            state.copy(
                subjects = state.subjects.filterNot { it.id == subjectId },
                absences = state.absences.filterNot { it.subject.equals(subject.name, ignoreCase = true) }
            ) to "Deleted “${subject.name}”."
        }
    }

    fun addProject(subjectId: String, title: String, due: String) {
        val now = System.currentTimeMillis()
        mutate { state ->
            val subject = state.subjects.firstOrNull { it.id == subjectId }
            val project = StudyWorkspace.createProject(subject, title, due, now)
            if (subject == null || project == null) {
                return@mutate state to "Add a project title first."
            }
            if (subject.projects.size >= StudyWorkspace.MAX_PROJECTS) {
                return@mutate state to "This subject already has 50 projects."
            }
            state.copy(
                subjects = state.subjects.map {
                    if (it.id == subjectId) it.copy(projects = it.projects + project) else it
                }
            ) to "Project added."
        }
    }

    fun toggleProject(subjectId: String, projectId: String) {
        mutate { state ->
            state.copy(
                subjects = state.subjects.map { subject ->
                    if (subject.id != subjectId) subject else subject.copy(
                        projects = subject.projects.map { project ->
                            if (project.id == projectId) project.copy(done = !project.done) else project
                        }
                    )
                }
            ) to ""
        }
    }

    fun deleteProject(subjectId: String, projectId: String) {
        mutate { state ->
            state.copy(
                subjects = state.subjects.map { subject ->
                    if (subject.id == subjectId) subject.copy(projects = subject.projects.filterNot { it.id == projectId }) else subject
                }
            ) to ""
        }
    }

    fun addAbsence(subject: String, date: String, reason: String) {
        val absence = StudyWorkspace.createAbsence(subject, date, reason, System.currentTimeMillis())
        if (absence == null) {
            _state.value = _state.value.copy(message = "Choose a subject and a real date.")
            return
        }
        mutate { state ->
            state.copy(absences = (state.absences + absence).takeLast(StudyWorkspace.MAX_ABSENCES)) to ""
        }
    }

    fun deleteAbsence(absenceId: String) {
        mutate { state ->
            state.copy(absences = state.absences.filterNot { it.id == absenceId }) to ""
        }
    }

    /* ---- Tasks ------------------------------------------------------------ */

    fun addTask(title: String, course: String, due: String, tags: String) {
        val task = StudyWorkspace.createTask(title, course, due, tags, System.currentTimeMillis())
        if (task == null) {
            _state.value = _state.value.copy(message = "Add a task name first.")
            return
        }
        mutate { state ->
            state.copy(tasks = (state.tasks + task).takeLast(StudyWorkspace.MAX_TASKS)) to "Task added."
        }
    }

    fun toggleTask(taskId: String) {
        val today = LocalDate.now().toString()
        mutate { state ->
            state.copy(
                tasks = state.tasks.map { task ->
                    if (task.id == taskId) {
                        task.copy(done = !task.done, doneAt = if (task.done) "" else today)
                    } else task
                }
            ) to ""
        }
    }

    fun deleteTask(taskId: String) {
        mutate { state ->
            val task = state.tasks.firstOrNull { it.id == taskId } ?: return@mutate state to ""
            state.copy(tasks = state.tasks.filterNot { it.id == taskId }) to "Deleted “${task.title}”."
        }
    }

    fun generateExamTasks(course: String, examDate: String, topics: String, passes: String) {
        val made = StudyWorkspace.planExamTasks(
            course = course,
            examDate = examDate,
            topicsText = topics,
            passes = passes.toIntOrNull() ?: 2,
            today = LocalDate.now().toString(),
            now = System.currentTimeMillis()
        )
        if (made.isEmpty()) {
            _state.value = _state.value.copy(message = "Add a course, a future exam date and at least one topic.")
            return
        }
        mutate { state ->
            state.copy(tasks = (state.tasks + made).takeLast(StudyWorkspace.MAX_TASKS)) to
                "Generated ${made.size} task${if (made.size == 1) "" else "s"}."
        }
    }
}
