package com.mcq_tracker.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.R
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
    private val noteWriter: NoteWriter? = null,
    private val context: Context? = null
) : ViewModel() {
    /** User-visible text comes from the string table; a missing context keeps the key name. */
    private fun text(id: Int, vararg args: Any): String =
        context?.getString(id, *args) ?: id.toString()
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
            message.value = text(R.string.data_write_back_no_source)
            return
        }
        if (writer == null) {
            message.value = text(R.string.data_write_back_no_writer)
            return
        }
        viewModelScope.launch {
            val original = withContext(Dispatchers.IO) { writer.read(row.sourceUri) }
            if (original == null) {
                message.value = text(R.string.data_write_back_unreadable, row.path.ifBlank { row.id })
                return@launch
            }
            val updated = NoteMarkdown.writeBack(original, row)
            val outcome = withContext(Dispatchers.IO) { writer.write(row.sourceUri, updated) }
            message.value = if (outcome.ok) {
                text(R.string.data_write_back_done, row.path.ifBlank { row.id }, outcome.bytes)
            } else {
                outcome.message
            }
        }
    }

    fun buildBundle(): StudyBundle.Built? {
        val current = state.value
        if (current.questions.isEmpty() && current.cards.isEmpty()) {
            message.value = text(R.string.data_bundle_empty)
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
            message.value = text(R.string.data_bundle_build_failed, it.message.orEmpty())
        }.getOrNull()
    }

    fun prepareImport(bytes: ByteArray): StudyBundle.RestorePlan? {
        val parsed = runCatching { StudyBundle.parse(bytes) }.getOrElse {
            message.value = it.message ?: text(R.string.data_bundle_invalid)
            return null
        }
        val current = state.value
        val restore = StudyBundle.planRestore(parsed, current.questions, current.cards)
        plan.value = restore
        manifest.value = parsed.manifest
        message.value = text(
            R.string.data_bundle_read,
            restore.creates.size,
            restore.identical.size,
            restore.conflicts.size,
            restore.invalid.size
        )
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
            message.value = text(
                R.string.data_restore_done,
                created,
                restore.identical.size,
                restore.conflicts.size,
                if (invalid > 0) text(R.string.data_restore_done_invalid, invalid) else ""
            )
        }
    }

    fun dismissPlan() {
        plan.value = null
    }

    fun lastSavedBundleName(): String = StudyBundle.bundleFileName(LocalDate.now().toString())
}
