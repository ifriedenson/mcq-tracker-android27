package com.mcq_tracker.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.ImportSummary
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.domain.HeatWeek
import com.mcq_tracker.domain.OverallStats
import com.mcq_tracker.domain.SkillRow
import com.mcq_tracker.domain.Stats
import com.mcq_tracker.importer.AndroidNotes
import com.mcq_tracker.importer.NoteImporter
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

data class TrackerState(
    val loading: Boolean = true,
    val today: String = LocalDate.now().toString(),
    val questions: List<QuestionEntity> = emptyList(),
    val overall: OverallStats = OverallStats(0, 0, 0, 0, 0, 0, null, 0),
    val skills: List<SkillRow> = emptyList(),
    val weakest: SkillRow? = null,
    val heatmap: List<HeatWeek> = emptyList()
)

data class ImportUi(
    val running: Boolean = false,
    val summary: ImportSummary? = null,
    val error: String? = null
)

class TrackerViewModel(
    private val context: Context,
    private val repo: McqRepository,
    settingsStore: SettingsStore
) : ViewModel() {
    private val importState = MutableStateFlow(ImportUi())
    val imports: StateFlow<ImportUi> = importState.asStateFlow()

    val state: StateFlow<TrackerState> =
        combine(repo.observeQuestions(), settingsStore.settings) { questions, settings ->
            val today = LocalDate.now()
            TrackerState(
                loading = false,
                today = today.toString(),
                questions = questions,
                overall = Stats.overall(questions, today.toString(), dailyCap = settings.dailyCap),
                skills = Stats.skills(questions),
                weakest = Stats.weakest(questions),
                heatmap = Stats.heatmap(questions, today)
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrackerState())

    fun importTree(uri: Uri) = importWith { AndroidNotes.fromTree(context, uri) }

    fun importDocuments(uris: List<Uri>) = importWith { AndroidNotes.fromDocuments(context, uris) }

    fun importSamples() = importWith { AndroidNotes.samples(context) }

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
