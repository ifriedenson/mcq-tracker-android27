package com.mcq_tracker.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.domain.ServiceImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ServiceImportUi(
    val running: Boolean = false,
    val text: String = "",
    val filename: String = "",
    val result: ImportedNoteStore.ImportResult? = null,
    val error: String = ""
)

/**
 * Local UI state for the service-export importer. The export text is parsed by
 * [ServiceImport] and stored as local notes; nothing is uploaded and no vault
 * path is touched.
 */
class ServiceImportViewModel(
    private val context: Context,
    private val store: ImportedNoteStore
) : ViewModel() {
    private val _state = MutableStateFlow(ServiceImportUi())
    val state: StateFlow<ServiceImportUi> = _state.asStateFlow()

    val notes: StateFlow<List<ImportedNoteStore.Note>> = store.observeNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setText(text: String) {
        _state.value = _state.value.copy(text = text)
    }

    fun setFilename(filename: String) {
        _state.value = _state.value.copy(filename = filename)
    }

    fun clearMessage() {
        _state.value = _state.value.copy(result = null, error = "")
    }

    fun importText(text: String = _state.value.text, filename: String = _state.value.filename) {
        if (_state.value.running) return
        viewModelScope.launch {
            _state.value = _state.value.copy(running = true, result = null, error = "")
            try {
                val outcome = withContext(Dispatchers.IO) {
                    if (text.trim().isEmpty()) {
                        throw IllegalArgumentException("That export is empty.")
                    }
                    val detected = ServiceImport.detectServiceExport(text, filename)
                    if (!detected.ok) throw IllegalArgumentException(detected.error)
                    val parsed = ServiceImport.parseServiceExport(text, detected.kind, filename)
                    if (!parsed.ok) throw IllegalArgumentException(parsed.error)
                    store.import(parsed, "Imports/${detected.label}")
                }
                _state.value = _state.value.copy(running = false, result = outcome, text = "")
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    running = false,
                    error = e.message ?: "That export could not be imported."
                )
            }
        }
    }

    fun importUri(uri: Uri) {
        if (_state.value.running) return
        viewModelScope.launch {
            _state.value = _state.value.copy(running = true, result = null, error = "")
            try {
                val (name, text) = withContext(Dispatchers.IO) { readUri(uri) }
                val detected = ServiceImport.detectServiceExport(text, name)
                if (!detected.ok) throw IllegalArgumentException(detected.error)
                val parsed = ServiceImport.parseServiceExport(text, detected.kind, name)
                if (!parsed.ok) throw IllegalArgumentException(parsed.error)
                val outcome = withContext(Dispatchers.IO) { store.import(parsed, "Imports/${detected.label}") }
                _state.value = _state.value.copy(running = false, filename = name, result = outcome)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    running = false,
                    error = e.message ?: "That export could not be imported."
                )
            }
        }
    }

    private fun readUri(uri: Uri): Pair<String, String> {
        var name = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val at = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (at >= 0) name = cursor.getString(at).orEmpty().ifBlank { name }
            }
        }
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("That file could not be opened.")
        stream.use { input ->
            val bytes = input.readBytes()
            if (bytes.size > DocumentImportLimit) {
                throw IllegalArgumentException(
                    "That file is larger than 80 MB. Choose a smaller file or split it before importing."
                )
            }
            return name to bytes.toString(Charsets.UTF_8)
        }
    }

    private companion object {
        const val DocumentImportLimit = 80 * 1024 * 1024
    }
}
