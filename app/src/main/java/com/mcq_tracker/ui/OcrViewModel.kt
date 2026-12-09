package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.ProviderTransport
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.domain.OcrImport
import com.mcq_tracker.domain.PaperScanner
import com.mcq_tracker.domain.ProviderHttpError
import com.mcq_tracker.domain.ProviderRequest
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The provider facts the screen needs, read from the saved settings at call time. */
data class OcrProvider(val preset: String = "", val baseUrl: String = "", val model: String = "", val backend: String = "")

data class OcrUi(
    val photo: ByteArray? = null,
    val photoCode: String = "",
    val crop: PaperScanner.Crop = PaperScanner.Crop(),
    val rotation: Int = 0,
    val page: Int = 1,
    val busy: Boolean = false,
    val text: String = "",
    val code: String = "",
    val errorCode: String = "",
    val noteBuilt: Boolean = false
) {
    val hasText: Boolean get() = text.isNotBlank()
}

/**
 * `ocr-modal.js` and `paper-scanner.js`, connected to the vision provider.
 *
 * There is no on-device OCR engine: the page text comes from the provider, so
 * with no key saved the screen says a key is needed and reads nothing. The
 * camera and the crop/rotate bits are injected, so a test never needs a device.
 */
class OcrViewModel(
    private val transport: ProviderTransport?,
    private val keyFor: (String) -> String,
    private val provider: () -> OcrProvider,
    /** Crops and rotates the photo into the JPEG that is sent. */
    private val transform: (ByteArray, PaperScanner.Crop, Int) -> ByteArray = { bytes, _, _ -> bytes },
    /** Hands the finished note text to the existing import path. */
    private val onBuildNote: (String) -> Unit = {}
) : ViewModel() {

    private val _state = MutableStateFlow(OcrUi())
    val state: StateFlow<OcrUi> = _state.asStateFlow()

    fun takenPhoto(bytes: ByteArray?) {
        val code = OcrImport.imageCode(bytes)
        _state.value = _state.value.copy(
            photo = if (code.isEmpty()) bytes else null,
            photoCode = code,
            code = "",
            errorCode = "",
            text = "",
            noteBuilt = false,
            crop = PaperScanner.Crop(),
            rotation = 0
        )
    }

    fun setCrop(rect: PaperScanner.Crop) {
        _state.value = _state.value.copy(crop = PaperScanner.normalizeCrop(rect))
    }

    fun rotate(by: Int) {
        _state.value = _state.value.copy(rotation = PaperScanner.normalizeRotation(_state.value.rotation + by))
    }

    fun setPage(page: Int) {
        _state.value = _state.value.copy(page = page.coerceIn(1, 99))
    }

    fun updateText(value: String) {
        _state.value = _state.value.copy(text = value, noteBuilt = false)
    }

    fun clear() {
        _state.value = OcrUi()
    }

    fun fail(code: String) {
        _state.value = _state.value.copy(busy = false, errorCode = code)
    }

    /** Sends the cropped page to the vision provider and keeps the reply in the box. */
    fun readPage() {
        val current = _state.value
        if (current.busy) return
        val photo = current.photo
        val imageCode = OcrImport.imageCode(photo)
        if (imageCode.isNotEmpty()) {
            fail(imageCode)
            return
        }
        val settings = provider()
        if (AgentProviders.normalizeBackend(settings.backend) == "opencode") {
            fail(OcrImport.CODE_OPCODE)
            return
        }
        val preset = AgentProviders.PRESETS.firstOrNull { it.id == settings.preset }
        if (preset == null) {
            fail(OcrImport.CODE_NO_PRESET)
            return
        }
        val key = keyFor(preset.id)
        if (key.isEmpty() && !preset.noKey) {
            fail(OcrImport.CODE_NO_KEY)
            return
        }
        val model = settings.model.trim().ifBlank { preset.defaultModel }
        if (model.isEmpty()) {
            fail(OcrImport.CODE_NO_MODEL)
            return
        }
        val remote = transport
        if (remote == null) {
            fail(OcrImport.CODE_NO_TRANSPORT)
            return
        }
        val source = transform(photo!!, current.crop, current.rotation)
        val rebuilt = OcrImport.imageCode(source)
        if (rebuilt.isNotEmpty()) {
            fail(rebuilt)
            return
        }
        val call = OcrImport.visionCall(
            preset = preset,
            key = key,
            baseUrl = settings.baseUrl,
            model = model,
            pageNumber = current.page,
            imageBase64 = Base64.getEncoder().encodeToString(source)
        )
        if (call.url.isBlank()) {
            fail(OcrImport.CODE_NO_BASE)
            return
        }
        _state.value = current.copy(busy = true, errorCode = "", code = "")
        viewModelScope.launch {
            try {
                val response = remote.post(call.url, call.headers, call.body)
                val text = OcrImport.noteText(ProviderRequest.reply(preset, response.status, response.body).text)
                if (text.isEmpty()) {
                    _state.value = _state.value.copy(busy = false, code = OcrImport.CODE_NO_TEXT)
                } else {
                    _state.value = _state.value.copy(busy = false, text = text, code = "", errorCode = "")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderHttpError) {
                _state.value = _state.value.copy(busy = false, errorCode = e.code, code = "")
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, errorCode = OcrImport.CODE_FAILED, code = "")
            }
        }
    }

    /** Hands the edited text to the import path as one OCR note. */
    fun buildNote() {
        val current = _state.value
        val text = current.text.trim()
        if (text.isEmpty()) {
            fail(OcrImport.CODE_NO_TEXT)
            return
        }
        val note = runCatching {
            OcrImport.buildOcrNote(listOf(OcrImport.Page(current.page, text)))
        }.getOrNull()
        if (note == null) {
            fail(OcrImport.CODE_NO_TEXT)
            return
        }
        onBuildNote(note.text)
        _state.value = current.copy(noteBuilt = true, errorCode = "")
    }

    /** The model name the request would use, for the screen's status line. */
    fun modelName(): String {
        val settings = provider()
        val preset = AgentProviders.PRESETS.firstOrNull { it.id == settings.preset }
        return settings.model.trim().ifBlank { preset?.defaultModel.orEmpty() }
    }
}
