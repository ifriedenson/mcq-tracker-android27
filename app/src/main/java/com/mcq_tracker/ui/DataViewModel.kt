package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.NoteWriter
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.DataBrowser
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.NoteMarkdown
import com.mcq_tracker.domain.StudyBundle
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DataUiState(
    val questions: List<QuestionEntity> = emptyList(),
    val cards: List<Flashcards.Card> = emptyList(),
    val importedNotes: List<ImportedNoteStore.Note> = emptyList(),
    val query: String = "",
    val pinnedOnly: Boolean = false,
    val pinned: Set<String> = emptySet(),
    val running: Boolean = false,
    val message: String = "",
    val plan: StudyBundle.RestorePlan? = null,
    val bundleManifest: StudyBundle.Manifest? = null
) {
    val rows: List<DataBrowser.Row>
        get() = DataBrowser.filter(
            DataBrowser.rows(questions, cards, importedNotes, pinned.toList()),
            query,
            pinnedOnly,
            pinned.toList()
        )
}

class DataViewModel(
    private val repository: McqRepository,
    private val flashcards: FlashcardsStore,
    private val imported: ImportedNoteStore,
    private val version: String = "",
    private val noteWriter: NoteWriter? = null
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val pinnedOnly = MutableStateFlow(false)
    private val pinned = MutableStateFlow<Set<String>>(emptySet())
    private val running = MutableStateFlow(false)
    private val message = MutableStateFlow("")
    private val plan = MutableStateFlow<StudyBundle.RestorePlan?>(null)
    private val manifest = MutableStateFlow<StudyBundle.Manifest?>(null)

    private val content = combine(
        repository.observeQuestions(),
        flashcards.observeCards(),
        imported.observeNotes()
    ) { questions, cards, notes -> Triple(questions, cards, notes) }

    private data class Controls(val query: String, val pinnedOnly: Boolean, val pinned: Set<String>)
    private data class Status(
        val running: Boolean,
        val message: String,
        val plan: StudyBundle.RestorePlan?,
        val manifest: StudyBundle.Manifest?
    )

    private val controls = combine(query, pinnedOnly, pinned) { q, only, pins -> Controls(q, only, pins) }
    private val status = combine(running, message, plan, manifest) { r, m, p, man -> Status(r, m, p, man) }

    val state: StateFlow<DataUiState> = combine(content, controls, status) { data, ctrl, st ->
        DataUiState(
            questions = data.first,
            cards = data.second,
            importedNotes = data.third,
            query = ctrl.query,
            pinnedOnly = ctrl.pinnedOnly,
            pinned = ctrl.pinned,
            running = st.running,
            message = st.message,
            plan = st.plan,
            bundleManifest = st.manifest
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun setPinnedOnly(value: Boolean) {
        pinnedOnly.value = value
    }

    fun togglePin(path: String) {
        if (path.isBlank()) return
        pinned.value = if (path in pinned.value) pinned.value - path else pinned.value + path
    }

    fun clearMessage() {
        message.value = ""
    }

    fun report(text: String) {
        message.value = text
    }

    /**
     * #57: write the latest tracking into the note the user imported, keeping
     * every line they typed. A row with no kept URI falls back to the stated
     * copy boundary instead of pretending to update a file.
     */
    fun writeBack(id: String) {
        val row = state.value.questions.firstOrNull { it.id == id } ?: return
        val writer = noteWriter
        if (row.sourceUri.isBlank()) {
            message.value = "This question was not imported from a file, so there is no note to update. Write a copy instead."
            return
        }
        if (writer == null) {
            message.value = "The note writer is not available on this screen."
            return
        }
        viewModelScope.launch {
            val original = withContext(Dispatchers.IO) { writer.read(row.sourceUri) }
            if (original == null) {
                message.value = "The app cannot read ${row.path.ifBlank { row.id }} any more. Import it again to renew access."
                return@launch
            }
            val updated = NoteMarkdown.writeBack(original, row)
            val outcome = withContext(Dispatchers.IO) { writer.write(row.sourceUri, updated) }
            message.value = if (outcome.ok) {
                "Updated ${row.path.ifBlank { row.id }} with the latest tracking (${outcome.bytes} bytes)."
            } else {
                outcome.message
            }
        }
    }

    fun buildBundle(): StudyBundle.Built? {
        val current = state.value
        if (current.questions.isEmpty() && current.cards.isEmpty()) {
            message.value = "There are no question or card notes to bundle yet."
            return null
        }
        return runCatching {
            StudyBundle.build(
                questions = current.questions,
                cards = current.cards,
                date = LocalDate.now().toString(),
                version = version
            )
        }.onFailure {
            message.value = "Could not build the study bundle: ${it.message.orEmpty()}"
        }.getOrNull()
    }

    fun prepareImport(bytes: ByteArray): StudyBundle.RestorePlan? {
        val parsed = runCatching { StudyBundle.parse(bytes) }.getOrElse {
            message.value = it.message ?: "That file is not a valid study bundle."
            return null
        }
        val current = state.value
        val restore = StudyBundle.planRestore(parsed, current.questions, current.cards)
        plan.value = restore
        manifest.value = parsed.manifest
        message.value = "Bundle read: " +
            "${restore.creates.size} to add, ${restore.identical.size} already there, " +
            "${restore.conflicts.size} conflict(s), ${restore.invalid.size} invalid note(s)."
        return restore
    }

    fun applyPlan() {
        val restore = plan.value ?: return
        if (running.value) return
        running.value = true
        viewModelScope.launch {
            var created = 0
            var failed = 0
            for (row in restore.creates) {
                val saved = if (row.kind == "questions") {
                    val parsed = NoteMarkdown.parseQuestion(row.path, row.text)
                    if (parsed == null) false else {
                        repository.saveQuestion(parsed.copy(path = row.path))
                        true
                    }
                } else {
                    val parsed = NoteMarkdown.parseCard(row.path, row.text)
                    if (parsed == null) false else {
                        flashcards.saveCard(parsed)
                        true
                    }
                }
                if (saved) created++ else failed++
            }
            running.value = false
            plan.value = null
            val invalid = restore.invalid.size + failed
            message.value = "Study bundle restored: $created created, " +
                "${restore.identical.size} already there, ${restore.conflicts.size} conflict(s)" +
                (if (invalid > 0) ", $invalid invalid note(s)" else "") + "."
        }
    }

    fun dismissPlan() {
        plan.value = null
    }

    fun lastSavedBundleName(): String = StudyBundle.bundleFileName(LocalDate.now().toString())
}
