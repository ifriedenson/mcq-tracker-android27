package com.mcq_tracker.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.ImportSummary
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.HeatWeek
import com.mcq_tracker.domain.OverallStats
import com.mcq_tracker.domain.SkillRow
import com.mcq_tracker.domain.Stats
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.importer.AndroidNotes
import com.mcq_tracker.importer.NoteImporter
import com.mcq_tracker.importer.StarterPacks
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
    val skills: List<SkillRow> = emptyList(),
    val weakest: SkillRow? = null,
    val heatmap: List<HeatWeek> = emptyList(),
    val calibration: Analytics.Calibration = Analytics.calibration(emptyList(), emptyList()),
    val retention: Analytics.Retention = Analytics.retention(emptyList(), LocalDate.now().toString()),
    val daily: DailyQuiz.Model = DailyQuiz.Model(),
    val dailyStatus: DailyQuiz.Status = DailyQuiz.status(DailyQuiz.Model(), LocalDate.now().toString()),
    val study: StudyLog.Summary = StudyLog.summary(emptyList(), LocalDate.now().toString(), StudyLog.DEFAULT_GOAL_MINUTES),
    val focus: FocusTimer.State? = null,
    val lastCourse: String = "",
    val hidden: List<HiddenItem> = emptyList()
) {
    val hiddenCount: Int get() = hidden.size
    val allHidden: Boolean get() = questions.isNotEmpty() && hidden.size == questions.size
}

data class ImportUi(
    val running: Boolean = false,
    val summary: ImportSummary? = null,
    val error: String? = null
)

class TrackerViewModel(
    private val context: Context,
    private val repo: McqRepository,
    private val settingsStore: SettingsStore
) : ViewModel() {
    private val importState = MutableStateFlow(ImportUi())
    val imports: StateFlow<ImportUi> = importState.asStateFlow()

    private val _focusNotice = MutableStateFlow<String?>(null)
    val focusNotice: StateFlow<String?> = _focusNotice.asStateFlow()

    val state: StateFlow<TrackerState> =
        combine(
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
            TrackerState(
                loading = false,
                today = todayText,
                questions = questions,
                overall = Stats.overall(questions, todayText, dailyCap = settings.dailyCap),
                skills = Stats.skills(questions),
                weakest = Stats.weakest(questions),
                heatmap = Stats.heatmap(questions, today),
                calibration = Analytics.calibration(questions, settings.labels),
                retention = Analytics.retention(questions, todayText),
                daily = daily,
                dailyStatus = DailyQuiz.status(daily, todayText),
                study = StudyLog.summary(sessions, todayText, settings.dailyGoalMinutes),
                focus = focus,
                lastCourse = settings.lastCourse,
                hidden = hidden
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrackerState())

    /** Known / Bury / Suspend / Exclude / Restore from the hidden-items manager. */
    fun setStatus(id: String, status: String) {
        viewModelScope.launch {
            val question = repo.byId(id) ?: return@launch
            repo.setStudyStatus(question, status, LocalDate.now())
        }
    }

    fun importTree(uri: Uri) = importWith { AndroidNotes.fromTree(context, uri) }

    fun importDocuments(uris: List<Uri>) = importWith { AndroidNotes.fromDocuments(context, uris) }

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

    /** Picks today's cached set, saves it, then hands the ids to the session. */
    fun startDailyQuiz(onReady: (List<String>) -> Unit) {
        viewModelScope.launch {
            val current = repo.dailyQuiz()
            val picked = DailyQuiz.pick(repo.all(), current, LocalDate.now().toString())
            repo.saveDailyQuiz(picked.state)
            onReady(picked.ids)
        }
    }

    fun importSamples() = importWith { AndroidNotes.samples(context) }

    fun importStarterPack(id: String) = importWith {
        StarterPacks.pack(id)?.let { StarterPacks.entries(context, it) }.orEmpty()
    }

    fun importText(text: String) = importWith {
        if (text.isBlank()) emptyList() else listOf(NoteImporter.Entry("pasted-note.md", text))
    }

    private fun importWith(read: () -> List<NoteImporter.Entry>) {
        viewModelScope.launch {
            importState.value = ImportUi(running = true)
            try {
                val entries = withContext(Dispatchers.IO) { read() }
                if (entries.isEmpty()) {
                    importState.value = ImportUi(error = "No notes were found there.")
                    return@launch
                }
                val summary = withContext(Dispatchers.IO) { repo.importNotes(entries) }
                importState.value = ImportUi(summary = summary)
            } catch (e: Exception) {
                importState.value = ImportUi(error = e.message ?: "The import could not be read.")
            }
        }
    }
}
