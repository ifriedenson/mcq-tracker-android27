package com.mcq_tracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.AssignmentsStore
import com.mcq_tracker.data.ClassCalendarStore
import com.mcq_tracker.data.ExamResourceStore
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.FrqStore
import com.mcq_tracker.data.ImportSummary
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.data.ReadingPlanStore
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.domain.ClassCalendar
import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.Frq
import com.mcq_tracker.domain.HeatWeek
import com.mcq_tracker.domain.ImportHealth
import com.mcq_tracker.domain.OverallStats
import com.mcq_tracker.domain.ReadingPlan
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SkillRow
import com.mcq_tracker.domain.Stats
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.domain.TodayDashboard
import com.mcq_tracker.importer.AndroidNotes
import com.mcq_tracker.importer.ImportPreflight
import com.mcq_tracker.importer.NoteImporter
import com.mcq_tracker.importer.QuickAdd
import com.mcq_tracker.importer.StarterPacks
import com.mcq_tracker.reminder.ReminderNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class HiddenItem(
    val id: String,
    val title: String,
    val meta: String,
    val course: String,
    val type: String,
    val status: String,
    val summary: String
)

data class TrackerState(
    val loading: Boolean = true,
    val today: String = LocalDate.now().toString(),
    val questions: List<QuestionEntity> = emptyList(),
    val overall: OverallStats = OverallStats(0, 0, 0, 0, 0, 0, null, 0),
    val dailyCap: Int = 0,
    val skills: List<SkillRow> = emptyList(),
    val weakest: SkillRow? = null,
    val heatmap: List<HeatWeek> = emptyList(),
    val calibration: Analytics.Calibration = Analytics.calibration(emptyList(), emptyList()),
    val retention: Analytics.Retention = Analytics.retention(emptyList(), LocalDate.now().toString()),
    val daily: DailyQuiz.Model = DailyQuiz.Model(),
    val dailyStatus: DailyQuiz.Status = DailyQuiz.status(DailyQuiz.Model(), LocalDate.now().toString()),
    val study: StudyLog.Summary = StudyLog.summary(emptyList(), LocalDate.now().toString(), StudyLog.DEFAULT_GOAL_MINUTES),
    val studySessions: List<StudyLog.Session> = emptyList(),
    val focus: FocusTimer.State? = null,
    val lastCourse: String = "",
    val reminder: Reminder.Model = Reminder.Model(),
    val reminderCounts: Reminder.Counts = Reminder.Counts(),
    val hidden: List<HiddenItem> = emptyList(),
    val cards: List<Flashcards.Card> = emptyList(),
    val cardSettings: Flashcards.Settings = Flashcards.Settings(),
    val assignments: List<Assignments.Assignment> = emptyList(),
    val assignmentSettings: Assignments.Settings = Assignments.Settings(),
    val workspace: StudyWorkspace.State = StudyWorkspace.State(),
    val readingPlans: List<ReadingPlan.Row> = emptyList(),
    val importedNotes: List<ImportedNoteStore.Note> = emptyList(),
    val frqPrompts: List<Frq.Prompt> = emptyList()
) {
    val hiddenCount: Int get() = hidden.size
    val allHidden: Boolean get() = questions.isNotEmpty() && hidden.size == questions.size
}

data class ImportUi(
    val running: Boolean = false,
    val summary: ImportSummary? = null,
    val error: String? = null,
    val report: ImportPreflight.Report? = null,
    val pending: List<NoteImporter.Entry>? = null,
    val pendingLabel: String = "",
    val health: ImportHealth.Report? = null,
    val errorCode: String = ""
)

class TrackerViewModel(
    private val context: Context,
    private val repo: McqRepository,
    private val settingsStore: SettingsStore,
    private val assignmentsStore: AssignmentsStore,
    private val flashcardsStore: FlashcardsStore,
    private val workspaceStore: StudyWorkspaceStore,
    private val readingPlanStore: ReadingPlanStore,
    private val importedNoteStore: ImportedNoteStore,
    private val frqStore: FrqStore,
    private val classCalendarStore: ClassCalendarStore,
    private val examResourceStore: ExamResourceStore
) : ViewModel() {
    /** The user's own class calendar; kept out of the big combine by design. */
    val classCalendar: StateFlow<ClassCalendar.Settings> = classCalendarStore.settings

    fun saveClassCalendar(settings: ClassCalendar.Settings) = classCalendarStore.save(settings)

    /** The resources attached to dated exams, keyed by course and exam day. */
    val examResources: StateFlow<Map<String, List<TodayDashboard.ExamResource>>> = examResourceStore.resources

    fun attachExamResource(course: String, examDay: String, title: String, url: String) =
        examResourceStore.attach(course, examDay, TodayDashboard.ExamResource(title, url))

    fun removeExamResource(course: String, examDay: String, url: String) =
        examResourceStore.remove(course, examDay, url)

    private val importState = MutableStateFlow(ImportUi())
    val imports: StateFlow<ImportUi> = importState.asStateFlow()

    private val _focusNotice = MutableStateFlow<String?>(null)
    val focusNotice: StateFlow<String?> = _focusNotice.asStateFlow()

    private val baseState = combine(
            repo.observeQuestions(),
            settingsStore.settings,
            repo.observeDailyQuiz(),
            repo.observeStudySessions(),
            repo.observeFocus()
        ) { questions, settings, daily, sessions, focus ->
            val today = LocalDate.now()
            val todayText = today.toString()
            val hidden = questions.mapNotNull { q ->
                val status = StudyStatus.effective(q, todayText)
                if (status == "active") null else HiddenItem(
                    id = q.id,
                    title = q.officialId.ifBlank { q.id },
                    meta = listOf(q.course, q.skill).filter { it.isNotBlank() }.joinToString(" · "),
                    course = q.course,
                    type = "Question",
                    status = status,
                    summary = StudyStatus.summary(q, todayText)
                )
            }.sortedWith(
                compareBy<HiddenItem> {
                    StudyStatus.HIDDEN_ORDER.indexOf(it.status).let { at -> if (at < 0) 9 else at }
                }.thenBy { it.title.lowercase() }
            )
            val dailyStatus = DailyQuiz.status(daily, todayText)
            TrackerState(
                loading = false,
                today = todayText,
                questions = questions,
                dailyCap = settings.dailyCap,
                overall = Stats.overall(questions, todayText, dailyCap = settings.dailyCap),
                skills = Stats.skills(questions),
                weakest = Stats.weakest(questions),
                heatmap = Stats.heatmap(questions, today),
                calibration = Analytics.calibration(questions, settings.labels),
                retention = Analytics.retention(questions, todayText),
                daily = daily,
                dailyStatus = dailyStatus,
                study = StudyLog.summary(sessions, todayText, settings.dailyGoalMinutes),
                studySessions = sessions,
                focus = focus,
                lastCourse = settings.lastCourse,
                reminder = settings.reminder,
                reminderCounts = Reminder.counts(questions, daily, todayText),
                hidden = hidden
            )
        }

    private data class Extras(
        val assignments: List<Assignments.Assignment>,
        val assignmentSettings: Assignments.Settings,
        val cards: List<Flashcards.Card>,
        val cardSettings: Flashcards.Settings,
        val workspace: StudyWorkspace.State,
        val readings: List<ReadingPlan.Row>,
        val importedNotes: List<ImportedNoteStore.Note>,
        val frq: List<Frq.Prompt> = emptyList()
    )

    private val extrasState = combine(
        combine(assignmentsStore.observeAssignments(), assignmentsStore.observeSettings()) { rows, settings -> rows to settings },
        combine(flashcardsStore.observeCards(), flashcardsStore.observeSettings()) { rows, settings -> rows to settings },
        workspaceStore.observe(),
        readingPlanStore.observe(),
        importedNoteStore.observeNotes()
    ) { assignmentPair, cardPair, workspace, readings, importedNotes ->
        Extras(
            assignments = assignmentPair.first,
            assignmentSettings = assignmentPair.second,
            cards = cardPair.first,
            cardSettings = cardPair.second,
            workspace = workspace,
            readings = readings,
            importedNotes = importedNotes
        )
    }

    private val extrasWithFrq = combine(extrasState, frqStore.observePrompts()) { extras, prompts ->
        extras.copy(frq = prompts)
    }

    val state: StateFlow<TrackerState> = combine(baseState, extrasWithFrq) { base, extras ->
        base.copy(
            assignments = extras.assignments,
            assignmentSettings = extras.assignmentSettings,
            cards = extras.cards,
            cardSettings = extras.cardSettings,
            workspace = extras.workspace,
            readingPlans = extras.readings,
            importedNotes = extras.importedNotes,
            frqPrompts = extras.frq
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrackerState())

    private val _readingNotice = MutableStateFlow<String?>(null)
    val readingNotice: StateFlow<String?> = _readingNotice.asStateFlow()

    fun addReadingPlan(source: String, onDone: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val result = readingPlanStore.save(source)
            _readingNotice.value = result.message
            onDone(result.ok, result.message)
        }
    }

    fun updateReadingProgress(id: String, pages: Int) {
        viewModelScope.launch { _readingNotice.value = readingPlanStore.updateRead(id, pages).message }
    }

    fun deleteReadingPlan(id: String) {
        viewModelScope.launch {
            readingPlanStore.delete(id)
            _readingNotice.value = "Reading plan deleted."
        }
    }

    fun clearReadingNotice() { _readingNotice.value = null }

    /** Known / Bury / Suspend / Exclude / Restore from the hidden-items manager. */
    fun setStatus(id: String, status: String) {
        viewModelScope.launch {
            val question = repo.byId(id) ?: return@launch
            repo.setStudyStatus(question, status, LocalDate.now())
        }
    }

    fun importTree(uri: Uri) {
        keepAccess(listOf(uri))
        inspect("Folder") { AndroidNotes.fromTree(context, uri) }
    }

    fun importDocuments(uris: List<Uri>) {
        keepAccess(uris)
        inspect("Files") { AndroidNotes.fromDocuments(context, uris) }
    }

    /**
     * The picked notes are written back later, so the read grant must outlive
     * this screen. A provider that does not offer a persistable grant is read
     * normally and simply cannot be updated in place.
     */
    private fun keepAccess(uris: List<Uri>) {
        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun updateDaily(enabled: Boolean? = null, count: Int? = null, freezeEnabled: Boolean? = null) {
        viewModelScope.launch {
            val current = repo.dailyQuiz()
            repo.saveDailyQuiz(
                DailyQuiz.normalize(
                    enabled = enabled ?: current.enabled,
                    count = count ?: current.count,
                    freezeEnabled = freezeEnabled ?: current.freezeEnabled,
                    freezeEvery = current.freezeEvery,
                    freezes = current.freezes,
                    completions = current.completions,
                    lastDate = current.lastDate,
                    ids = current.ids,
                    streak = current.streak,
                    best = current.best,
                    lastCompleted = current.lastCompleted
                )
            )
        }
    }

    fun startFocus(minutes: Int, course: String) {
        viewModelScope.launch {
            if (repo.focus() != null) {
                _focusNotice.value = "Finish or discard the current focus session first."
                return@launch
            }
            repo.saveFocus(FocusTimer.start(minutes, course, now = System.currentTimeMillis()))
        }
    }

    fun pauseFocus() {
        viewModelScope.launch {
            repo.focus()?.let { repo.saveFocus(FocusTimer.pause(it, System.currentTimeMillis())) }
        }
    }

    fun resumeFocus() {
        viewModelScope.launch {
            repo.focus()?.let { repo.saveFocus(FocusTimer.resume(it, System.currentTimeMillis())) }
        }
    }

    /** Logs the session and clears it; under a second stays open with the plugin's notice. */
    fun finishFocus() {
        viewModelScope.launch {
            val current = repo.focus() ?: return@launch
            val session = FocusTimer.finish(current, System.currentTimeMillis())
            if (session == null) {
                _focusNotice.value = "That session was too short to log."
                return@launch
            }
            repo.addStudySession(session)
            repo.clearFocus()
            rememberCourse(session.course)
        }
    }

    fun discardFocus() {
        viewModelScope.launch { repo.clearFocus() }
    }

    fun logStudy(date: String, minutes: Int, course: String, note: String) {
        viewModelScope.launch {
            val session = StudyLog.manual(date, minutes, course, note)
            repo.addStudySession(session)
            rememberCourse(session.course)
        }
    }

    private fun rememberCourse(course: String) {
        if (course.isBlank()) return
        settingsStore.save(settingsStore.settings.value.copy(lastCourse = course.trim()))
    }

    fun clearFocusNotice() {
        _focusNotice.value = null
    }

    fun setReminderEnabled(enabled: Boolean) = updateReminder { it.copy(enabled = enabled) }

    fun setReminderHour(hour: Int) = updateReminder { it.copy(hour = hour.coerceIn(0, 23)) }

    fun setReminderOsNotifications(enabled: Boolean) = updateReminder { it.copy(osNotifications = enabled) }

    fun dismissReminder() = updateReminder { Reminder.dismiss(it) }

    private fun updateReminder(transform: (Reminder.Model) -> Reminder.Model) {
        viewModelScope.launch {
            val current = settingsStore.settings.value
            settingsStore.save(current.copy(reminder = Reminder.normalize(transform(current.reminder))))
        }
    }

    /** The plugin's status-bar refresh, moved to the Android notification channel. */
    fun deliverReminderNotification() {
        viewModelScope.launch { ReminderNotifier.deliver(context) }
    }

    /** Picks today's cached set, saves it, then hands the ids to the session. */
    fun startDailyQuiz(onReady: (List<String>) -> Unit) {
        viewModelScope.launch {
            val current = repo.dailyQuiz()
            val picked = DailyQuiz.pick(repo.all(), current, LocalDate.now().toString())
            repo.saveDailyQuiz(picked.state)
            onReady(picked.ids)
        }
    }

    fun importSamples() = inspect("Sample questions") { AndroidNotes.samples(context) }

    fun importStarterPack(id: String) = inspect("Starter pack") {
        StarterPacks.pack(id)?.let { StarterPacks.entries(context, it) }.orEmpty()
    }

    fun importText(text: String) = inspect("Pasted note") {
        if (text.isBlank()) emptyList() else listOf(NoteImporter.Entry("pasted-note.md", text))
    }

    /** Local Quick add: every `Q:` block becomes its own note, with the plugin's parser and errors. */
    fun importQuickAdd(text: String) {
        viewModelScope.launch {
            importState.value = ImportUi(running = true)
            try {
                val result = withContext(Dispatchers.IO) { QuickAdd.parse(text) }
                val report = ImportPreflight.checkQuickAdd(result)
                importState.value = if (report.ok) {
                    ImportUi(
                        report = report,
                        pending = QuickAdd.entries(result.items),
                        pendingLabel = "Pasted questions"
                    )
                } else {
                    ImportUi(
                        report = report,
                        error = report.message.ifBlank { null },
                        errorCode = report.messageCode
                    )
                }
            } catch (e: Exception) {
                importState.value = ImportUi(error = e.message ?: "The pasted questions could not be read.")
            }
        }
    }

    /** Reads a source and checks it, but writes nothing until the user confirms. */
    private fun inspect(label: String, read: () -> List<NoteImporter.Entry>) {
        viewModelScope.launch {
            importState.value = ImportUi(running = true)
            try {
                val entries = withContext(Dispatchers.IO) { read() }
                val report = ImportPreflight.check(entries, label)
                importState.value = if (report.ok) {
                    ImportUi(report = report, pending = entries, pendingLabel = label)
                } else {
                    ImportUi(
                        report = report,
                        error = report.message.ifBlank { null },
                        errorCode = report.messageCode
                    )
                }
            } catch (e: Exception) {
                importState.value = ImportUi(error = e.message ?: "The import could not be read.")
            }
        }
    }

    /** Writes the checked batch. The gate is repeated here so a stale click cannot bypass it. */
    fun confirmImport() {
        val pending = importState.value.pending ?: return
        val label = importState.value.pendingLabel.ifBlank { "Import" }
        viewModelScope.launch {
            importState.value = importState.value.copy(running = true, error = null)
            try {
                val gate = withContext(Dispatchers.IO) {
                    ImportPreflight.writeIfCleanSuspending(pending, label) { repo.importNotes(it) }
                        .also { done ->
                            // Cards found in a note's fenced blocks go to the card store.
                            done.result?.cards?.forEach { card -> flashcardsStore.saveCard(card) }
                        }
                }
                importState.value = if (gate.result == null) {
                    ImportUi(report = gate.report, error = gate.report.message.ifBlank { null })
                } else {
                    ImportUi(report = gate.report, summary = gate.result)
                }
            } catch (e: Exception) {
                importState.value = ImportUi(error = e.message ?: "The import could not be written.")
            }
        }
    }

    fun cancelImport() {
        importState.value = ImportUi(health = importState.value.health)
    }

    /** #8: report broken question rows; never repair or delete them. */
    fun scanBrokenNotes() {
        viewModelScope.launch {
            val health = withContext(Dispatchers.IO) {
                ImportHealth.scan(repo.all(), ::keptFileState)
            }
            importState.value = importState.value.copy(health = health)
        }
    }

    /**
     * #55: open the kept document URI. A moved or deleted file answers MISSING;
     * a lost read grant or any other refusal answers UNREADABLE.
     */
    private fun keptFileState(uri: String): ImportHealth.UriState {
        if (uri.isBlank()) return ImportHealth.UriState.NO_URI
        return try {
            val stream = context.contentResolver.openInputStream(Uri.parse(uri))
                ?: return ImportHealth.UriState.MISSING
            stream.use { it.read() }
            ImportHealth.UriState.OK
        } catch (e: java.io.FileNotFoundException) {
            ImportHealth.UriState.MISSING
        } catch (e: SecurityException) {
            ImportHealth.UriState.UNREADABLE
        } catch (e: Exception) {
            ImportHealth.UriState.UNREADABLE
        }
    }
}
