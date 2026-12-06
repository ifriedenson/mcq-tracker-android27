package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.domain.WhatsNew
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WhatsNewUi(
    val state: WhatsNew.State = WhatsNew.State(),
    val release: WhatsNew.Release? = WhatsNew.latest(),
    val loading: Boolean = true,
    val show: Boolean = false
)

/** The seen release version, seeded silently on a first install and shown after an update. */
class WhatsNewViewModel(
    private val repo: McqRepository,
    private val version: String
) : ViewModel() {
    private val _state = MutableStateFlow(WhatsNewUi())
    val state: StateFlow<WhatsNewUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = repo.whatsNewState()
            if (saved == null) {
                val baseline = WhatsNew.markSeen(version, System.currentTimeMillis().toString())
                repo.saveWhatsNew(baseline)
                _state.value = WhatsNewUi(state = baseline, loading = false, show = false)
            } else {
                _state.value = WhatsNewUi(
                    state = saved,
                    release = WhatsNew.releaseFor(version) ?: WhatsNew.latest(),
                    loading = false,
                    show = WhatsNew.shouldShow(saved.seenVersion, version, loading = false)
                )
            }
        }
    }

    fun markSeen() {
        val current = _state.value
        if (current.loading || current.state.seenVersion == WhatsNew.cleanVersion(version)) return
        viewModelScope.launch {
            val next = WhatsNew.markSeen(version, System.currentTimeMillis().toString())
            repo.saveWhatsNew(next)
            _state.value = current.copy(state = next, show = false)
        }
    }
}
